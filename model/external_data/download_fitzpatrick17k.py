"""Download extra training images from Fitzpatrick17k for our 20 diagnoses.

Run it from the model/ folder (the same folder the notebook runs from):

    python3 external_data/download_fitzpatrick17k.py

What it does, step by step:
  1. Reads the Fitzpatrick17k table (one row per image, with its diagnosis and the image's web address).
  2. Keeps the rows whose diagnosis is one of our 20 classes (or a clear subtype, e.g. "acne vulgaris" -> acne).
  3. Downloads the images that still have a working link and checks each file against its md5 fingerprint.
  4. Removes copies of Derm1M images (and of the other extra sources), so nothing leaks into validation.
  5. Writes external_data/fitzpatrick17k_rows.csv, which the notebook (section 20) adds to the training data.

Fitzpatrick17k: Groh et al., CVPR 2021, https://github.com/mattgroh/fitzpatrick17k
Licence: CC BY-NC-SA 3.0 (non-commercial, share alike). The images come from the DermaAmin and
Atlas Dermatologico atlases. The DermaAmin links no longer work (December 2026), so only the
Atlas Dermatologico images are downloaded. Running the script again reuses the files already on disk.
"""
import hashlib
import time
from concurrent.futures import ThreadPoolExecutor

import pandas as pd
import requests
from tqdm import tqdm

from external_tools import (StepTable, add_hashes, keep_readable_images, output_folder,
                            remove_copies_of_known_images, remove_near_copies_inside, save_rows)

# ----- Settings -----
# The Fitzpatrick17k table, pinned to one commit so the result is always the same.
fitzpatrick_csv_url = ("https://raw.githubusercontent.com/mattgroh/fitzpatrick17k/"
                       "fbbf57db1f59622aa90489d9a3d283665beaeed4/fitzpatrick17k.csv")
image_folder = output_folder / "fitzpatrick17k"     # downloaded images, named <md5hash>.jpg

# Be polite to the atlas website: few downloads at the same time and a short pause after each one.
download_workers = 2
pause_seconds = 0.5

# Fitzpatrick17k label -> our class name. Exact names plus the same kind of subtypes the notebook's
# synonym table (section 10) accepts. Labels not listed here are not used.
label_map = {
    "acne": "acne",
    "acne vulgaris": "acne",
    "basal cell carcinoma": "basal cell carcinoma",
    "basal cell carcinoma morpheiform": "basal cell carcinoma",
    "solid cystic basal cell carcinoma": "basal cell carcinoma",
    "eczema": "eczema",
    "dyshidrotic eczema": "eczema",
    "folliculitis": "folliculitis",
    "lichen planus": "lichen planus",
    "melanoma": "melanoma",
    "malignant melanoma": "melanoma",
    "superficial spreading melanoma ssm": "melanoma",
    "pityriasis rosea": "pityriasis rosea",
    "psoriasis": "psoriasis",
    "pustular psoriasis": "psoriasis",
    "rosacea": "rosacea",
    "rhinophyma": "rosacea",
    "scabies": "scabies",
    "seborrheic keratosis": "seborrheic keratoses",
    "squamous cell carcinoma": "squamous cell carcinoma",
    "urticaria": "urticaria",
    "vitiligo": "vitiligo",
}

# The dataset authors' quality check: drop images they marked as wrongly labelled or "other".
bad_quality_marks = ["3 Wrongly labelled", "4 Other"]


def download_one_image(row):
    """Make sure external_data/fitzpatrick17k/<md5hash>.jpg exists. Return 'ok' or what went wrong."""
    path = image_folder / (row["md5hash"] + ".jpg")

    # Already on disk from an earlier run: just check the fingerprint.
    if path.is_file():
        if hashlib.md5(path.read_bytes()).hexdigest() == row["md5hash"]:
            return "ok"
        return "wrong_md5_on_disk"

    # The DermaAmin links are dead (they all return "404 not found"), so only try Atlas Dermatologico.
    if "atlasdermatologico.com.br" not in row["url"]:
        return "no_working_link"

    # Download the file, check it is the image the table describes, and save it.
    try:
        response = requests.get(row["url"], timeout=30, headers={"User-Agent": "DermaXRAI student project"})
    except requests.RequestException:
        return "download_failed"
    finally:
        time.sleep(pause_seconds)
    if response.status_code != 200:
        return "download_failed"
    if hashlib.md5(response.content).hexdigest() != row["md5hash"]:
        return "wrong_md5"
    path.write_bytes(response.content)
    return "ok"


# ----- Step 1: read the Fitzpatrick17k table -----
image_folder.mkdir(parents=True, exist_ok=True)
steps = StepTable()
table = pd.read_csv(fitzpatrick_csv_url)
table["qc"] = table["qc"].fillna("")
table["url"] = table["url"].fillna("")   # a few rows have no web address
print("Fitzpatrick17k rows:", len(table))

# ----- Step 2: keep our diagnoses, drop images the authors marked as wrong -----
table["fitzpatrick_label"] = table["label"]          # keep the original name
table["label"] = table["label"].map(label_map)
table = table.dropna(subset=["label"])
steps.record("Diagnosis is one of our 20 classes", table)
table = table[~table["qc"].isin(bad_quality_marks)]
steps.record("Drop images marked wrongly labelled or other", table)
table = table.drop_duplicates(subset="md5hash")
steps.record("Drop repeated files (same md5)", table)

# ----- Step 3: download the images and check them -----
rows = table.to_dict("records")
with ThreadPoolExecutor(max_workers=download_workers) as pool:
    table["download"] = list(tqdm(pool.map(download_one_image, rows), total=len(rows), desc="Downloading"))
print("Download results:", table["download"].value_counts().to_dict())
table = table[table["download"] == "ok"].copy()
steps.record("Image downloaded and md5 checked", table)

# Drop images that cannot be read or are too small to show a skin lesion.
table["filename"] = [str(image_folder / (name + ".jpg")) for name in table["md5hash"]]
table = keep_readable_images(table)
steps.record("Readable and at least 64 px", table)

# ----- Step 4: remove copies of images we already have, and near-copies inside Fitzpatrick17k -----
table = add_hashes(table)
table = remove_copies_of_known_images(table, "fitzpatrick17k", output_folder / "fitzpatrick17k_matches.csv")
steps.record("Drop copies of Derm1M and other extra images", table)
table = remove_near_copies_inside(table)
steps.record("Drop near-copies inside Fitzpatrick17k", table)

# ----- Step 5: save the rows the notebook adds to the training data -----
# Every image is its own group: these images are only ever used for training, never for validation.
table["source"] = "fitzpatrick17k"
table["group"] = "fitzpatrick17k:" + table["md5hash"]
table = table.rename(columns={"fitzpatrick_scale": "fitzpatrick_skin_type"})
save_rows(table, "fitzpatrick17k", ["fitzpatrick_label", "fitzpatrick_skin_type", "url"])
steps.save(output_folder / "fitzpatrick17k_steps.csv")
