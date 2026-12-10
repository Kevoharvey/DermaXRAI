# CLAUDE.md

DermaXRAI (Derma-X-R{AI}) is a student/research project (DEPI): an Android app sends a skin photo to a Python
backend, which runs a 20-class skin-disease classifier trained on the Derm1M dataset and returns the top classes plus
generic medicines for the top class. It is not a medical device; keep the "not a diagnosis" disclaimers.

## Layout

| Path | What |
|---|---|
| `model/mainmodel.ipynb` | **The whole ML pipeline in one notebook**: data cleaning, training, evaluation, medicine tables |
| `model/dermaxrai_predictor.py` | Inference for the backend (ConvNeXt ensemble); must match the notebook's preprocessing |
| `model/data_audit/` | `image_flags.csv` (audit flags reused by the notebook) and the audit report |
| `model/*.md` | Experiment notes (`convnext_experiments.md` = current model and results) |
| `backend/` | FastAPI server (`server.py`), tests (`test_server.py`) |
| `android/DermaXRAI/` | Kotlin + Jetpack Compose app (package `com.codenytra.amme.dermaxrai`) |
| `medicine/` | Disease → generic medicine tables from repoDB, plus two hand-checked input CSVs |
| `docs/` | Project overview (version 2) and a line-by-line walkthrough (version 1, pinned to commit `798a966`) |
| `dataset/processed/` | Older 6-class pipeline outputs (not used by the current model) |

Not in git (see `.gitignore`): the Derm1M CSVs and image folders (symlinked into `model/`), `*.pth` weights,
`*.npy`, most `*.csv` run outputs, `medicine/.cache/`.

## Commands

```bash
pip install -r backend/requirements.txt          # backend + inference deps (also pulls model/requirements.txt)
python backend/server.py                          # http://localhost:8000/docs ; needs the two .pth files in model/
pytest backend/                                   # uses a fake model, no weights needed
jupyter notebook model/mainmodel.ipynb            # run from model/ (paths are relative to it)
```

Training deps beyond `requirements.txt`: `timm`, `scipy`, `opencv-python`, `seaborn`. On this Mac the system
`python3` has everything; `.venv` does not have pandas/torch.

## The notebook (`model/mainmodel.ipynb`)

Four parts, **section numbers 1–28 are referenced from `backend/`, `medicine/README.md` and `docs/`; keep them stable**
(update those references if a section moves).

**One switch picks the model:** `model_name` in section 2 is `"convnext"`, `"swin_t"` or `"resnet18"`. All settings
(including `runsToTrain`, the list of ConvNeXt runs to train, and `convnextCacheFolders`, `convnextPretrained`, `runCrossValidation`)
live in that one cell. It sets `uses_part_2` / `uses_part_3`; every training or evaluation cell of the other part
prints "Skipped", so "Run All" works for each choice. New action cells in Parts 2–3 must check these flags.

| Part | Sections | Notes |
|---|---|---|
| 1. Data | 1–11 | Always run. Reads CSVs, groups, cleans labels, checks images, keeps 20 classes, split, audit, per-epoch sampling |
| 2. Swin-T / ResNet18 | 12–19 | Only when `model_name` is `swin_t` / `resnet18`. Refuses to overwrite an existing `run_name` |
| 3. ConvNeXt | 20–27 | Only when `model_name` is `convnext`. Backend model = average of `convnext_base_22k_v1` + `convnext_base_22k_cap16_v1`; 27 = 5-fold CV (off unless `run_cross_validation = True`) |
| 4. Medicines | 28 | Always runs, needs nothing else; rebuilds `medicine/disease_medicines.csv` and `disease_medicine_summary.csv` |

Data pipeline invariants (do not break them):

- The split is reused from `dropout_040_run_training.csv` / `_validation.csv` and verified column by column.
  Cleaning changes that alter `data` make section 9 stop on purpose. Expected sizes: 45,972 images in the 20 classes
  → 36,777 train / 9,195 val → after the audit 32,966 train (incl. 2,061 recovered subtypes) / 7,007 clean val.
- A **group** (YouTube video, PubMed article, IIYI/Reddit/Twitter post, textbook page) never spans train and val.
  Exact pixel copies (`pixel_hash`) and near-duplicate clusters (audit flags) never span them either.
- `training_pool` and `full_validation_data` never change after section 9; Part 3 image caches are keyed on them.
- Images are read only through `load_image` (EXIF rotation, ICC → sRGB, alpha on white). Part 3 pads to a square
  with (124, 116, 104); `dermaxrai_predictor.py` must keep the same preprocessing.
- Quote scores on the **"clean, max 5 per group"** validation view.
- `fast_mode = True` trains on 300 images per class per epoch; set `False` for a real run.
- ConvNeXt cache folders default to `model/dermaxrai_cache` (and `_288`); point them elsewhere if the disk is small.

To check a refactor of Part 1, run sections 1–11 before and after and compare the resulting tables
(`data`, `training_pool`, `full_validation_data`, `clean_training_pool`, `extra_training_rows`,
`clean_validation_data`, `training_rows`); they must be identical.

## Code style

- The team wants **easy, student-level code**: plain step-by-step pandas/PyTorch, descriptive names, small cells,
  and **a comment above every block of code** saying what it does. Markdown before each section explains why.
- Prefer clarity over cleverness; keep behaviour identical when simplifying.
- Commits use conventional prefixes (`feat:`, `fix:`, `docs:`, `refactor:`, `chore:`).

## Privacy and safety

- The backend never writes photos to disk and never logs images or predictions; keep it that way.
- Medicine tables are general information, not prescriptions, and have not been reviewed by a clinician.
- Derm1M is CC BY-NC 4.0 (non-commercial); check the repoDB data licence before publishing.
