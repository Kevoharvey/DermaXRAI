# CLAUDE.md

DermaXRAI (Derma-X-R{AI}) is a student/research project (DEPI): an Android app runs a 20-class skin-disease classifier
trained on the Derm1M dataset on the phone, offline, and shows the top classes plus generic medicines for the top
class. A chat answers questions from Derm1M case texts with Gemma 4 E2B, also on the phone. The Python backend runs the
same classifier on a computer; the app does not use it. It is not a medical device; keep the "not a diagnosis" disclaimers.

## Layout

| Path | What |
|---|---|
| `model/mainmodel.ipynb` | **The whole ML pipeline in one notebook**: data cleaning, extra images, training, evaluation, medicine tables |
| `model/dermaxrai_predictor.py` | Inference for the backend (ConvNeXt ensemble); must match the notebook's preprocessing |
| `model/convert_to_litert.py` | Makes the app's model file `skin_model.tflite` (352 MB, git-ignored) from the two `.pth` files |
| `model/make_case_database.py` | Makes the chat's `cases.db` and copies the search model into the app (both git-ignored); `test_case_search.py` scores the search |
| `model/make_phone_test.py` | Makes the photos and backend answers for the Android test `PhoneModelTest` (git-ignored) |
| `model/data_audit/` | `image_flags.csv` (audit flags reused by the notebook) and the audit report |
| `model/external_data/` | README and hand checks for the extra training images from outside Derm1M (images live outside the repo) |
| `model/*.md` | Experiment notes (`convnext_experiments.md` = current model and results) |
| `backend/` | FastAPI server (`server.py`), tests (`test_server.py`) |
| `android/DermaXRAI/` | Kotlin + Jetpack Compose app (package `com.codenytra.amme.dermaxrai`); the model code is in `core/data/local` |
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

Three parts, **section numbers 1–22 are referenced from `backend/`, `medicine/README.md` and `model/*.md`; keep them
stable** (update those references if a section moves). `docs/` describes commit `798a966` and its old numbering (1–28).

**One switch picks the model:** `modelName` in section 2.1 is `"convnext"`, `"swin_t"` or `"resnet18"`. All settings
(including `runsToTrain`, the list of ConvNeXt runs to train, `convnextCacheFolders`, `useExternalImages`, the `cv*`
cross-validation settings and `runCrossValidation`) live in section 2 (2.1 the ones changed often, 2.2 the rest), each
listed in a markdown table there. Part 2 cells check `modelName in ["resnet18", "swin_t"]` or `modelName == "convnext"`,
so "Run All" works for each choice. New action cells in Part 2 must check `modelName` too.

| Part | Sections | Notes |
|---|---|---|
| 1. Data | 1–11 | Always run. Reads CSVs, extra images from outside Derm1M (3a–3f, 10a; training only), groups, cleans labels, checks images, keeps 20 classes, split, audit, per-epoch sampling |
| 2. Train and evaluate | 12–21 | Swin-T / ResNet18 cells run when `modelName` is `swin_t` / `resnet18` (refuse to overwrite an existing `runName`); ConvNeXt cells when it is `convnext`. Backend model = average of `convnext_base_22k_cleandata_v2` + `convnext_base_22k_cleandata_noyt_v2`; 21 = 5-fold CV (`runCrossValidation`; `cvData = "cleaned_plus_external"` adds the extra images to every training fold, after a leak check against all Derm1M images) |
| 3. Medicines | 22 | Always runs, needs nothing else; rebuilds `medicine/disease_medicines.csv` and `disease_medicine_summary.csv` |

Data pipeline invariants (do not break them):

- The split is reused from `dropout_040_run_training.csv` / `_validation.csv` and verified column by column.
  Cleaning changes that alter `df` make section 9 stop on purpose. Expected sizes: 45,972 images in the 20 classes
  → 36,777 train / 9,195 val → after the audit 32,966 train (incl. 2,061 recovered subtypes) / 7,007 clean val.
- A **group** (YouTube video, PubMed article, IIYI/Reddit/Twitter post, textbook page) never spans train and val.
  Exact pixel copies (`pixel_hash`) and near-duplicate clusters (audit flags) never span them either.
- `trainingPool` and `validationPool` never change after section 10.11; the ConvNeXt image caches are keyed on them.
- Images are read only through `loadImage` (EXIF rotation, ICC → sRGB, alpha on white). ConvNeXt pads to a square
  with (124, 116, 104); `dermaxrai_predictor.py` and the app (`PhotoReader.kt`, `PillowResize.kt`) must keep the same
  preprocessing.
- Quote scores on the **"clean, max 5 per group"** validation view.
- `fastMode = True` trains on 300 images per class per epoch; set `False` for a real run.
- ConvNeXt cache folders default to `model/dermaxrai_cache` (and `_288`); point them elsewhere if the disk is small.

To check a refactor of Part 1, run sections 1–11 before and after and compare the resulting tables
(`df`, `trainingPool`, `validationPool`, `cleanTrainingPool`, `subtypeRows`, `externalRows`, `cleanValidation`,
`trainingRows`); they must be identical.

## Code style

- The team wants **easy, student-level code**: plain step-by-step pandas/PyTorch, descriptive names, small cells,
  and **a comment above every block of code** saying what it does. Markdown before each section explains why.
- Prefer clarity over cleverness; keep behaviour identical when simplifying.
- Commits use conventional prefixes (`feat:`, `fix:`, `docs:`, `refactor:`, `chore:`).

## Privacy and safety

- The app has no internet permission (ML Kit's is removed in the manifest); photos never leave the phone. Keep it so.
- The backend never writes photos to disk and never logs images or predictions; keep it that way.
- Medicine tables are general information, not prescriptions, and have not been reviewed by a clinician.
- Derm1M is CC BY-NC 4.0 (non-commercial); check the repoDB data licence before publishing.
