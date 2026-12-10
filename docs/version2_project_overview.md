# DermaXRAI — Version 2: Project Overview and Development Journey

This document explains DermaXRAI as a whole: what it is for, how it is built, how it developed, where it stands and
how to present it. It describes the repository on branch `feature/disease-medicine-dataset` at commit `798a966`
(4 December 2026). The line-by-line explanation of every file is in **Version 1**
([`version1_code_walkthrough/`](version1_code_walkthrough/00_scope_and_reading_guide.md)); this document points to
its parts as "V1 Part N".

**How to read the claims:**

- Statements about behaviour come from reading the code.
- Numbers come from the repository's own reports (`model/*.md`, logs) or from checks run while writing, which are
  named as such.
- Where something is inferred rather than recorded, it says **(inferred)**.
- Planned work is labelled **planned**, and suggestions are labelled **suggestion**.

---

## 1. Introduction

**DermaXRAI** (written *Derma-X-R{AI}* in the README) is a skin-disease image classifier with an Android app. A user
photographs a skin problem, the app sends the photo to a Python server, and the server answers with the three most
likely of **20 skin conditions** and their probabilities. The name combines *derma* (skin), *X-ray* and *XAI*
(explainable AI).

**What it is:** an educational and research project. A ConvNeXt deep-learning model was trained on Derm1M, a
public dermatology dataset with a non-commercial licence. Every part of the app and the server says the result is
not a medical diagnosis.

**What problem it addresses:** people often cannot tell whether a skin change needs attention. A quick, private
first look that ranks the likely conditions, and that always recommends a dermatologist, can help them decide to
seek care. It is not a substitute for that care.

**The 20 conditions:** acne, basal cell carcinoma, bullous pemphigoid, cellulitis, eczema, folliculitis, herpes
zoster, impetigo, lichen planus, melanoma, molluscum contagiosum, nevus, pityriasis rosea, psoriasis, rosacea,
scabies, seborrheic keratoses, squamous cell carcinoma, urticaria, vitiligo.

**The four parts of the repository:**

| Part | Folder | In one sentence |
|---|---|---|
| Model training | `model/` | One Jupyter notebook downloads and cleans Derm1M, trains and compares models, and builds the final ensemble |
| Inference and API | `model/dermaxrai_predictor.py`, `backend/` | A FastAPI server loads the two trained models and answers `POST /predict` |
| Android app | `android/DermaXRAI/` | A Kotlin/Jetpack Compose app with onboarding, a camera with a face-and-light check, a result screen and care screens |
| Medicine reference data | `medicine/` | Tables linking each label to approved generic medicines from repoDB (not yet used by the app) |

---

## 2. Requirements

The README's "Project Goals" list the intended requirements. The table compares them, and the requirements implied
by the app's screens, with the code.

### 2.1 Functional requirements

| # | Requirement | Source | Status | Evidence |
|---|---|---|---|---|
| F1 | Classify selected skin conditions from a photo | README goal | **Implemented** | 20-class ConvNeXt ensemble (V1 Parts 3, 6) |
| F2 | Let users provide a photo through the app (camera or gallery) | README goal | **Implemented** | `CameraActivity` with capture and gallery (V1 Part 9) |
| F3 | Check photo quality before capture | App design | **Implemented (faces only)** | ML Kit face count + brightness (V1 Part 9) |
| F4 | Show the prediction with probabilities | README goal | **Implemented** | Result screen lists top 3 (V1 Part 9) |
| F5 | Evaluate the model with suitable metrics | README goal | **Implemented, internal only** | Accuracy, macro F1, per-class report on internal validation; no independent test (V1 Part 6) |
| F6 | Integrate the model into the app | README goal | **Implemented differently** | Through a server, not on the device |
| F7 | On-device inference and mobile model conversion | README (Android, Deep Learning) | **Planned, not done** | LiteRT is declared but unused (V1 Part 11) |
| F8 | Analysis history | README (Android) | **Planned, not done** | Home shows a fixed sample (V1 Part 10) |
| F9 | Explanation (heat) maps | App text ("XRAI") | **Not implemented** | Placeholder on the result screen (V1 Part 9) |
| F10 | Personalised care routine and reminders | App screens | **UI only** | Fixed routine; reminder switch schedules nothing (V1 Part 10) |
| F11 | Light/dark/system theme | App screens | **Implemented** | `ThemeViewModel` + `ThemePreferences` (V1 Parts 8, 10) |
| F12 | Arabic interface | Arabic comments and previews | **Not implemented** | No `values-ar`; switch commented out (V1 Part 11) |
| F13 | Medicine information per condition | Branch `feature/disease-medicine-dataset` | **Data built, not integrated** | `medicine/*.csv` (V1 Part 7) |
| F14 | Medical disclaimer and guidance | README, app | **Implemented** | Onboarding page 3, home pill, result screen, About; the server sends one too (not displayed) |

### 2.2 Non-functional requirements

| Requirement | Status | Evidence |
|---|---|---|
| Privacy: the server does not store photos | **Met** | Photo kept in memory only; logs hold no image data (`backend/README.md`, V1 Part 1) |
| Privacy: the phone does not keep photos | **Not met** | Captures stay in the app cache (V1 Part 9) |
| Transport security in production | **Met for release builds** | Release refuses `http://` (V1 Part 11) |
| Robust input handling | **Met** | 400 / 413 / 415 / 422 responses, tested (V1 Parts 1, 2) |
| Response time | **Reported, not re-measured** | About 1 s per photo on an Apple-silicon CPU (`backend/README.md`) |
| Reproducibility | **Partly met** | Fixed seeds, pinned dataset revision, pinned `timm`; root requirements incomplete (V1 Part 11) |
| Licensing | **Constrained** | Derm1M CC BY-NC 4.0 (non-commercial); repoDB item without a licence, paper CC BY 4.0 |

---

## 3. Technologies

| Area | Technology | Version (as declared) | Used for |
|---|---|---|---|
| Language (ML, server) | Python | 3.14 (README badge, team's environment) | Notebook, predictor, server |
| Deep learning | PyTorch | ≥ 2.1 (tested 2.11.0 + CUDA 12.8, 2.15.0 CPU) | Training and inference |
| Model library | timm | 1.0.31 (pinned) | ConvNeXt-Base / Tiny architectures and weights |
| Vision | torchvision | unpinned | Swin-T and ResNet18 baselines, transforms |
| Data | pandas, NumPy, scikit-learn, SciPy | unpinned | Tables, splits, metrics, graph components |
| Images | Pillow (with ImageCms), OpenCV | unpinned | Decoding, EXIF, colour profiles; colour audit |
| Plots | Matplotlib, seaborn | unpinned | Training curves, confusion matrices |
| Dataset hosting | Hugging Face Hub | — | Gated download of Derm1M |
| Web API | FastAPI, Starlette, Uvicorn | ≥ 0.115, —, ≥ 0.30 | HTTP server |
| Tests (server) | pytest, httpx | unpinned | API tests with a fake model |
| Language (app) | Kotlin | 2.2.10 | Android app |
| UI | Jetpack Compose, Material 3 | Compose BOM 2025.12.00 | All screens |
| Camera | CameraX | 1.4.2 / 1.6.2 (both declared) | Preview and capture |
| On-device ML | ML Kit face detection | 16.1.7 | Face count in the quality check |
| Networking | `HttpURLConnection`, `org.json`, coroutines | Android built-in | Upload and parse |
| Build | Gradle, Android Gradle Plugin | 9.5.0, AGP 9.3.3; JDK 21 daemon; Java 11 target | Android build |
| Android levels | minSdk / targetSdk / compileSdk | 26 / 36 / 37 | Android 8.0 and newer |
| Medicine data | repoDB (Brown & Patel 2017) | figshare item 3811674 v1 | Drug–indication pairs |
| Design | Figma, Google Stitch | — | UI design (link in `android/README.md`) |
| Hardware (training) | RTX 4050 Laptop GPU, 6 GB | — | About 10–14 min per ConvNeXt-Base epoch (`convnext_experiments.md`) |

---

## 4. Architecture

```mermaid
flowchart TB
    subgraph Offline["1. Offline training (model/mainmodel.ipynb)"]
        D[(Derm1M on Hugging Face)] --> C[Clean, deduplicate,<br/>20 classes]
        C --> S[Group-aware split<br/>36,777 train / 9,195 val]
        S --> T[Train ConvNeXt-Base ×2<br/>AdamW, cosine, fp16]
        T --> W[(Two .pth weight files)]
        R[(repoDB)] --> M[(medicine/*.csv)]
    end
    subgraph Online["2. Online prediction"]
        subgraph App["Android app"]
            O[Onboarding] --> H[Home / Skin tabs]
            H --> K[Camera + face/light check]
            K --> V[Result screen + ViewModel]
            V --> A[DermaApi]
        end
        subgraph Srv["Python server"]
            F[FastAPI /predict] --> P[DermaXRAIPredictor<br/>preprocess → 2 models → average]
        end
        A -- "POST raw photo bytes" --> F
        F -- "JSON: top 3 + probabilities" --> A
    end
    W --> P
```

**Design in four sentences:**

1. The app is a **thin client**: it captures and checks the photo and shows results, but holds no model.
2. The server is **stateless**: each request is independent, and photos are never written to disk.
3. **One preprocessing function** is shared in spirit between training and serving: the predictor repeats the
   notebook's validation transform exactly (pad with the ImageNet mean colour, resize to 224, normalise).
4. **Configuration** connects the two sides: the server address goes from `local.properties` into
   `BuildConfig.API_BASE_URL`. Debug builds may use `http://`; release builds must use `https://`.

V1 Part 12 has the detailed sequence diagram, the dependency map and the error translation at each boundary.

---

## 5. Development journey

The timeline below comes from the 67 commits in `git log` and from the dated reports in `model/`. Two author names,
"Kevin Harvey" (commits made on GitHub) and "Kevoharvey" (local commits), appear to be the same contributor
**(inferred)**. Other contributors are Basmala Eslam (also "BasmalaEslam") and Ahmed Esmail.
`model/convnext_experiments.md` names Ismaiel as the holder of the weight files.

| Date | Milestone | Commits / evidence |
|---|---|---|
| 20 Sep 2026 | Repository created | `1b457bd` Initial commit (BasmalaEslam) |
| 21–22 Sep | Project identity and rules: README written; project renamed SkinAI → DermaXAI → DermaXRAI → DermaXR{AI} → Derma-X-R{AI}; development rules (branch per task, PRs into `dev`); badges | About 40 README commits |
| 22 Sep | First code: documentation files, a model file, dataset loading with pandas, `requirements.txt`, an `android/` placeholder | `990171c`, `26964ad`, `58f1c3d`, `5380c1b` |
| 9 Oct | UI design linked (Figma) | `7eabd96` (Ahmed Esmail) |
| 14–19 Oct | Derm1M split and class balancing; then cleaning and a first small model | `ef547fd` (Basmala Eslam), PR #11, `25f541c` |
| 25–27 Oct | Data and training review: colour audit, coverage analysis, notebook review; documentation and dependency refactor | `model/data_review.md`, `color_cleaning_report.md`, `training_improvement_report.md`, `notebook_review.md`; PR #13 |
| 3 Nov | One self-contained notebook (`mainmodel.ipynb`) replaces the testing notebooks; Hugging Face login guide; ResNet18 baseline recorded (accuracy 0.5041, macro F1 0.4152) | `bed74a3`, `e108dbf`, PR #14, `simple_run_1_baseline.md` |
| 10 Nov | Android app source added (Compose screens, camera, onboarding, settings); Swin-Tiny option and direct Hugging Face download in the notebook | `421eff1` (Ahmed Esmail), `81acad9` |
| 24 Nov | Fix: validation crop made to match training, and correction for class frequency (logit adjustment) | `4d20db2` |
| 28 Nov | ConvNeXt-Base model, inference module and results: macro F1 0.4279 → 0.5671 | `983596b` (Basmala Eslam), PR #15 |
| 3 Dec | Data audit report and updated experiment notes | `e4bcaf7` |
| 4 Dec | Backend server and tests; Android API client and result view model; 5-fold cross-validation in the notebook; disease → medicine tables from repoDB, then merged into the notebook | `93fca93`, `31732ef`, `8d91837`, `d85bc79`, `798a966` |
| 4 Dec | This documentation (`docs/`), plus a fix of the repoDB link in `medicine/README.md` and notebook cell 65 | Not committed yet |

**How the model improved** (internal validation, from `model/convnext_experiments.md`):

| Step | Model | Accuracy | Macro F1 |
|---|---|---:|---:|
| Baseline | ResNet18 (`simple_run_1`) | 0.5041 | 0.4152 |
| Fine-tune layer 4 | ResNet18 (`gpu_run_1`) | 0.5119 | 0.4279 |
| New backbone | ConvNeXt-Tiny | 0.5716 | 0.5106 |
| Bigger pre-training | ConvNeXt-Base, ImageNet-22K | 0.6084 | 0.5568 |
| Ensemble | Base + Base (cap 16 frames/video) | **0.6152** | **0.5671** |

The gains came mainly from better backbones. Stronger augmentation, knowledge distillation, weight soup and
test-time flipping did not help and were not kept.

**Working method:** feature branches merged into `dev`, then pull requests into `main` (#11, #13, #14, #15), as the
README's rules ask. Branches still on the remote: `fix/move-inference-files`, `update-model`,
`feature/backend-api`.

---

## 6. Files and folders

### 6.1 Overview

| Path | Kind | Purpose | V1 |
|---|---|---|---|
| `README.md` | Docs | Project goals, setup, team rules | — |
| `requirements.txt` | Config | Notebook environment (incomplete: no `timm`, `scipy`) | 11 |
| `.gitignore` | Config | Keeps data, weights, CSVs and build outputs out of git | 11 |
| `backend/server.py` | Source | FastAPI app: `/health`, `/predict` | 1 |
| `backend/test_server.py` | Tests | 11 API tests with a fake model | 2 |
| `backend/requirements.txt`, `backend/README.md` | Config, docs | Server dependencies; how to run and connect the app | 11 |
| `model/dermaxrai_predictor.py` | Source | Loads checkpoints, preprocesses, predicts | 3 |
| `model/mainmodel.ipynb` | Source | The whole training pipeline, 67 cells in 4 parts | 4–7 |
| `model/requirements.txt` | Config | Inference dependencies (`timm` pinned) | 11 |
| `model/*.md` | Docs | Reports: data review, colour cleaning, coverage, notebook review, baseline, model explanation, ConvNeXt experiments | — |
| `model/data_audit/` | Generated report | Data audit output (section 10) | 4 |
| `model/*.csv`, `*.npy`, `*.log`, `IIYI/`, `youtube/` … | Generated, git-ignored | Split tables, probabilities, logs, Derm1M images | — |
| `medicine/label_indications.csv`, `excluded_drugs.csv` | Hand-checked data | Label → repoDB indication mapping; excluded drugs | 7 |
| `medicine/disease_medicines.csv`, `disease_medicine_summary.csv` | Generated data | 225 label–medicine rows; 22-label summary | 7 |
| `medicine/README.md` | Docs | Source, method, licence notes | 7 |
| `android/README.md` | Docs | Figma link only | — |
| `android/DermaXRAI/` | Android project | Gradle build and the `app` module | 8–11 |
| `docs/` | Docs | This documentation (Version 1 and Version 2) | — |

### 6.2 Android source (package `com.codenytra.amme.dermaxrai`)

| Folder | Files | Role | V1 |
|---|---|---|---|
| (root) | `DermaApp.kt`, `MainActivity.kt` | Application object (global theme state); main screen with tabs and bottom bar | 8 |
| `core/data/model` | `RoutineStep.kt` | Data class and sealed `StepMeta` for routine steps | 8 |
| `core/data/remote` | `DermaApi.kt` | HTTP client for `/predict` | 9 |
| `core/utils` | `OnboardingUtiles.kt`, `PermissionsUtiles.kt`, `ThemePreferences.kt` | SharedPreferences flags, camera permission check, saved theme | 8 |
| `navigation` | `AppDestinations.kt`, `CradleBottomBar.kt` | Tabs and the floating bottom bar with the scan button | 8 |
| `ui`, `ui/theme` | `DermaComponents.kt`, `Color.kt`, `Type.kt`, `Theme.kt` | Shared components, colour sets, typography, theme | 8 |
| `features/onboarding` | 5 files | Launcher activity and three intro pages | 10 |
| `features/home` | 7 files | Home tab (fixed content) | 10 |
| `features/scan` | 7 files | Camera, face check, overlays, result screen and view model | 9 |
| `features/routine` | 3 files | Skin tab: fixed routine | 10 |
| `features/settings` | 7 files | Settings, theme view model, About | 8, 10 |
| `test`, `androidTest` | 2 template tests | Android Studio examples | 8 |

---

## 7. Features

| Feature | State | What the user sees | What happens underneath |
|---|---|---|---|
| Onboarding | Working | 3 swipeable pages; Start unlocks after ticking the disclaimer | Saves a flag so it shows once. Skip bypasses the tick (bug B19) |
| Bottom navigation | Working | Home, Skin, centre scan button | `MainActivity` switches tabs; scan opens the camera |
| Live camera check | Working (faces) | Green "good" overlay with capture button, or "bad" sheet with tips and flash | ML Kit counts faces; average brightness ≥ 35 % |
| Gallery upload | Working | Pick any photo | Bypasses the face check, useful for body lesions |
| Skin analysis | **Working end to end** | Loading → top 3 conditions with percentages, or a clear error with retry | Raw bytes → FastAPI → two ConvNeXt-Base models → averaged probabilities |
| Error handling | Working | Different messages for no image, network, bad image, server | `ScanException.Reason` mapped from HTTP status |
| Theme | Working | Light, dark, or follow system | Saved in SharedPreferences; whole app recolours |
| Camera permission shortcut | Working | Switch opens system app settings | `ACTION_APPLICATION_DETAILS_SETTINGS` |
| About page | Placeholder content | Logo, disclaimer, 6 "Member N" cards | Team list is a TODO |
| Home dashboard | **Static** | Welcome, scan card, "last scan", routine cards, tip | All fixed strings and sample numbers |
| Skin routine | **Static** | 4 morning steps, ingredients, reminder card | Same for everyone; buttons do nothing |
| Heat map | **Placeholder** | "XRAI neural attribution map" box | No attribution computed |
| Medicine tables | **Data only** | Nothing in the app | 225 rows ready in `medicine/` |
| Server health check | Working | — | `GET /health` lists models, device and classes |

---

## 8. Execution walkthrough

### 8.1 Run the server

```bash
pip install -r backend/requirements.txt
python backend/server.py
```

1. `create_app` builds the FastAPI app. In `lifespan`, it loads the two weight files from `model/` (or the ones given
   with `--weights` or `DERMAXRAI_WEIGHTS`) on the chosen device, and creates a lock.
2. Uvicorn listens on `0.0.0.0:8000`. Interactive API documentation is at `http://localhost:8000/docs`.
3. Without the weight files the server stops with a message saying where to put them. The tests do not need them:

```bash
pytest backend/
```

### 8.2 Run the app

1. Open `android/DermaXRAI` in Android Studio.
2. For a real phone, add `dermaxrai.apiUrl=http://<computer IP>:8000` to `local.properties`. The emulator needs no
   setting (`10.0.2.2`).
3. Run the debug build. The first launch shows onboarding; tick the acknowledgement and press Start.
4. Press the centre scan button and allow the camera.
5. Hold the face in the oval in good light until the overlay turns green, then capture (or choose a gallery photo).
6. The result screen shows "Analyzing your photo…", then the top three conditions.

### 8.3 What happens during one scan

| Step | Where | Detail |
|---|---|---|
| 1 | `CameraActivity` | Saves a JPEG to the cache folder and starts `ScanResultActivity` with its URI |
| 2 | `ScanResultViewModel` | Reads the bytes through `ContentResolver`; state `Loading` |
| 3 | `DermaApi` | `POST {API_BASE_URL}/predict?top_k=3` with the photo's content type (default `image/jpeg`), on the IO thread pool |
| 4 | `server.py` | Refuses multipart (415), reads the body in chunks up to 15 MB (413), refuses empty (400) |
| 5 | `dermaxrai_predictor.py` | Decodes, rotates by EXIF, converts to sRGB, flattens transparency, pads to square, resizes to 224, normalises |
| 6 | Same | Runs both models, applies softmax, averages, takes the top 3 |
| 7 | `server.py` | Adds display names, a random 8-character scan ID, the model names, warnings and the disclaimer |
| 8 | `DermaApi` → view model | Parses JSON → `Success(findings)`; or maps the failure to an error reason |
| 9 | `ScanResultActivity` | Shows the findings as percentages, or the error with "Try again" / "Take another photo" |

**Example response** (from `backend/README.md`):
`basal cell carcinoma 59.67 %, squamous cell carcinoma 37.67 %, melanoma 1.4 %`.

### 8.4 Reproduce the model

Run `model/mainmodel.ipynb` sections 1–11 (data), then Part 3 (sections 20–24) with
`runs_to_train = ["convnext_base_22k_v1", "convnext_base_22k_cap16_v1"]`. This needs:

- a Hugging Face account that accepted Derm1M's terms;
- a CUDA GPU (the team used 6 GB);
- the cache folders in cell 50 changed from `D:\…` to local paths;
- `timm` and `scipy` installed (they are missing from the root `requirements.txt`).

---

## 9. Algorithms

| Algorithm | Purpose | Where |
|---|---|---|
| Pixel-hash deduplication | Remove exact copies, including copies of validation images | Notebook sections 7–8 |
| `StratifiedGroupKFold` split | Keep class balance and keep each video/post/page on one side | Section 9 |
| Data audit with neighbour votes | Flag generic frames, near-duplicates and likely wrong labels | Section 10 |
| Class weighting (`1/√count`), label smoothing 0.1 | Handle imbalance and noisy labels | Section 21 |
| Transfer learning, ConvNeXt-Base 22K | Strong pretrained features for a small, noisy dataset | Sections 20–22 |
| AdamW, warmup + cosine, fp16, gradient accumulation, drop-path | Stable, memory-efficient fine-tuning on a 6 GB GPU | Section 21 |
| Probability-averaging ensemble | +0.010 macro F1 | Sections 23–24, predictor |
| Graph connected components for CV units | Keep near-duplicate clusters inside one fold | Section 27 |
| ICC → sRGB, pad-to-square preprocessing | Same colours and geometry as training | Predictor |
| Face count + mean luma | Simple photo-quality gate | `FaceQualityAnalyzer` |
| Join / anti-join with scope priority | Build medicine tables | Section 28 |

The algorithms are explained in more detail in V1 Part 12, Section 4, and line by line in V1 Parts 3–9.

---

## 10. Testing and debugging

### 10.1 Tests that exist and their results

| Test | What it checks | Result |
|---|---|---|
| `backend/test_server.py` (10 test functions, 11 cases) | Health endpoint; ranked prediction format; default `top_k` = 3; `top_k` limits (422, two cases); not an image (400); truncated image (400); empty body (400); oversize (413); multipart form (415); curl's default content type accepted | **11 passed in 1.59 s**: re-run while writing this document (4 Dec 2026, project `.venv`) |
| Predictor vs training evaluation | Same class on 30 validation images | 30 / 30, probabilities within 0.0016 (recorded in `model/convnext_experiments.md`; not re-run) |
| Corrupt ICC profile | Edge case in the predictor | Fails with HTTP 400 rather than a warning: checked by hand on 4 Dec 2026 (V1 Part 3) |
| Notebook leak checks | No file or group in both training and validation | Assertions in sections 9 and 10 (V1 Part 4) |
| Medicine table checks | Every label mapped; valid scopes; indications exist in repoDB; no stale exclusions | Four assertions in section 28; tables built on 4 Dec 2026 (V1 Part 7) |
| Android `ExampleUnitTest`, `ExampleInstrumentedTest` | Template checks (2 + 2 = 4; package name) | Not run for this document |

**Not tested:** the Android networking, the view model and the camera analyser have no tests. The app was not built
or run for this documentation. No independent test set exists for the model.

### 10.2 Debugging history (from commits and reports)

| Problem found | How it was found | Fix | Source |
|---|---|---|---|
| Early stopping could stop before the reduced learning rate was tried | Notebook review, reproduced with a real scheduler | Scheduler patience 1, and a check that early-stopping patience ≥ LR patience + 2 | `notebook_review.md` §1 |
| Re-running cells mixed old model state with a fresh epoch counter | Notebook review | Model and optimiser created together; a new timestamped output folder per run | §2 |
| Silent validation looked like a stall | Notebook review | Batch progress bars for training and validation | §3 |
| Confusion-matrix plot hid five diagnoses | Notebook review | Plot and report corrected | §5 |
| Validation crop did not match training; no class-frequency correction | Comparing transforms | Commit `4d20db2` | git |
| Missing downloads could silently change the class list | Data review | Require the 20 labels and 95 % coverage | `data_review.md` |
| Label noise in YouTube frames | Error analysis by source | Cap of 16 frames per video in one ensemble member; audit flags | `convnext_experiments.md` |
| Wrong repoDB link (404) | User report this session | `.v1` DOI in `medicine/README.md` and cell 65 | This session |

---

## 11. Challenges and solutions

| Challenge | Solution in the project |
|---|---|
| **Noisy, weakly labelled data.** Derm1M labels come from captions; YouTube frames are often mislabelled | Data audit (generic frames, likely wrong labels, near-duplicates); "clean" scoring view; frame cap per video; honest limitation notes |
| **Class imbalance.** Psoriasis has 1,914 validation images, pityriasis rosea 103 | `1/√count` class weights, balanced sampling and logit adjustment in earlier runs; macro F1 as the main metric |
| **Leakage between training and validation** through frames of the same video | Group-aware split; leak assertions; graph-based CV units |
| **Small GPU (6 GB).** ConvNeXt-Base is 87.6 M parameters | Mixed precision, batch 16 with 2-step accumulation |
| **Slow training input.** CPU JPEG decoding was the bottleneck | One-time uint8 memmap cache of resized images |
| **Training–serving skew.** Colours and geometry must match | The predictor repeats the exact transform, handles EXIF and ICC; the app sends raw bytes |
| **Connecting a phone to a laptop server** | `10.0.2.2` default, `local.properties` override, debug-only cleartext config |
| **Reliable medicine data** | Public repoDB, hand-checked mapping with scopes, exclusion list, assertions |
| **Dataset access** | Gated Hugging Face dataset; optional browser sign-in in notebook section 2a (a link and a short code, no token to paste; cached on the machine, never saved in the notebook or git). It replaced the earlier hidden-token login after `798a966` |

---

## 12. Current status (4 December 2026)

| Component | Status |
|---|---|
| Model | Trained; final two-model ensemble at internal accuracy 0.6152 and macro F1 0.5671. Cross-validation defined but not run; no independent test |
| Inference module | Complete; used by the server |
| Backend | Complete for local or trusted-network use; 11 tests pass; no authentication |
| Android scan flow | Complete end to end against the local server (debug build) |
| Android other screens | Designed and built, mostly with fixed content and inactive buttons |
| Explainability (XRAI) | Not started (named in the UI only) |
| Medicine data | Built and checked; not reviewed by a clinician; not shown in the app |
| Documentation | Reports for each model stage; this documentation added (uncommitted) |
| Main open risks | Unsupported privacy/accuracy text in the app (V1 Part 12, B17–B19); out-of-scope photos always get one of 20 labels (B1) |

The README's status badge says "In Progress", which matches.

---

## 13. Conclusion

DermaXRAI works as a full system: a phone photo travels to a server and comes back as a ranked list of 20 skin
conditions, from a carefully trained ConvNeXt ensemble.

The strongest parts of the project are:

- **Data handling.** Deduplication, a group-aware split, a data audit, and honest reporting of label noise.
- **Engineering of the prediction path.** Identical preprocessing in training and serving, clear HTTP errors,
  tests, and debug/release network rules.
- **Measured progress.** Each model change was compared on the same split, taking macro F1 from 0.42 to 0.57.

The weakest parts are:

- **The app's surrounding screens.** They promise features (history, personalised routines, explanation maps,
  end-to-end encryption) that do not exist yet.
- **No independent evaluation.** The model has not been scored on a separate test set.

**Most valuable next steps (suggestions):**

1. Align the app's text with what it does.
2. Run the cross-validation and report a held-out score.
3. Add a "not sure" answer.
4. Connect the medicine tables after clinical review.

---

## 14. Presentation and viva preparation

### 14.1 One- to two-minute explanation

> DermaXRAI is a skin-condition assistant. You take a photo of a skin problem in our Android app; the app checks
> that the photo is usable, sends it to our server, and in about a second gets back the three most likely of twenty
> conditions, such as eczema, psoriasis, melanoma or acne, with their probabilities and a reminder to see a
> dermatologist.
>
> Behind it is a deep-learning model we trained on Derm1M, a large public dermatology dataset. The data was very
> noisy, so most of our work went into cleaning it: removing duplicates, keeping frames of the same video on the
> same side of the split, and auditing suspicious labels. We compared several models on the same validation set:
> ResNet18 reached a macro F1 of 0.43, and moving to ConvNeXt-Base pre-trained on ImageNet-22K and averaging two
> such models reached 0.57, with 61.5 % accuracy across 20 classes.
>
> The server is a FastAPI service that repeats exactly the same image preprocessing as training. The app is
> written in Kotlin with Jetpack Compose, uses CameraX and ML Kit for the live photo check, and has onboarding,
> a theme switch and a care-routine screen. It is a research project, not a medical device.

### 14.2 Technical explanation (3–5 minutes)

1. **Data.** Derm1M from Hugging Face at a fixed revision. Keep single-label images of 20 diseases, check every file,
   remove pixel-identical copies and copies of official validation images. Split 80/20 with `StratifiedGroupKFold`
   grouped by source (video, post, page): 36,777 training and 9,195 validation images.
2. **Audit.** Flag generic caption frames, near-duplicates, training copies of validation images, conflicting labels
   and likely wrong labels (by neighbour vote). These give a "clean" scoring view.
3. **Models.** Baselines: ResNet18 and Swin-Tiny. Final: two ConvNeXt-Base (ImageNet-22K) models fine-tuned on all
   layers for 6 epochs, using:
   - AdamW with learning rate 1e-4 for the backbone and 1e-3 for the head, weight decay 0.05;
   - 1 warmup epoch, then a cosine schedule;
   - cross-entropy with `1/√count` class weights and label smoothing 0.1;
   - drop-path 0.3;
   - fp16, with an effective batch of 32.

   The second model caps each YouTube video at 16 frames. Their probabilities are averaged.
4. **Results.** Internal validation: accuracy 0.6152, macro F1 0.5671. Without YouTube frames: 0.6743 / 0.6106.
   Best classes are seborrheic keratoses (F1 0.86), molluscum (0.73) and nevus (0.71); weakest are folliculitis
   (0.39), pityriasis rosea (0.42) and scabies (0.42).
5. **Serving.** `DermaXRAIPredictor` loads the checkpoints, which store the class list and architecture. Each image
   goes through EXIF rotation, ICC → sRGB conversion, padding with the ImageNet mean colour, resizing to 224 and
   normalisation, then both models; the softmax outputs are averaged and the top k returned. FastAPI accepts the raw
   bytes and returns 400 / 413 / 415 / 422 for bad input. One prediction runs at a time behind a lock.
6. **App.** MVVM for the scan:
   - `CameraActivity` gates capture on ML Kit (exactly one face) and brightness.
   - `ScanResultViewModel` calls `DermaApi` on the IO dispatcher and exposes Loading / Success / Error.
   - The server address comes from `local.properties` through `BuildConfig`.
   - Release builds refuse HTTP.

### 14.3 Viva questions and answers

**Data and evaluation**

1. **Why macro F1 and not just accuracy?**
   The classes are very imbalanced (1,914 psoriasis vs 103 pityriasis rosea validation images). Accuracy would
   reward predicting common classes. Macro F1 gives every disease equal weight.
2. **How did you prevent data leakage?**
   Images were grouped by their source (video, post, article, page), and `StratifiedGroupKFold` keeps each group on
   one side. Pixel hashes removed exact duplicates and training copies of validation images, and assertions check
   for overlaps.
3. **Are your reported scores reliable?**
   They are internal validation scores. The same set also chose the best epoch and the final ensemble, so they are
   slightly optimistic. We wrote a 5-fold cross-validation (section 27) that does not let held-out images choose
   the model, but it has not been run yet (5–7 GPU hours).
4. **Why is accuracy higher without YouTube frames?**
   YouTube frames are 26.5 % of validation but 38 % of errors. Many are labelled psoriasis, and some show moles or
   melanomas, so part of the "error" is label noise.
5. **What does `cap16` mean?**
   The second ensemble member was trained with at most 16 frames per YouTube video. That way, long videos (often
   mislabelled) do not dominate training.

**Model**

6. **Why ConvNeXt over ResNet18 or Swin-Tiny?**
   Backbone changes were the only large gains: ResNet18 → ConvNeXt-Tiny gave +0.08 macro F1, and Tiny → Base 22K
   gave +0.043 more. ImageNet-22K pre-training gives richer features for a small, noisy dataset.
7. **What is label smoothing and why use it?**
   Instead of a target of 1 for the true class, it uses 0.9 and spreads 0.1 over the others. With noisy labels, it
   stops the model from becoming over-confident on possibly wrong targets.
8. **How did you fit ConvNeXt-Base on a 6 GB GPU?**
   Mixed precision (float16 with a `GradScaler`) and gradient accumulation: two batches of 16 make an effective batch
   of 32.
9. **What did you try that did not work?**
   - Stronger augmentation (lower score).
   - Knowledge distillation (0.5065 F1).
   - Weight soup (0.512).
   - Flip test-time augmentation (+0.001 for double the time).
   - Adding Tiny models to the Base ensemble (no gain).
10. **What happens if someone uploads a photo of a cat?**
    The model still returns one of the 20 conditions, because there is no rejection threshold. This is a known
    limitation; a confidence threshold or an "other/not skin" class is future work.

**System**

11. **Why run the model on a server instead of the phone?**
    Each ConvNeXt-Base checkpoint is about 350 MB and the ensemble uses two, which is too large and slow for
    on-device use without conversion and compression **(inferred reason)**. A server can also be updated without an
    app release. The README originally planned on-device inference; LiteRT is declared but not used.
12. **How do you make sure the server sees the same image as training?**
    `dermaxrai_predictor.py` repeats the validation transform exactly, including the pad colour (124, 116, 104),
    EXIF rotation and ICC-to-sRGB conversion. The app sends the raw file bytes, so nothing is lost on the way.
13. **How does the app reach the server on a laptop?**
    In the emulator, `10.0.2.2` is the host computer. On a phone, the IP goes into `local.properties`. Gradle writes
    it into `BuildConfig.API_BASE_URL`, and the debug network config allows HTTP. Release builds require HTTPS.
14. **Why does the server process one request at a time?**
    PyTorch already uses every CPU core for one image. Parallel requests would only add memory use, so a lock
    serialises predictions.
15. **What does the face/light check do and what is its limitation?**
    Every 300 ms, ML Kit counts faces and the analyser measures average brightness. Capture is enabled only with
    exactly one face and brightness ≥ 35 %. It suits facial conditions, but many classes occur on the body; those
    photos must come from the gallery.
16. **How are errors shown to the user?**
    The server returns 400 / 413 / 415 / 422. `DermaApi` maps these and network failures to four reasons
    (`NO_IMAGE`, `NETWORK`, `BAD_IMAGE`, `SERVER`). Each has its own message, and "Try again" is shown only where
    retrying can help.
17. **How did you test the backend without the 700 MB of weights?**
    `create_app` accepts a fake predictor, so `test_server.py` runs 11 cases (response format, limits, error codes, content types) in
    under two seconds.

**Ethics, privacy and scope**

18. **Is the app a medical device?**
    No. It is a research and educational project. The onboarding requires acknowledging that, and every screen and
    the API carry a disclaimer. Derm1M's licence is also non-commercial.
19. **Does the app store photos?**
    The server never writes them to disk. The phone does keep captured photos in its cache folder; the app's
    privacy text currently overstates this, and fixing it is a listed improvement.
20. **What are the medicine tables and why are they not in the app?**
    For each label, they list approved generic medicines from repoDB, using a hand-checked mapping and exclusions.
    They are general reference information, not prescriptions, and need review by a dermatologist or pharmacist
    before being shown.
21. **What would you do next?**
    - Run cross-validation and add a held-out test.
    - Add a confidence threshold.
    - Implement a real explanation map (Grad-CAM/XRAI).
    - Make the app's text match its features, and add scan history.
    - Translate the app to Arabic.
    - Deploy the server behind HTTPS with authentication.
