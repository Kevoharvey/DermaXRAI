"""Build the disease -> generic medicine tables from repoDB.

repoDB (Brown & Patel, 2017) lists drug-indication pairs taken from DrugCentral. Only "Approved" pairs are used.
label_indications.csv says, by hand, which repoDB indications belong to each disease label of the models, and
excluded_drugs.csv removes drugs that are listed for a label by mistake or are no longer on the market.

Usage (from the repository root):
    python medicine/build_disease_medicines.py                  # downloads repoDB full.csv (1 MB) once
    python medicine/build_disease_medicines.py --repodb full.csv  # use a copy you already have

Writes medicine/disease_medicines.csv (one row per label and medicine) and
medicine/disease_medicine_summary.csv (one row per label).
"""

import argparse
import hashlib
import urllib.request
from pathlib import Path

import pandas as pd

FOLDER = Path(__file__).resolve().parent
REPODB_URL = "https://ndownloader.figshare.com/files/7341422"  # figshare item 3811674, "repoDB (Final Database)"
REPODB_MD5 = "61afd7c7adcfbc576c202e2fb05475b8"

# The labels of both models. 20 classes: model/mainmodel.ipynb (ConvNeXt, used by the backend).
# 6 classes: dataset/processed/settings.json.
MODEL_LABELS = {
    "20-class": ["acne", "basal cell carcinoma", "bullous pemphigoid", "cellulitis", "eczema", "folliculitis",
                 "herpes zoster", "impetigo", "lichen planus", "melanoma", "molluscum contagiosum", "nevus",
                 "pityriasis rosea", "psoriasis", "rosacea", "scabies", "seborrheic keratoses",
                 "squamous cell carcinoma", "urticaria", "vitiligo"],
    "6-class": ["acne", "eczema", "psoriasis", "melanoma", "benign_nevus", "fungal_infection"],
}
SCOPE_ORDER = {"exact": 0, "related": 1, "broader": 2}


def md5(path):
    return hashlib.md5(path.read_bytes()).hexdigest()


def get_repodb(path):
    if path is None:
        path = FOLDER / ".cache" / "repodb_full.csv"
        if not path.is_file():
            path.parent.mkdir(exist_ok=True)
            print("Downloading repoDB from", REPODB_URL)
            urllib.request.urlretrieve(REPODB_URL, path)
    path = Path(path)
    if md5(path) != REPODB_MD5:
        raise ValueError(f"{path} is not the expected repoDB full.csv (MD5 differs).")
    return pd.read_csv(path)


def build(repodb):
    mapping = pd.read_csv(FOLDER / "label_indications.csv", keep_default_na=False)
    excluded = pd.read_csv(FOLDER / "excluded_drugs.csv", keep_default_na=False)
    approved = repodb[repodb["status"] == "Approved"]

    all_labels = sorted(set(sum(MODEL_LABELS.values(), [])))
    missing = sorted(set(all_labels) - set(mapping["label"]))
    extra = sorted(set(mapping["label"]) - set(all_labels))
    if missing or extra:
        raise ValueError(f"label_indications.csv does not match the model labels: missing {missing}, unknown {extra}")
    for label, rows in mapping.groupby("label"):
        if (rows["scope"] == "none").any() and len(rows) > 1:
            raise ValueError(f"{label} has scope 'none' and indications at the same time.")
    used = mapping[mapping["scope"] != "none"]
    if not used["scope"].isin(SCOPE_ORDER).all():
        raise ValueError("scope must be exact, related, broader or none.")

    known = set(zip(approved["ind_name"], approved["ind_id"]))
    unknown = [pair for pair in zip(used["repodb_indication"], used["umls_id"]) if pair not in known]
    if unknown:
        raise ValueError(f"These indications are not approved indications in repoDB: {unknown}")

    pairs = used.merge(approved, left_on=["repodb_indication", "umls_id"], right_on=["ind_name", "ind_id"])
    stale = excluded.merge(pairs[["label", "drug_name"]].drop_duplicates(), how="left", indicator=True)
    stale = stale[stale["_merge"] == "left_only"]
    if len(stale):
        raise ValueError(f"excluded_drugs.csv lists drugs that are not candidates for that label:\n{stale}")
    pairs = pairs.merge(excluded[["label", "drug_name"]], how="left", indicator=True)
    pairs = pairs[pairs["_merge"] == "left_only"].drop(columns="_merge")

    pairs["scope_rank"] = pairs["scope"].map(SCOPE_ORDER)
    medicines = (pairs.sort_values(["label", "drug_name", "scope_rank", "repodb_indication"])
                 .groupby(["label", "drug_name", "drug_id"], as_index=False)
                 .agg(scope=("scope", "first"),
                      repodb_indications=("repodb_indication", "; ".join),
                      umls_ids=("umls_id", "; ".join)))
    medicines = medicines.rename(columns={"drug_name": "generic_name", "drug_id": "drugbank_id"})
    medicines["scope_rank"] = medicines["scope"].map(SCOPE_ORDER)
    medicines = medicines.sort_values(["label", "scope_rank", "generic_name"]).drop(columns="scope_rank")

    summary = []
    for label in all_labels:
        rows = medicines[medicines["label"] == label]
        notes = mapping.loc[(mapping["label"] == label) & (mapping["note"] != ""), "note"]
        summary.append({
            "label": label,
            "models": ", ".join(name for name, labels in MODEL_LABELS.items() if label in labels),
            "medicines": len(rows),
            "exact_match_medicines": int((rows["scope"] == "exact").sum()),
            "generic_names": "; ".join(rows["generic_name"]),
            # Explain labels without medicines, or whose medicines all come from a less specific indication.
            "note": " | ".join(notes) if not (rows["scope"] == "exact").any() else "",
        })
    return medicines.reset_index(drop=True), pd.DataFrame(summary)


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--repodb", help="Path to repoDB full.csv; downloaded when omitted.")
    arguments = parser.parse_args()
    medicines, summary = build(get_repodb(arguments.repodb))
    medicines.to_csv(FOLDER / "disease_medicines.csv", index=False)
    summary.to_csv(FOLDER / "disease_medicine_summary.csv", index=False)
    print(summary[["label", "models", "medicines", "exact_match_medicines"]].to_string(index=False))
    print(f"\n{len(medicines)} label-medicine rows, {medicines['generic_name'].nunique()} different medicines.")


if __name__ == "__main__":
    main()
