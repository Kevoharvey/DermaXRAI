# DermaXRAI, Version 2: Project overview and development journey

What DermaXRAI is for, how it is built, how it grew, and where it stands.

DermaXRAI is an AI-powered mobile application that utilizes image processing and neural networks to analyze skin
images and classify them into potential skin condition categories. The project aims to make preliminary skin condition
information more accessible by combining computer vision techniques with mobile application development, supporting
skin health awareness.

---

## 1. Introduction

**DermaXRAI** (*Derma-X-R{AI}* in the README) is a skin-disease image classifier with an Android app.

- **How it works:** the user photographs a skin problem → the model inside the app analyses it, offline → the app shows
  the **3 most likely of 20 conditions** with probabilities, and the generic medicines approved for the most likely
  one.
- **The name:** *derma* (skin) + *X-ray* + *XAI* (explainable AI).
- **What it is:** an educational/research project. Two ConvNeXt models trained on Derm1M (public, non-commercial
  licence) plus hand-checked extra photos. Every part of the app and server says the result is **not a medical
  diagnosis**.
- **The problem:** people often cannot tell whether a skin change needs attention.
  - A quick, private first look that ranks likely conditions can help them decide to seek care.
  - It always recommends a dermatologist; it does not replace that care.

**The 20 conditions:** acne, basal cell carcinoma, bullous pemphigoid, cellulitis, eczema, folliculitis, herpes
zoster, impetigo, lichen planus, melanoma, molluscum contagiosum, nevus, pityriasis rosea, psoriasis, rosacea,
scabies, seborrheic keratoses, squamous cell carcinoma, urticaria, vitiligo.

| Part | Folder | In one sentence |
|---|---|---|
| Model training | `model/mainmodel.ipynb` | One notebook downloads and cleans Derm1M and the extra photos, trains and compares models, and builds the medicine tables |
| Data exploration | `EDANotebook.ipynb` | A separate notebook: the data before cleaning, the cleaning log, the data after, and the extra datasets |
| Inference and API | `model/dermaxrai_predictor.py`, `backend/` | An optional FastAPI server with the same two models, for testing on a computer; the app does not use it |
| Phone model | `model/convert_to_litert.py` | Turns the two trained models into one LiteRT file for the app |
| Case database | `model/make_case_database.py` | Turns 9,217 Derm1M case texts into a searchable database for the chat |
| Android app | `android/DermaXRAI/` | Kotlin/Jetpack Compose app: onboarding, a camera with a face-and-light check, a result screen with medicines, a chat about the cases, care screens |
| Medicine data | `medicine/` | Tables linking each label to approved generic medicines from repoDB |

---

## 2. Requirements

The README's "Project goals" and the app's screens, compared with the code.

### 2.1 Functional requirements

| # | Requirement | Source | Status | Evidence |
|---|---|---|---|---|
| F1 | Classify selected skin conditions from a photo | README goal | **Implemented** | 20-class ConvNeXt ensemble (section 9) |
| F2 | Let users give a photo (camera or gallery) | README goal | **Implemented** | `CameraActivity` with capture and gallery |
| F3 | Check photo quality before capture | App design | **Implemented** | ML Kit face count + brightness |
| F4 | Show the prediction with probabilities | README goal | **Implemented** | Result screen lists the top 3 |
| F5 | Evaluate the model with suitable metrics | README goal | **Implemented** | Accuracy, macro F1 and per-class reports on internal validation |
| F6 | Connect the model to the app | README goal | **Implemented** | Both networks run inside the app with LiteRT |
| F7 | Light/dark/system theme | App screens | **Implemented** | `ThemeViewModel` + `ThemePreferences` |
| F8 | Medicine information per condition | Commits `7562cb3`, `d352b31` | **Implemented** | `MedicineTable` looks up the top class; the result screen shows the first two |
| F9 | Medical disclaimer and guidance | README, app | **Implemented** | Onboarding page 3, home pill, result screen, medicines box, About |
| F10 | Chat about the skin conditions | Team request | **Implemented** | EmbeddingGemma for Biomedicine finds matching cases, Gemma 4 E2B answers from them, both on the phone (`features/chat`) |

### 2.2 Non-functional requirements

| Requirement | Status | Evidence |
|---|---|---|
| Privacy: photos stay on the phone | **Met** | The app has no internet permission; camera photos are deleted after the analysis |
| Robust input handling | **Met** | 400 / 413 / 415 / 422 responses, tested (section 10) |
| Response time | **Met on the emulator** | About 1 s per photo in the Android emulator on an Apple-silicon Mac; not yet measured on a real phone |
| Reproducibility | **Met** | Fixed seeds, pinned dataset revision, pinned `timm`, crash-resume of training runs |
| Hardware | **Met** | Training and inference run on CUDA, Apple-silicon MPS or CPU |
| Licensing | **Met** | Derm1M CC BY-NC 4.0, used for non-commercial research; extra photos used under their own licences and credited per file; the repoDB paper (CC BY 4.0) is cited |

---

## 3. Technologies

| Area | Technology | Version (as declared) | Used for |
|---|---|---|---|
| Language (ML, server) | Python | 3.14 (README badge, team's environment) | Notebooks, predictor, server |
| Deep learning | PyTorch | ≥ 2.1 (tested 2.11.0 + CUDA 12.8, 2.15.0 CPU; MPS on Apple silicon) | Training and inference |
| Model library | timm | 1.0.31 (pinned) | ConvNeXt-Base architecture and weights |
| Vision | torchvision | unpinned | Swin-T and ResNet18 baselines, transforms, Swin-T audit features |
| Data | pandas, NumPy, scikit-learn, SciPy | unpinned | Tables, splits, metrics, graph components |
| Images | Pillow (with ImageCms), OpenCV | unpinned | Decoding, EXIF, colour profiles; colour audit |
| Plots | Matplotlib, seaborn | unpinned | Training curves, confusion matrices, EDA |
| Dataset hosting | Hugging Face Hub | ≥ 2.5 | Gated download of Derm1M, browser sign-in |
| Extra data | Fitzpatrick17k, SkinDisNet, Wikimedia Commons, Open-i | — | Extra training photos for small classes |
| Web API | FastAPI, Starlette, Uvicorn | ≥ 0.115, —, ≥ 0.30 | HTTP server |
| Tests (server) | pytest, httpx | unpinned | API tests with a fake model |
| Language (app) | Kotlin | 2.4.0 | Android app |
| UI | Jetpack Compose, Material 3 | Compose BOM 2025.12.00 | All screens |
| Camera | CameraX | 1.4.2 / 1.6.2 (both declared) | Preview and capture |
| On-device ML | LiteRT | 2.5.0 | Runs the skin model on the phone |
| On-device chat | LiteRT-LM with Gemma 4 E2B and EmbeddingGemma for Biomedicine | 0.21.0 | Answers questions and finds the cases for them |
| On-device ML | ML Kit face detection | 16.1.7 | Face count in the quality check |
| Photo rotation | AndroidX ExifInterface | 1.4.1 | Turns camera photos upright |
| Build | Gradle, Android Gradle Plugin | 9.5.0, AGP 9.3.3; JDK 21 daemon; Java 11 target | Android build |
| Android levels | minSdk / targetSdk / compileSdk | 26 / 36 / 37 | Android 8.0 and newer |
| Medicine data | repoDB (Brown & Patel 2017) | figshare item 3811674 v1 | Drug–indication pairs |
| Design | Figma, Google Stitch | — | UI design (link in `android/README.md`) |
| Hardware (training) | RTX 4050 Laptop GPU, 6 GB; Apple-silicon MacBook Air (MPS) | — | About 10–14 min per ConvNeXt-Base epoch on the RTX 4050, 24–30 min on the MacBook Air |

---

## 4. Architecture

```mermaid
flowchart TB
    subgraph Offline["1. Offline training (model/mainmodel.ipynb)"]
        D[(Derm1M on Hugging Face)] --> C[Clean, deduplicate,<br/>20 classes, audit]
        X[(Extra photos:<br/>Fitzpatrick17k, SkinDisNet,<br/>Wikimedia, Open-i)] --> E[Hand check, copy check,<br/>same cleaning]
        C --> S[Source-based split<br/>36,677 train / 9,169 val]
        E --> T
        S --> T[Train ConvNeXt-Base ×2<br/>AdamW, cosine, fp16]
        T --> W[(Two .pth weight files)]
        R[(repoDB)] --> M[(medicine/*.csv)]
    end
    subgraph Online["2. Prediction on the phone"]
        subgraph App["Android app"]
            O[Onboarding] --> H[Home / Skin tabs]
            H --> K[Camera + face/light check]
            K --> V[Result screen + ViewModel]
            V --> P[SkinClassifier<br/>preprocess → 2 models → average]
            P --> L[MedicineTable<br/>for the top class]
            L -- "top 3 + probabilities + medicines" --> V
        end
    end
    W -- "convert_to_litert.py" --> P
    M --> L
```

1. **Everything runs on the phone:** the app captures and checks the photo, runs the model and shows the results.
2. **Nothing is sent:** the app has no internet permission.
3. **Same preprocessing:** the app and the Python predictor repeat the notebook's validation transform (pad with the
   ImageNet mean colour, resize to 224, normalise).
4. **Medicines are a table lookup:** the app holds a copy of `medicine/disease_medicines.csv`; no model chooses them.
5. **The server is optional:** `backend/` runs the same model on a computer and is the reference for the app's results.

---

## 5. Development journey

From `git log` and the dated reports in `model/`.

- **In numbers (September to December 2026):** 141 commits across all branches, 16 branches (`main`, `dev` and
  14 feature branches), 18 pull requests.

- **Contributors:**
  - Kevin Harvey;
  - Basmala Eslam;
  - Ahmed Esmail;
  - Ebram Malak;
  - Jan George.

| Date | Milestone | Commits / evidence |
|---|---|---|
| 20 Sep 2026 | Repository created | `1b457bd` Initial commit (Basmala Eslam) |
| 21–22 Sep | README; project renamed SkinAI → DermaXAI → DermaXRAI → DermaXR{AI} → Derma-X-R{AI}; team rules (branch per task, PRs into `dev`); badges | About 40 README commits |
| 22 Sep | First code: docs, a model file, dataset loading with pandas, `requirements.txt`, an `android/` placeholder | `990171c`, `26964ad`, `58f1c3d`, `5380c1b` |
| 9 Oct | UI design linked (Figma) | `7eabd96` (Ahmed Esmail) |
| 14–19 Oct | Derm1M split and class balancing; then cleaning and a first small model | `ef547fd` (Basmala Eslam), PR #11, `25f541c` |
| 25–27 Oct | Data and training review: colour audit, coverage, notebook review; docs and dependency refactor | `model/data_review.md`, `color_cleaning_report.md`, `training_improvement_report.md`, `notebook_review.md`; PR #13 |
| 3 Nov | One notebook (`mainmodel.ipynb`) replaces the test notebooks; Hugging Face login guide; ResNet18 baseline (accuracy 0.5041, macro F1 0.4152) | `bed74a3`, `e108dbf`, PR #14, `simple_run_1_baseline.md` |
| 10 Nov | Android app source (Compose screens, camera, onboarding, settings); Swin-Tiny option; direct Hugging Face download | `421eff1` (Ahmed Esmail), `81acad9` |
| 24 Nov | Fix: validation crop matches training; class-frequency correction (logit adjustment) | `4d20db2` |
| 28 Nov | ConvNeXt-Base model, inference module and results: macro F1 0.4279 → 0.5671; data audit | `983596b` (Basmala Eslam), PR #15, `data_audit_report.md` |
| 4 Dec | Backend server and tests; Android API client and result view model; disease → medicine tables, merged into the notebook; project docs | `8b46be6`, `93a3a45`, `4f05435`, `3369d6e` |
| 4–6 Dec | Notebook rewritten as commented student-level code in three parts (sections 1–22); `/predict` returns medicines; CUDA/MPS/CPU support; crash resume | `2a62daa`, `e772366`, `7562cb3`, `85c48d3`, `e6e9a41`; PRs #17–#20 |
| 5–8 Dec | Extra training photos: Fitzpatrick17k, SkinDisNet, Wikimedia (250 of 1,262 kept by hand), Open-i (221 of 481); stricter cleaning (pixel copies, blank, greyscale, unnamed YouTube frames) | `5bd5594`, `4d442d5`, `1580d43`, `9adb2dd`, `8542335`; PRs #17, #22 |
| 6–9 Dec | Hugging Face sign-in through the browser instead of a pasted token | `ac0b888`, `07ecf29`; PR #23 |
| 8–10 Dec | EDA notebook (before, cleaning log, after, extra data) | `0d08525`, `d3b4005` (Jan George), `824535c` |
| 10 Dec | Run without YouTube frames; every trained model ranked; docs simplified; README status "Completed" | `e9bf06f`, `be4fdc6`; PRs #24–#27 |
| 11 Dec | Medicines on the result screen; backend switched to the cleaned-data v2 pair | `d352b31`, `9103c6b` |

### The data in numbers

From the EDA notebook (`EDANotebook.ipynb`) and the data audit.

| Step | Number |
|---|---|
| Raw Derm1M rows | 413,210 |
| Source-based split | 36,677 training / 9,169 validation |
| Clean Derm1M images of the 20 classes | 39,088 |
| Training images | 30,224 (77.3 %) |
| Clean validation images | 6,831 (17.5 %) |
| Recovered subtype images (training only) | 2,033 (5.2 %), from 2,061 subtype labels restored |
| Validation images that matched a training image | 485, left out of the clean score |
| Conflicting labels found | 904 records, 102 clusters mixing melanoma and nevus |
| YouTube share after cleaning | 13 % of the clean images (psoriasis kept 34 % of its rows) |
| Largest / smallest class after cleaning | 14.6 : 1 → 12.7 : 1 |
| Extra public photos (training only) | 2,080; scabies +87 %, pityriasis rosea +35 %; class gap 13.3 : 1 → 10.7 : 1 |
| repoDB approved drug–condition pairs | 6,677 |

### How the model improved

Internal validation, from `model/convnext_experiments.md`. The first six rows use the older split (9,169
validation images, all of them scored):

| Step | Model | Accuracy | Macro F1 |
|---|---|---:|---:|
| Baseline | ResNet18 (`simple_run_1`) | 0.5041 | 0.4152 |
| Fine-tune layer 4 | ResNet18 (`gpu_run_1`) | 0.5119 | 0.4279 |
| Transformer baseline | Swin-T | 0.508 | 0.449 |
| New backbone | ConvNeXt-Tiny | 0.5716 | 0.5106 |
| Bigger pre-training | ConvNeXt-Base, ImageNet-22K | 0.6084 | 0.5568 |
| Ensemble | Base + Base (cap 16 frames/video) | 0.6152 | 0.5671 |

From 10 December 2026 the scores use the current split and the "clean, max 5 per group" view (6,351 validation images:
no copies or unhelpful frames, at most 5 per video, post, article or page). The last column scores the same two
ensembles on the 6,560 validation images that are not YouTube frames:

| Step | Model | Accuracy | Macro F1 | Without YouTube (acc / F1) |
|---|---|---:|---:|---|
| Same ensemble, new view | Base + Base (cap 16 frames/video) | 0.627 | 0.563 | 0.663 / 0.590 |
| Cleaned data + extra images | Base (`cleandata_v2`) + Base without YouTube (`cleandata_noyt_v2`) | **0.640** | **0.572** | **0.669 / 0.592** |

- **Gains came from:** better backbones, then cleaner training data.
- **Without YouTube frames:** both ensembles score higher (+0.036 and +0.029 accuracy), because YouTube
  labels contain the most noise; the current pair still leads (0.669 against 0.663).
- **Working method:** a branch per task → pull request into `dev` → `dev` into `main`, as the README asks.

---

## 6. Files and folders

### 6.1 Overview

| Path | Kind | Purpose |
|---|---|---|
| `README.md` | Docs | Goals, setup, team rules, infographic |
| `CLAUDE.md` | Docs | Short guide to the layout, commands and notebook rules |
| `requirements.txt` | Config | Notebook environment |
| `.gitignore` | Config | Keeps data, weights, CSVs, caches and build outputs out of git |
| `EDANotebook.ipynb` | Source | Exploratory data analysis of Derm1M and the extra datasets |
| `backend/server.py` | Source | FastAPI app: `/health`, `/predict` (classes + medicines) |
| `backend/test_server.py` | Tests | 13 API tests (14 cases) with a fake model |
| `backend/requirements.txt`, `backend/README.md` | Config, docs | Server dependencies; how to run and connect the app |
| `model/dermaxrai_predictor.py` | Source | Loads checkpoints, preprocesses, predicts on CUDA, MPS or CPU |
| `model/mainmodel.ipynb` | Source | The whole pipeline, 199 cells in 3 parts, sections 1–22 |
| `model/requirements.txt` | Config | Inference dependencies (`timm` pinned) |
| `model/*.md` | Docs | Reports: data review, colour cleaning, coverage, notebook review, baseline, model, ConvNeXt experiments |
| `model/data_audit/` | Data, report | Audit flags (`image_flags.csv`, reused by section 10) and the audit report |
| `model/external_data/` | Docs, hand checks | How the extra photos are found and checked; `wikimedia_review.csv`, `openi_review.csv` |
| `model/*.csv`, `*.npy`, `*.log`, `IIYI/`, `youtube/` … | Generated, git-ignored | Split tables, probabilities, logs, Derm1M images |
| `medicine/label_indications.csv`, `excluded_drugs.csv` | Hand-checked data | Label → repoDB indication mapping; excluded drugs |
| `medicine/disease_medicines.csv`, `disease_medicine_summary.csv` | Generated data | 225 label–medicine rows; 22-label summary |
| `medicine/README.md` | Docs | Source, method, coverage, licence notes |
| `android/README.md` | Docs | Figma link |
| `android/DermaXRAI/` | Android project | Gradle build and the `app` module |
| `dataset/processed/` | Generated data | Older 6-class pipeline outputs (not used by the current model) |
| `docs/` | Docs | This overview and the line-by-line code walkthrough |

### 6.2 Android source (package `com.codenytra.amme.dermaxrai`)

| Folder | Files | Role |
|---|---|---|
| (root) | `DermaApp.kt`, `MainActivity.kt` | Application object (global theme state); main screen with tabs and bottom bar |
| `core/data/model` | `RoutineStep.kt`, `ScanResult.kt` | Data classes for routine steps and for the answer of a scan |
| `core/data/local` | `SkinClassifier.kt`, `PhotoReader.kt`, `PillowResize.kt`, `MedicineTable.kt` | The model on the phone, its photo preparation, and the medicine lookup |
| `core/data/local` | `CaseSearch.kt`, `ChatPrompt.kt`, `ChatModel.kt`, `ModelFiles.kt` | The chat: case search, prompt, Gemma, and the large model files |
| `core/utils` | `OnboardingUtiles.kt`, `PermissionsUtiles.kt`, `ThemePreferences.kt` | SharedPreferences flags, camera permission check, saved theme |
| `ui/navigation` | `AppDestinations.kt`, `CradleBottomBar.kt` | Tabs and the floating bottom bar with the scan button |
| `ui`, `ui/theme` | `DermaComponents.kt`, `Color.kt`, `Type.kt`, `Theme.kt` | Shared components, colour sets, typography, theme |
| `features/onboarding` | 5 files | Launcher activity and three intro pages |
| `features/home` | 8 files | Home tab, with the last scan saved on the phone (`LastScanStore`) |
| `features/scan` | 7 files | Camera, face check, overlays, result screen (with the medicines card) and view model |
| `features/chat` | 3 files | Chat screen, its view model, and the first-use screen for the Gemma file |
| `features/routine` | 3 files | Skin tab: care routine |
| `features/settings` | 7 files | Settings, theme view model, About |

### 6.3 The notebook (`model/mainmodel.ipynb`)

One switch, `modelName` in section 2.1, picks `"convnext"`, `"swin_t"` or `"resnet18"`; "Run All" works for each.

| Part | Sections | What they do |
|---|---|---|
| 1. Data | 1–11 | Libraries; settings (2); optional Hugging Face sign-in (2a); Derm1M download (3); extra photos (3a–3f); labels (4); groups (5); colour space (6); quality and exact copies (7); 20 classes (8); split (9); audit and fixes (10); extra photos added (10a); per-epoch sampling (11) |
| 2. Train and evaluate | 12–21 | Image preparation and caches (12); batches (13); optional features (14); ConvNeXt functions and table of runs (15); training (16); evaluation and ranking (17); ensembles and flip (18); weight soup and distillation (19, optional); prediction of single images (20) |
| 3. Medicines | 22 | Rebuilds `medicine/disease_medicines.csv` and `disease_medicine_summary.csv` from repoDB |

---

## 7. Features

| Feature | State | What the user sees | What happens underneath |
|---|---|---|---|
| Onboarding | Working | 3 swipeable pages; Start unlocks after ticking the disclaimer | Saves a flag so it shows once |
| Bottom navigation | Working | Home, Skin, centre scan button | `MainActivity` switches tabs; scan opens the camera |
| Live camera check | Working | Green "good" overlay with capture button, or "bad" sheet with tips and flash | ML Kit counts faces; average brightness ≥ 35 % |
| Gallery upload | Working | Pick any photo | Skips the face check; useful for body lesions |
| Skin analysis | **Working end to end** | Loading → top 3 conditions with percentages, or a clear error with retry | Photo → LiteRT, on the phone → two ConvNeXt-Base models → averaged probabilities |
| Medicines | **Working** | Under the findings: up to 2 generic medicines for the top condition, each with its match (exact, related, broader), and a "not a prescription" box; a note when there are none | The app looks up the top class in its copy of `medicine/disease_medicines.csv` |
| Error handling | Working | Different messages for no image, bad image, and a model that cannot run | `ScanException.Reason` |
| Theme | Working | Light, dark, or follow system | Saved in SharedPreferences; the whole app recolours |
| Camera permission shortcut | Working | Switch opens system app settings | `ACTION_APPLICATION_DETAILS_SETTINGS` |
| Home and care routine | Built | Welcome, the last scan's results, scan card, routine cards, tips; 4 morning steps with ingredients | Compose screens in `features/home` and `features/routine` |
| About page | Built | Logo and disclaimer | `features/settings` |
| Server health check | Working | — | `GET /health` lists models, device, classes and whether medicines loaded |

---

## 8. Running it

### 8.1 Run the server (optional)

```bash
pip install -r backend/requirements.txt
python backend/server.py
```

1. **Start-up:** `create_app` builds the FastAPI app. In `lifespan` it loads the two weight files from `model/` (or
   from `--weights` / `DERMAXRAI_WEIGHTS`) on the chosen device (CUDA, else MPS, else CPU), loads the medicine tables
   from `medicine/`, and creates a lock.
2. **Listening:** Uvicorn on `0.0.0.0:8000`; API docs at `http://localhost:8000/docs`.
3. **No weights:** the server stops with a message saying where to put them. **No medicine tables:** it still runs and
   answers `"medicines": null`.
4. **Tests** need no weights:

```bash
pytest backend/
```

### 8.2 Run the app

1. Open `android/DermaXRAI` in Android Studio.
2. Make the model file once with `model/convert_to_litert.py` (see `android/README.md`, section 2).
3. Run the debug build. The first launch shows onboarding: tick the acknowledgement and press Start.
4. Press the centre scan button and allow the camera.
5. Hold the face in the oval in good light until the overlay turns green, then capture (or choose a gallery photo).
6. The result screen shows "Analyzing your photo…", then the top three conditions and the medicines card.

### 8.3 One scan, step by step

| Step | Where | Detail |
|---|---|---|
| 1 | `CameraActivity` | Saves a JPEG to the cache folder and starts `ScanResultActivity` with its URI |
| 2 | `ScanResultViewModel` | State `Loading`; calls `SkinClassifier` |
| 3 | `PhotoReader` | Decodes, converts to sRGB, puts transparent parts on white, rotates by EXIF |
| 4 | `PillowResize` | Pads to a square and resizes to 224, with the same pixels as Pillow |
| 5 | `SkinClassifier` | Runs `skin_model.tflite`: normalises, runs both models, averages; the app takes the top 3 |
| 6 | `MedicineTable` | Finds the medicines of the top class |
| 7 | `ScanResultViewModel` | `Success` with the result, or the error reason; a result below 40 % asks for another photo |
| 8 | `ScanResultActivity` | Shows the findings as percentages and the medicines card, or the error with "Try again" / "Take another photo" |

- **Example response** (from `backend/README.md`): basal cell carcinoma 59.67 %, squamous cell carcinoma 37.67 %,
  melanoma 1.4 %; medicines for basal cell carcinoma: fluorouracil, imiquimod, sonidegib, vismodegib (all exact).

### 8.4 Reproduce the model

1. In section 2 of `model/mainmodel.ipynb`: `modelName = "convnext"`, `useExternalImages = True`,
   `runsToTrain = ["convnext_base_22k_cleandata_v2", "convnext_base_22k_cleandata_noyt_v2"]`.
2. Run sections 1–11 (data, extra photos, audit).
3. Run the ConvNeXt cells of Part 2 (see `model/convnext_experiments.md`, section 6).

It needs:

- a Hugging Face account that accepted Derm1M's terms (section 2a signs in through the browser);
- a CUDA GPU (the team used 6 GB) or an Apple-silicon Mac (slower);
- `convnextCacheFolders` pointed at a disk with room for the image caches;
- `timm` and `scipy` installed as well as the root `requirements.txt`.

---

## 9. Algorithms

| Algorithm | Purpose | Where |
|---|---|---|
| Pixel-hash deduplication | Remove exact copies, including copies of validation images | Notebook sections 7, 9 |
| `StratifiedGroupKFold` split | Keep class balance; keep each video/post/page on one side | Section 9 |
| Data audit with Swin-T features and neighbour votes | Flag generic frames, near-duplicates (cosine ≥ 0.93) and likely wrong labels | Section 10 |
| Difference hash + colour check | Find copies of Derm1M images among the extra photos | Section 10a |
| Class weighting (`1/√count`), label smoothing 0.1 | Handle imbalance and noisy labels | Section 15 |
| Transfer learning, ConvNeXt-Base 22K | Strong pretrained features for a small, noisy dataset | Sections 15–16 |
| AdamW, warmup + cosine, fp16, gradient accumulation, drop-path | Stable, memory-efficient fine-tuning on a 6 GB GPU | Sections 15–16 |
| uint8 memmap image cache | Remove the CPU image-decoding bottleneck | Section 12 |
| Probability-averaging ensemble | +0.010 accuracy, +0.008 macro F1 over the better single model (clean, max 5) | Section 18, predictor |
| ICC → sRGB, pad-to-square preprocessing | Same colours and geometry as training | Predictor |
| Face count + mean luma | Simple photo-quality gate | `FaceQualityAnalyzer` |
| Join / anti-join with scope priority | Build medicine tables | Section 22 |

---

## 10. Testing and debugging

### 10.1 Tests and their results

| Test | What it checks | Result |
|---|---|---|
| `backend/test_server.py` (13 test functions, 14 cases) | Health endpoint; ranked prediction format; default `top_k` = 3; `top_k` limits (422, two cases); not an image (400); truncated image (400); empty body (400); oversize (413); multipart form (415); curl's default content type accepted; medicines for the top class; a label without medicines explains why; missing medicine tables | **14 passed in 1.70 s**: re-run while writing (11 Dec 2026, project `.venv`) |
| Predictor vs training evaluation | Same class on 30 validation images | Earlier pair: 30 / 30, within 0.0016. Current pair: 30 / 30, within 0.0019 (CPU float32 vs MPS float16) |
| App vs backend (`PhoneModelTest`) | The model in the app gives the backend's 20 probabilities | 39 photos, also rotated, mirrored, transparent and gray: largest difference 0.0018 (29 Dec 2026, emulator) |
| App unit tests | The resize equals Pillow's pixels; the medicine lookup | 6 passed |
| Corrupt ICC profile | Edge case in the predictor | Clear HTTP 400 answer: checked by hand on 4 Dec 2026 |
| Notebook leak checks | No file or group in both training and validation; no extra photo that copies a Derm1M image | Assertions in sections 9, 10 and 10a |
| Medicine table checks | Every label mapped; valid scopes; indications exist in repoDB; no stale exclusions | Assertions in section 22 |

### 10.2 Problems found and fixed

| Problem found | How it was found | Fix | Source |
|---|---|---|---|
| Early stopping could stop before the lower learning rate was tried | Notebook review, reproduced with a real scheduler | Scheduler patience 1; check that early-stopping patience ≥ LR patience + 2 | `notebook_review.md` §1 |
| Re-running cells mixed old model state with a fresh epoch counter | Notebook review | Model and optimiser created together; a new timestamped output folder per run | §2 |
| Silent validation looked like a stall | Notebook review | Batch progress bars for training and validation | §3 |
| Confusion-matrix plot hid five diagnoses | Notebook review | Plot and report corrected | §5 |
| Validation crop did not match training; no class-frequency correction | Comparing transforms | Commit `4d20db2` | git |
| Missing downloads could silently change the class list | Data review | Require the 20 labels and 95 % coverage | `data_review.md` |
| Label noise in YouTube frames (52 % of psoriasis training images) | Data audit | Audit flags and cleaning; the current pair trains on cleaned data, one model without YouTube | `data_audit_report.md`, `convnext_experiments.md` |
| A 64-bit fingerprint called 173 different Fitzpatrick17k photos copies | Checks by eye | 256-bit difference hash plus a colour check: 6 copies | `external_data/README.md` §4 |
| Wikimedia searches matched petrol stations, roof shingles, barnacles | Hand check | Only photos marked `keep = yes` are used (250 of 1,262) | `external_data/README.md` §3 |
| A crash lost a half-trained run | Long runs on a laptop | Crash resume; a half-trained run is never skipped | `e6e9a41` |
| Wrong repoDB link (404) | User report | Versioned `.v1` DOI | `79bd210` |
| App showed a hard-coded "96.4%" model accuracy | Connecting the app to the server | Removed; the app shows the server's probabilities | `8b46be6` |

---

## 11. Challenges and solutions

| Challenge | Solution |
|---|---|
| **Noisy labels.** Derm1M labels come from captions; YouTube frames are often mislabelled | Data audit (generic frames, likely wrong labels, near-duplicates); cleaned training data; a model without YouTube; "clean, max 5 per group" scoring view |
| **Few images for some classes** (pityriasis rosea, scabies, cellulitis, impetigo) | Extra photos from four licensed sources, hand-checked, checked for copies and cleaned like Derm1M; training only, so scores stay comparable |
| **Class imbalance.** 1,916 psoriasis vs 104 pityriasis rosea validation images | `1/√count` class weights; balanced sampling and logit adjustment in earlier runs; macro F1 as the main metric |
| **Leakage** through frames of the same video, copies and extra photos | Group-aware split; leak assertions; extra photos compared with every Derm1M image |
| **Small GPU (6 GB).** ConvNeXt-Base has 87.6 M parameters | Mixed precision; batch 16 with 2-step accumulation |
| **Slow training input.** CPU JPEG decoding was the bottleneck | One-time uint8 memmap cache of resized images |
| **Long runs on a laptop** | Crash resume; MPS support so the Mac can train |
| **Training–serving skew.** Colours and geometry must match | The predictor and the app repeat the exact transform and handle EXIF and ICC; a test compares them |
| **Running the model on a phone.** Two networks of 350 MB each | One LiteRT file with 16-bit weights (352 MB); an 8-bit file was half the size but changed 7 % of the top classes |
| **Reliable medicine data** | Public repoDB, hand-checked mapping with scopes, exclusion list, assertions; a disclaimer on every list |
| **Dataset access** | Gated Hugging Face dataset; optional browser sign-in in section 2a (a link and a short code, no token to paste; cached on the machine, never saved in the notebook or git) |

---

## 12. Current status (29 December 2026)

| Component | Status |
|---|---|
| Model | Trained; two-model ensemble at accuracy 0.640, macro F1 0.572 on "clean, max 5 per group", 0.669 / 0.592 without YouTube frames |
| Inference module | Complete; used by the server; CUDA, MPS or CPU |
| Backend | Complete and optional; 14 tests pass |
| Android scan flow | Complete end to end on the phone, offline, with the medicines card; tested on the emulator, not yet on a real phone |
| Other Android screens | Designed and built: onboarding, home, care routine, settings, theme, About |
| Medicine data | Built, hand-checked and shown in the app as general information |
| Documentation | Reports for each model stage, a code walkthrough and this overview |

The README's status badge: **Completed**.

---

## 13. Conclusion

DermaXRAI works as a full system: the app turns a phone photo into a ranked list of 20 skin conditions with a
ConvNeXt ensemble that runs on the phone, with general medicine information for the top one.

**Strongest parts:**

- **Data handling:** deduplication, a group-aware split, a data audit of label noise, checked extra photos.
- **Prediction path:** the same preprocessing in training, on the server and on the phone, checked by tests.
- **Measured progress:** every model change compared on the same split; macro F1 0.42 → 0.57.
- **Cleaner data paid off:** the cleaned-data pair beats the earlier pair (0.640 against 0.627 accuracy on the clean
  view).

**Next steps (suggestions):**

1. Evaluate on an external dataset of real patient photos.
2. Add data to the smaller classes and collect more examples of rare conditions.
3. Explanation maps (Grad-CAM/XRAI) and scan history in the app.
4. A clinical review of the medicine tables.
