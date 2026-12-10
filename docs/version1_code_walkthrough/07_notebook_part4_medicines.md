# Part 7. Notebook `model/mainmodel.ipynb`, Part 4: medicines (section 28) and the `medicine/` tables

## Purpose

- **Role:** section 28 links each disease label to the generic medicines approved for it, using the public repoDB
  database.
- **Independent:** needs nothing from the other parts of the notebook and runs on its own.
- **Output:** general reference information for the app, not a prescription.

| | |
|---|---|
| Cells | 65 (markdown), 66 (code, 96 lines) |
| Input | repoDB `full.csv` (10,800 drug–indication rows from DrugCentral; only the 6,677 "Approved" rows are used), downloaded from figshare item 3811674 into `medicine/.cache/repodb_full.csv` |
| Hand-checked inputs | `medicine/label_indications.csv` (52 rows), `medicine/excluded_drugs.csv` (27 rows) |
| Outputs | `medicine/disease_medicines.csv` (225 rows, 190 different medicines), `medicine/disease_medicine_summary.csv` (22 rows) |
| Source | Brown & Patel, *Scientific Data* 2017, https://doi.org/10.6084/m9.figshare.3811674.v1 |

**Cell 65 (markdown)** says the section runs on its own, covers the 20 ConvNeXt classes and the 6 classes of
`dataset/processed`, and points to `medicine/README.md` before the app shows any medicine. It explains the two
hand-checked files and that the cell stops if a label is missing, an indication is not an approved repoDB indication,
or an excluded drug is not a candidate for its label.

---

## Code walkthrough

### 1. Cell 66, lines 1–5 — Imports

```python
import hashlib
import urllib.request
from pathlib import Path

import pandas as pd
```


- **Explanation:** `hashlib` (MD5 check), `urllib.request` (download), `Path` and pandas. The section imports its own
  libraries so it does not depend on cell 2.

### 2. Cell 66, lines 7–10 — Paths, download address and checksum

```python
medicine_folder = Path("../medicine")  # relative to this notebook (model/)
repodb_path = None                     # None downloads repoDB once; or the path of a full.csv you already have
REPODB_URL = "https://ndownloader.figshare.com/files/7341422"  # figshare item 3811674, "repoDB (Final Database)"
REPODB_MD5 = "61afd7c7adcfbc576c202e2fb05475b8"
```


- **Explanation:** Tables are written to `../medicine`, relative to the notebook in `model/`. `repodb_path = None`
  downloads the file once; a path uses a copy already on disk. `REPODB_URL` is figshare's direct link to `full.csv`.
- **How it works:** MD5 turns a file into a 32-character fingerprint. If figshare ever served a different file, the
  fingerprint would differ and the cell would stop.

### 3. Cell 66, lines 12–19 — The labels of both models

```python
# The labels of both models. 20 classes: `selected_diseases` in section 2. 6 classes: dataset/processed/settings.json.
MEDICINE_MODEL_LABELS = {
    "20-class": ["acne", "basal cell carcinoma", "bullous pemphigoid", "cellulitis", "eczema", "folliculitis",
                 "herpes zoster", "impetigo", "lichen planus", "melanoma", "molluscum contagiosum", "nevus",
                 "pityriasis rosea", "psoriasis", "rosacea", "scabies", "seborrheic keratoses",
                 "squamous cell carcinoma", "urticaria", "vitiligo"],
    "6-class": ["acne", "eczema", "psoriasis", "melanoma", "benign_nevus", "fungal_infection"],
}
```


- **Explanation:** The 20 ConvNeXt classes (the same as `selected_diseases`) and the 6 classes of the older
  `dataset/processed` set, which adds `benign_nevus` and `fungal_infection`. Together they make 22 distinct labels.

### 4. Cell 66, line 20 — Scope order

```python
SCOPE_ORDER = {"exact": 0, "related": 1, "broader": 2}
```


- **Explanation:** How specific a match is: `exact` (the disease or its subtype), `related` (a closely related
  condition), `broader` (a wider group that includes the disease). Lower numbers are preferred.

### 5. Cell 66, lines 23–33 — `get_repodb`

```python
def get_repodb(path=None):
    if path is None:
        path = medicine_folder / ".cache" / "repodb_full.csv"
        if not path.is_file():
            path.parent.mkdir(exist_ok=True)
            print("Downloading repoDB from", REPODB_URL)
            urllib.request.urlretrieve(REPODB_URL, path)
    path = Path(path)
    if hashlib.md5(path.read_bytes()).hexdigest() != REPODB_MD5:
        raise ValueError(f"{path} is not the expected repoDB full.csv (MD5 differs).")
    return pd.read_csv(path)
```


- **How it works:** Without a path, uses `medicine/.cache/repodb_full.csv`, downloading it with
  `urlretrieve` if it is not there yet. Either way the file's MD5 must equal `61afd7c7…`. Returns the table.
- **Example:** Each row looks like `drug_name="Adapalene", drug_id="DB00210", ind_name="Acne Vulgaris",
  ind_id="C0001144", status="Approved"`. `DB…` is a DrugBank ID; `C…` is a UMLS concept ID for the disease.

### 6. Cell 66, lines 36–39 — Loading the hand-checked files

```python
def build_disease_medicines(repodb):
    mapping = pd.read_csv(medicine_folder / "label_indications.csv", keep_default_na=False)
    excluded = pd.read_csv(medicine_folder / "excluded_drugs.csv", keep_default_na=False)
    approved = repodb[repodb["status"] == "Approved"]
```


- **Explanation:** `label_indications.csv` has columns `label, repodb_indication, umls_id, scope, note`;
  `excluded_drugs.csv` has `label, drug_name, reason`. Only approved repoDB rows are kept.
- **How it works:** `keep_default_na=False` keeps empty notes as `""` rather than `NaN`.

### 7. Cell 66, lines 41–45 — Check 1: every label is mapped, and no unknown label

```python
    all_labels = sorted(set(sum(MEDICINE_MODEL_LABELS.values(), [])))
    missing = sorted(set(all_labels) - set(mapping["label"]))
    extra = sorted(set(mapping["label"]) - set(all_labels))
    if missing or extra:
        raise ValueError(f"label_indications.csv does not match the model labels: missing {missing}, unknown {extra}")
```


- **How it works:** `sum(lists, [])` joins the two label lists; the set difference finds labels missing from the
  mapping or not belonging to any model.

### 8. Cell 66, lines 46–51 — Check 2: valid scopes

```python
    for label, rows in mapping.groupby("label"):
        if (rows["scope"] == "none").any() and len(rows) > 1:
            raise ValueError(f"{label} has scope 'none' and indications at the same time.")
    used = mapping[mapping["scope"] != "none"]
    if not used["scope"].isin(SCOPE_ORDER).all():
        raise ValueError("scope must be exact, related, broader or none.")
```


- **Explanation:** A label marked `none` (no reliable medicine) must have no other rows; every other scope must be
  `exact`, `related` or `broader`.

### 9. Cell 66, lines 53–56 — Check 3: every mapped indication exists in repoDB

```python
    known = set(zip(approved["ind_name"], approved["ind_id"]))
    unknown = [pair for pair in zip(used["repodb_indication"], used["umls_id"]) if pair not in known]
    if unknown:
        raise ValueError(f"These indications are not approved indications in repoDB: {unknown}")
```


- **How it works:** The set of `(indication name, UMLS ID)` pairs among approved rows. A typo in either column of the
  mapping stops the cell instead of silently matching nothing.

### 10. Cell 66, line 58 — Joining labels to approved drugs

```python
    pairs = used.merge(approved, left_on=["repodb_indication", "umls_id"], right_on=["ind_name", "ind_id"])
```


- **Explanation:** Each mapped indication brings every approved drug listed for it. One label can get the same drug
  through several indications.

### 11. Cell 66, lines 59–62 — Check 4: no stale exclusions

```python
    stale = excluded.merge(pairs[["label", "drug_name"]].drop_duplicates(), how="left", indicator=True)
    stale = stale[stale["_merge"] == "left_only"]
    if len(stale):
        raise ValueError(f"excluded_drugs.csv lists drugs that are not candidates for that label:\n{stale}")
```


- **How it works:** A left join with `indicator=True` adds a `_merge` column; `left_only` marks an excluded drug that
  is not a candidate for its label. That would mean the exclusion list is out of date, so the cell stops.

### 12. Cell 66, lines 63–64 — Removing excluded drugs

```python
    pairs = pairs.merge(excluded[["label", "drug_name"]], how="left", indicator=True)
    pairs = pairs[pairs["_merge"] == "left_only"].drop(columns="_merge")
```


- **Explanation:** The same join in the other direction keeps only candidates that are not excluded (an *anti-join*).
- **Example:** Amphotericin B is removed from acne with the reason "An antifungal; not an acne medicine (labelling
  noise)".

### 13. Cell 66, lines 66–74 — One row per label and medicine

```python
    pairs["scope_rank"] = pairs["scope"].map(SCOPE_ORDER)
    medicines = (pairs.sort_values(["label", "drug_name", "scope_rank", "repodb_indication"])
                 .groupby(["label", "drug_name", "drug_id"], as_index=False)
                 .agg(scope=("scope", "first"),
                      repodb_indications=("repodb_indication", "; ".join),
                      umls_ids=("umls_id", "; ".join)))
    medicines = medicines.rename(columns={"drug_name": "generic_name", "drug_id": "drugbank_id"})
    medicines["scope_rank"] = medicines["scope"].map(SCOPE_ORDER)
    medicines = medicines.sort_values(["label", "scope_rank", "generic_name"]).drop(columns="scope_rank")
```


- **How it works:** Sorts so the most specific scope comes first, then groups by label and drug: `scope` takes the
  first (most specific) value, and the indications and UMLS IDs are joined with `"; "`. Columns are renamed to
  `generic_name` and `drugbank_id`, and rows are ordered by label, scope and name.

### 14. Cell 66, lines 76–89 — The per-label summary

```python
    summary = []
    for label in all_labels:
        rows = medicines[medicines["label"] == label]
        notes = mapping.loc[(mapping["label"] == label) & (mapping["note"] != ""), "note"]
        summary.append({
            "label": label,
            "models": ", ".join(name for name, labels in MEDICINE_MODEL_LABELS.items() if label in labels),
            "medicines": len(rows),
            "exact_match_medicines": int((rows["scope"] == "exact").sum()),
            "generic_names": "; ".join(rows["generic_name"]),
            # Explain labels without medicines, or whose medicines all come from a less specific indication.
            "note": " | ".join(notes) if not (rows["scope"] == "exact").any() else "",
        })
    return medicines.reset_index(drop=True), pd.DataFrame(summary)
```


- **Explanation:** For each of the 22 labels: which models use it, how many medicines, how many exact matches, all
  generic names, and a note. The note is shown only when no medicine is an exact match, explaining an empty label or
  one whose medicines all come from less specific indications.
- **Example:** `cellulitis` has 64 medicines and 0 exact matches; its note joins the mapping's notes, such as "Covers
  cellulitis and other bacterial skin infections" and "Broad antibiotic label; includes hospital (intravenous)
  antibiotics". `rosacea` has 0, and its note explains why (see the table below).

### 15. Cell 66, lines 92–96 — Building and saving the tables

```python
disease_medicines, disease_medicine_summary = build_disease_medicines(get_repodb(repodb_path))
disease_medicines.to_csv(medicine_folder / "disease_medicines.csv", index=False)
disease_medicine_summary.to_csv(medicine_folder / "disease_medicine_summary.csv", index=False)
print(disease_medicine_summary[["label", "models", "medicines", "exact_match_medicines"]].to_string(index=False))
print(f"\n{len(disease_medicines)} label-medicine rows, {disease_medicines['generic_name'].nunique()} different medicines.")
```


- **Explanation:** Runs the build, writes the two CSVs to `medicine/` and prints the counts per label and the totals.

---

## The `medicine/` tables

| File | Rows | Columns | Made by |
|---|---:|---|---|
| `label_indications.csv` | 52 | `label`, `repodb_indication`, `umls_id`, `scope` (34 exact, 6 related, 5 broader, 7 none), `note` | Hand-checked |
| `excluded_drugs.csv` | 27 | `label`, `drug_name`, `reason` | Hand-checked |
| `disease_medicines.csv` | 225 | `label`, `generic_name`, `drugbank_id`, `scope` (151 exact, 13 related, 61 broader), `repodb_indications`, `umls_ids` | Section 28 |
| `disease_medicine_summary.csv` | 22 | `label`, `models`, `medicines`, `exact_match_medicines`, `generic_names`, `note` | Section 28 |

### Medicines per label (as generated on 4 December 2026)

| Label | Models | Medicines | Exact |
|---|---|---:|---:|
| acne | 20-class, 6-class | 19 | 19 |
| basal cell carcinoma | 20-class | 4 | 4 |
| benign_nevus | 6-class | 0 | 0 |
| bullous pemphigoid | 20-class | 0 | 0 |
| cellulitis | 20-class | 64 | 0 |
| eczema | 20-class, 6-class | 28 | 20 |
| folliculitis | 20-class | 2 | 2 |
| fungal_infection | 6-class | 22 | 21 |
| herpes zoster | 20-class | 3 | 3 |
| impetigo | 20-class | 3 | 3 |
| lichen planus | 20-class | 1 | 1 |
| melanoma | 20-class, 6-class | 10 | 10 |
| molluscum contagiosum | 20-class | 0 | 0 |
| nevus | 20-class | 0 | 0 |
| pityriasis rosea | 20-class | 0 | 0 |
| psoriasis | 20-class, 6-class | 36 | 36 |
| rosacea | 20-class | 0 | 0 |
| scabies | 20-class | 3 | 3 |
| seborrheic keratoses | 20-class | 0 | 0 |
| squamous cell carcinoma | 20-class | 1 | 0 |
| urticaria | 20-class | 27 | 27 |
| vitiligo | 20-class | 2 | 2 |

- **Rosacea is empty on purpose:** repoDB's rosacea entries are for ocular rosacea (eye drops and corticosteroids),
  and corticosteroids can worsen skin rosacea.
- **Squamous cell carcinoma:** only bleomycin, through a broader indication.

### How the app could use them

- **Not used yet:** nothing in the backend or the Android app reads these tables.
- **How to attach them:** a join on the label, for example
  `predictions.merge(pd.read_csv("medicine/disease_medicine_summary.csv"), on="label")`.
- **Before use:** `medicine/README.md` asks for a dermatologist or pharmacist to review the hand-checked files.
- **Licence:** the figshare item has no licence set, while the paper is CC BY 4.0.
