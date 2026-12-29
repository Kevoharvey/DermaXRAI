"""Score the case search of the app on 62 questions written by hand.

Every question in case_database_questions.csv was written from one case, in the words of a user. The search
is good when it finds that case, or other cases of the same disease, near the top.

Run from model/ after make_case_database.py:
    python test_case_search.py
"""
import sqlite3
import tempfile

import numpy as np
import pandas as pd
from litert_lm import Backend, EmbeddingEngine, EmbeddingOptions

from make_case_database import ASSETS, MODEL_FILE


def main():
    # The cases with their numbers, as the app reads them
    with sqlite3.connect(ASSETS / "cases.db") as database:
        cases = pd.read_sql("SELECT id, label, vector FROM cases ORDER BY id", database)
    vectors = np.stack([np.frombuffer(blob, dtype=np.int8) for blob in cases["vector"]]).astype(np.float32)
    questions = pd.read_csv("case_database_questions.csv")

    # Turn every question into numbers, with the same words in front as CaseSearch.kt
    options = EmbeddingOptions(normalize=True, output_size=768)
    places, same_disease = [], []
    with tempfile.TemporaryDirectory() as cache, EmbeddingEngine(
        str(ASSETS / MODEL_FILE), backend=Backend.CPU(thread_count=4), cache_dir=cache
    ) as engine:
        for question in questions.itertuples():
            text = f"task: search result | query: {question.question}"
            scores = vectors @ np.array(engine.compute_embedding(text, options=options).embedding)

            # The place of the case that the question was written from (1 is the best)
            right_case = cases.index[cases["id"] == question.id][0]
            places.append((scores > scores[right_case]).sum() + 1)

            # How many of the 6 cases that Gemma gets are about the right disease
            best = scores.argsort()[::-1][:6]
            same_disease.append((cases["label"][best] == cases["label"][right_case]).mean())

    # Print the scores
    places = np.array(places)
    for count in (1, 5, 10):
        print(f"Right case in the first {count:2}: {(places <= count).mean():.2f}")
    print(f"Right disease in the 6 cases for Gemma: {np.mean(same_disease):.2f}")


if __name__ == "__main__":
    main()
