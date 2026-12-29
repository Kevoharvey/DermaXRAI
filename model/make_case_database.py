"""Make the case database that the chat in the app searches.

1. Takes the Derm1M captions of the 20 classes, keeps the ones written for teaching or published as
   cases, and cleans them (case_database/cases.csv).
2. Turns every text into 768 numbers with EmbeddingGemma for Biomedicine, the same model file as on the phone,
   and writes texts and numbers to cases.db in the app's assets folder.

Forum and social media posts are left out: they are messages of real people, and their advice is
not checked by anyone.

Run from model/ (needs the two Derm1M CSV files and the dropout_040_run split files):
    pip install pandas litert-lm-api huggingface_hub
    python make_case_database.py

It takes 10 to 20 minutes. The result is not in git: Derm1M must be downloaded from its own page
(CC BY-NC 4.0).
"""
import re
import shutil
import sqlite3
import tempfile
from pathlib import Path

import numpy as np
import pandas as pd
from huggingface_hub import hf_hub_download
from litert_lm import Backend, EmbeddingEngine, EmbeddingOptions

OUTPUT = Path("case_database")
ASSETS = Path("../android/DermaXRAI/app/src/main/assets")

# The embedding model; CaseSearch.kt in the app must use the same file.
# Google's terms must be accepted once on its Hugging Face page, and then: hf auth login
MODEL_REPOSITORY = "litert-community/embeddinggemma-biomed-text-270m-litert-lm"
MODEL_FILE = "embeddinggemma-biomed-text-270m.litertlm"
SPLIT_FILES = ["dropout_040_run_training.csv", "dropout_040_run_validation.csv"]
CAPTION_FILES = ["Derm1M_v2_pretrain.csv", "Derm1M_v2_validation.csv"]

# Forum and social media posts, and image descriptions that only tell where the spot is in the picture
LEFT_OUT_SOURCES = ["IIYI_chinese", "reddit_english", "twitter_english", "public_medical_dataset"]

# Shorter texts are only a name ("Nodular melanoma"); longer ones do not fit in the prompt
SHORTEST_TEXT = 60
LONGEST_TEXT = 700

# Sentences about the photo itself, not about the patient
PHOTO_SENTENCES = [
    r"This is an? .{0,30}?image with FST\d skin tone\.\s*",
    r"This is an? .{0,30}?(clinical )?image\.\s*",
    r"^(This|The) (image|photo|picture|figure) (shows|depicts|describes|illustrates|displays)\s+",
    r"\b(Fig(ure)?\.?|Image) ?\d+[a-z]?[.:]?\s*",
]


def clean_text(text):
    """Remove photo remarks, figure letters, web addresses and double spaces."""
    text = str(text).replace("\n", " ")
    for pattern in PHOTO_SENTENCES:
        text = re.sub(pattern, "", text)
    text = re.sub(r"https?://\S+", "", text)
    text = re.sub(r"^\(?[a-zA-Z]\)[.:]?\s+", "", text)
    text = re.sub(r"\s+", " ", text).strip()

    # Start with a capital letter
    text = text[:1].upper() + text[1:]

    # Cut a long text after its last full sentence
    if len(text) > LONGEST_TEXT:
        end = text.rfind(". ", 0, LONGEST_TEXT)
        text = text[: end + 1] if end > SHORTEST_TEXT else text[:LONGEST_TEXT]
    return text


def make_texts():
    """Step 1: the cleaned case texts, one row per case."""
    # The images of the 20 classes, with their cleaned labels
    images = pd.concat([pd.read_csv(name) for name in SPLIT_FILES])
    captions = pd.concat([pd.read_csv(name, usecols=["filename", "caption"], low_memory=False)
                          for name in CAPTION_FILES]).drop_duplicates("filename")
    cases = images.merge(captions, on="filename")
    print("Images of the 20 classes:", len(cases))

    # Leave out posts, wrong labels and captions that do not describe a case
    flags = pd.read_csv("data_audit/image_flags.csv")
    cases = cases.merge(flags[["filename", "generic_caption_frame", "likely_wrong_label"]], on="filename", how="left")
    bad = cases[["generic_caption_frame", "likely_wrong_label"]].fillna(False).astype(bool).any(axis=1)
    cases = cases[~cases["source"].isin(LEFT_OUT_SOURCES) & ~bad]
    print("After leaving out posts and doubtful labels:", len(cases))

    # Clean the texts, and keep each one once
    cases["text"] = cases["caption"].map(clean_text)
    cases = cases[cases["text"].str.len() >= SHORTEST_TEXT]
    cases["key"] = cases["text"].str.lower().str.replace(r"[^a-z0-9]", "", regex=True)

    # A text that is used for two different diseases says little about either
    labels_per_text = cases.groupby("key")["label"].transform("nunique")
    cases = cases[labels_per_text == 1].drop_duplicates("key")

    # Number the cases and save them
    cases = cases.sort_values(["label", "source", "filename"]).reset_index(drop=True)
    cases["id"] = cases.index + 1
    OUTPUT.mkdir(exist_ok=True)
    cases[["id", "label", "source", "group", "text"]].to_csv(OUTPUT / "cases.csv", index=False)
    print("Saved", len(cases), "cases")
    print(cases.groupby(["label", "source"]).size().unstack(fill_value=0).to_string())
    return cases


def make_vectors(cases):
    """Step 2: 768 numbers for every case, each stored in one byte."""
    # The app needs the model file too
    ASSETS.mkdir(parents=True, exist_ok=True)
    shutil.copy(hf_hub_download(MODEL_REPOSITORY, MODEL_FILE), ASSETS / MODEL_FILE)

    # The words in front of the text are the ones the model was trained with
    options = EmbeddingOptions(normalize=True, output_size=768)
    vectors = []
    # The engine's helper files go to a temporary folder, or they would be packed into the app
    with tempfile.TemporaryDirectory() as cache, EmbeddingEngine(
        str(ASSETS / MODEL_FILE), backend=Backend.CPU(thread_count=4), cache_dir=cache
    ) as engine:
        for number, case in enumerate(cases.itertuples(), start=1):
            text = f"title: {case.label} | text: {case.text}"
            vectors.append(engine.compute_embedding(text, options=options).embedding)
            if number % 1000 == 0:
                print("Cases done:", number, flush=True)
    vectors = np.array(vectors, dtype=np.float32)

    # The largest number becomes 127. The same scale for all cases keeps their order right
    return np.round(vectors * 127 / np.abs(vectors).max()).astype(np.int8)


def save_database(cases, vectors):
    """Write the SQLite file for the app."""
    file = ASSETS / "cases.db"
    file.unlink(missing_ok=True)
    with sqlite3.connect(file) as database:
        database.execute("CREATE TABLE cases (id INTEGER PRIMARY KEY, label TEXT, source TEXT, text TEXT, vector BLOB)")
        rows = [(int(case.id), case.label, case.source, case.text, vector.tobytes())
                for case, vector in zip(cases.itertuples(), vectors)]
        database.executemany("INSERT INTO cases VALUES (?, ?, ?, ?, ?)", rows)

        # The app searches only the diseases of the photo
        database.execute("CREATE INDEX cases_label ON cases (label)")
    database.close()
    print("Saved", file, f"({file.stat().st_size / 1e6:.0f} MB)")


def main():
    cases = make_texts()
    vectors = make_vectors(cases)
    save_database(cases, vectors)


if __name__ == "__main__":
    main()
