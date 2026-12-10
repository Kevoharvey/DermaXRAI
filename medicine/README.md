# 💊 Disease → generic medicine tables

Links each disease label of the DermaXRAI models to the generic medicines approved for it.

- **Covers:** the 20 classes of the ConvNeXt model the backend uses, and the 6 classes of `dataset/processed`.
- **What it is:** general information, **not a prescription**. The classifier is right on only about 60 % of the
  validation images, and a medicine depends on the patient, so the app must never present these names as advice.

---

## 1.  🗂️ Files

| File | What it is |
|---|---|
| `disease_medicine_summary.csv` | One row per label: which model uses it, how many medicines, their generic names, and a note when there is no reliable match |
| `disease_medicines.csv` | One row per label and medicine: generic name, DrugBank ID, match `scope`, and the repoDB indications and UMLS IDs it came from |
| `label_indications.csv` | Hand-checked: which repoDB indications count for each label, and why some labels have none |
| `excluded_drugs.csv` | Hand-checked: drugs removed from a label, with the reason (labelling noise, withdrawn from the market, or not an active treatment) |

- **Rebuilt by:** section 28 of `model/mainmodel.ipynb`, which also checks the two hand-made files.
- **Joining with an image manifest:** merge on the label, for example
  `manifest.merge(pd.read_csv("medicine/disease_medicine_summary.csv"), on="label", how="left")`.
- **Why per label:** the medicine data is kept once per label instead of copied onto each of the 106,000 image rows.

---

## 2.  📚 Source

[repoDB](https://doi.org/10.6084/m9.figshare.3811674.v1) (Brown & Patel, *Scientific Data* 2017,
[paper](https://pmc.ncbi.nlm.nih.gov/articles/PMC5349249/)) lists drug–indication pairs from DrugCentral.

- **Used:** only its 6,677 "Approved" pairs.
- **Download:** section 28 of `model/mainmodel.ipynb` (Part 4, which runs on its own) downloads `full.csv` (1 MB)
  from figshare, checks its MD5, and keeps it in `medicine/.cache/` (git-ignored).
- **Own copy:** set `repodb_path` in that cell.

⚠️ **Note:** check the licence before publishing. The repoDB paper is CC BY 4.0, but the figshare data item has no
licence set. Cite the paper whenever this data is shown or shared.

---

## 3.  🎯 Match scope

| Scope | Meaning | Example |
|---|---|---|
| `exact` | The indication is the disease or one of its subtypes | Acne Vulgaris → acne |
| `related` | A closely related condition | Erysipelas → cellulitis, Contact Dermatitis → eczema |
| `broader` | A wider group that includes the disease | Infection of skin and/or subcutaneous tissue → cellulitis |

---

## 4.  📊 Coverage

| Result | Labels |
|---|---|
| Exact matches | acne, basal cell carcinoma, eczema, folliculitis, fungal_infection, herpes zoster, impetigo, lichen planus, melanoma, psoriasis, scabies, urticaria, vitiligo |
| Only broader matches | cellulitis (64 antibiotics, including hospital intravenous ones), squamous cell carcinoma (bleomycin only, not skin-specific) |
| No medicines | benign_nevus and nevus (a benign mole usually needs none), pityriasis rosea (usually clears on its own), bullous pemphigoid, molluscum contagiosum, seborrheic keratoses, rosacea (below) |

### ⚠️ Rosacea is empty on purpose

- repoDB's rosacea entries are an **ocular**-rosacea label: eye drops and corticosteroids.
- Corticosteroids can make **skin** rosacea worse.
- The usual skin treatments (metronidazole gel, azelaic acid, ivermectin cream) are not listed for it.

---

## 5.  ⚠️ Limitations

- **Old snapshot (2016–2017):** newer medicines are missing, such as dupilumab for eczema or cemiplimab for skin
  squamous cell carcinoma. Some older entries are rarely used today.
- **International names (INN):** some differ from US names: Aciclovir (acyclovir), Calcipotriol (calcipotriene),
  Valaciclovir (valacyclovir).
- **Broad approval labels:** systemic corticosteroids appear under psoriasis and eczema because their labels list
  them, even though they are rarely the first choice.
- **Not clinically reviewed:** the two hand-made files were checked by a non-clinician. A dermatologist or pharmacist
  must review them before the app shows any medicine names.
