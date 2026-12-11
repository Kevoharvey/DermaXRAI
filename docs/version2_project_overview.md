# DermaXRAI, Version 2: Project overview and development journey

- **Covers:** what DermaXRAI is for, how it is built, how it grew, where it stands and how to present it.
- **Describes:** branch `feature/disease-medicine-dataset` at commit `798a966` (4 December 2026).
- **Model results updated:** 11 December 2026, when the backend switched to the two cleaned-data v2 models.
- **Line-by-line companion:** **Version 1**
  ([`version1_code_walkthrough/`](version1_code_walkthrough/00_scope_and_reading_guide.md)), cited here as
  "V1 Part N".

- **Behaviour:** from reading the code.
- **Numbers:** from the repository's reports (`model/*.md`, logs) or from named checks run while writing.
- **(inferred):** not recorded anywhere, concluded by the writer.
- **planned / suggestion:** work that is not done.

---

## 1. Introduction

**DermaXRAI** (*Derma-X-R{AI}* in the README) is a skin-disease image classifier with an Android app.

- **How it works:** the user photographs a skin problem → the app sends it to a Python server → the server returns
  the **3 most likely of 20 conditions** with probabilities.
- **The name:** *derma* (skin) + *X-ray* + *XAI* (explainable AI).
- **What it is:** an educational/research project. A ConvNeXt model trained on Derm1M (public, non-commercial
  licence). Every part of the app and server says the result is **not a medical diagnosis**.
- **The problem:** people often cannot tell whether a skin change needs attention.
  - A quick, private first look that ranks likely conditions can help them decide to seek care.
  - It always recommends a dermatologist; it does not replace that care.

**The 20 conditions:** acne, basal cell carcinoma, bullous pemphigoid, cellulitis, eczema, folliculitis, herpes
zoster, impetigo, lichen planus, melanoma, molluscum contagiosum, nevus, pityriasis rosea, psoriasis, rosacea,
scabies, seborrheic keratoses, squamous cell carcinoma, urticaria, vitiligo.

| Part | Folder | In one sentence |
|---|---|---|
| Model training | `model/` | One Jupyter notebook downloads and cleans Derm1M, trains and compares models, and builds the final ensemble |
| Inference and API | `model/dermaxrai_predictor.py`, `backend/` | A FastAPI server loads the two trained models and answers `POST /predict` |
| Android app | `android/DermaXRAI/` | Kotlin/Jetpack Compose app: onboarding, a camera with a face-and-light check, a result screen, care screens |
| Medicine data | `medicine/` | Tables linking each label to approved generic medicines from repoDB (not yet used by the app) |

---

## 2. Requirements

The README's "Project goals" and the app's screens, compared with the code.

### 2.1 Functional requirements

| # | Requirement | Source | Status | Evidence |
|---|---|---|---|---|
| F1 | Classify selected skin conditions from a photo | README goal | **Implemented** | 20-class ConvNeXt ensemble (V1 Parts 3, 6) |
| F2 | Let users give a photo (camera or gallery) | README goal | **Implemented** | `CameraActivity` with capture and gallery (V1 Part 9) |
| F3 | Check photo quality before capture | App design | **Implemented (faces only)** | ML Kit face count + brightness (V1 Part 9) |
| F4 | Show the prediction with probabilities | README goal | **Implemented** | Result screen lists the top 3 (V1 Part 9) |
| F5 | Evaluate the model with suitable metrics | README goal | **Implemented, internal only** | Accuracy, macro F1, per-class report on internal validation; no independent test (V1 Part 6) |
| F6 | Connect the model to the app | README goal | **Implemented differently** | Through a server, not on the phone |
| F7 | On-device inference and mobile model conversion | README | **Planned, not done** | LiteRT declared but unused (V1 Part 11) |
| F8 | Analysis history | README | **Planned, not done** | Home shows a fixed sample (V1 Part 10) |
| F9 | Explanation (heat) maps | App text ("XRAI") | **Not implemented** | Placeholder on the result screen (V1 Part 9) |
| F10 | Personal care routine and reminders | App screens | **UI only** | Fixed routine; the reminder switch schedules nothing (V1 Part 10) |
| F11 | Light/dark/system theme | App screens | **Implemented** | `ThemeViewModel` + `ThemePreferences` (V1 Parts 8, 10) |
| F12 | Arabic interface | Arabic comments and previews | **Not implemented** | No `values-ar`; switch commented out (V1 Part 11) |
| F13 | Medicine information per condition | Branch `feature/disease-medicine-dataset` | **Data built, not connected** | `medicine/*.csv` (V1 Part 7) |
| F14 | Medical disclaimer and guidance | README, app | **Implemented** | Onboarding page 3, home pill, result screen, About; the server sends one too (not shown) |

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

1. **Thin client:** the app captures and checks the photo and shows results; it holds no model.
2. **Stateless server:** each request stands alone; photos are never written to disk.
3. **Same preprocessing:** the predictor repeats the notebook's validation transform exactly (pad with the ImageNet
   mean colour, resize to 224, normalise).
4. **Configuration links the two:** the server address goes from `local.properties` into
   `BuildConfig.API_BASE_URL`. Debug builds may use `http://`; release builds must use `https://`.

V1 Part 12 has the sequence diagram, the dependency map and the error translation at each boundary.

---

## 5. Development journey

From the 67 commits in `git log` and the dated reports in `model/`.

- **Contributors:**
  - "Kevin Harvey" (GitHub commits) and "Kevoharvey" (local commits), probably the same person **(inferred)**;
  - Basmala Eslam (also "BasmalaEslam");
  - Ahmed Esmail.
  - `model/convnext_experiments.md` names Ismaiel as the holder of the weight files.

| Date | Milestone | Commits / evidence |
|---|---|---|
| 20 Sep 2026 | Repository created | `1b457bd` Initial commit (BasmalaEslam) |
| 21–22 Sep | README; project renamed SkinAI → DermaXAI → DermaXRAI → DermaXR{AI} → Derma-X-R{AI}; team rules (branch per task, PRs into `dev`); badges | About 40 README commits |
| 22 Sep | First code: docs, a model file, dataset loading with pandas, `requirements.txt`, an `android/` placeholder | `990171c`, `26964ad`, `58f1c3d`, `5380c1b` |
| 9 Oct | UI design linked (Figma) | `7eabd96` (Ahmed Esmail) |
| 14–19 Oct | Derm1M split and class balancing; then cleaning and a first small model | `ef547fd` (Basmala Eslam), PR #11, `25f541c` |
| 25–27 Oct | Data and training review: colour audit, coverage, notebook review; docs and dependency refactor | `model/data_review.md`, `color_cleaning_report.md`, `training_improvement_report.md`, `notebook_review.md`; PR #13 |
| 3 Nov | One notebook (`mainmodel.ipynb`) replaces the test notebooks; Hugging Face login guide; ResNet18 baseline (accuracy 0.5041, macro F1 0.4152) | `bed74a3`, `e108dbf`, PR #14, `simple_run_1_baseline.md` |
| 10 Nov | Android app source (Compose screens, camera, onboarding, settings); Swin-Tiny option; direct Hugging Face download | `421eff1` (Ahmed Esmail), `81acad9` |
| 24 Nov | Fix: validation crop matches training; class-frequency correction (logit adjustment) | `4d20db2` |
| 28 Nov | ConvNeXt-Base model, inference module and results: macro F1 0.4279 → 0.5671 | `983596b` (Basmala Eslam), PR #15 |
| 3 Dec | Data audit report and updated experiment notes | `e4bcaf7` |
| 4 Dec | Backend server and tests; Android API client and result view model; 5-fold cross-validation; disease → medicine tables, then merged into the notebook | `93fca93`, `31732ef`, `8d91837`, `d85bc79`, `798a966` |
| 4 Dec | This documentation (`docs/`), plus a fix of the repoDB link in `medicine/README.md` and notebook cell 65 | Not committed yet |

### How the model improved

Internal validation, from `model/convnext_experiments.md`. The first five rows use the older split (9,169
validation images, all of them scored):

| Step | Model | Accuracy | Macro F1 |
|---|---|---:|---:|
| Baseline | ResNet18 (`simple_run_1`) | 0.5041 | 0.4152 |
| Fine-tune layer 4 | ResNet18 (`gpu_run_1`) | 0.5119 | 0.4279 |
| New backbone | ConvNeXt-Tiny | 0.5716 | 0.5106 |
| Bigger pre-training | ConvNeXt-Base, ImageNet-22K | 0.6084 | 0.5568 |
| Ensemble | Base + Base (cap 16 frames/video) | 0.6152 | 0.5671 |

From 10 December 2026 the scores use the current split and the "clean, max 5 per group" view (6,351 validation images:
no copies or unhelpful frames, at most 5 per video, post, article or page):

| Step | Model | Accuracy | Macro F1 |
|---|---|---:|---:|
| Same ensemble, new view | Base + Base (cap 16 frames/video) | 0.627 | 0.563 |
| Cleaned data + extra images | Base (`cleandata_v2`) + Base without YouTube (`cleandata_noyt_v2`) | **0.640** | **0.572** |

- **Gains came from:** better backbones, then cleaner training data.
- **Did not help (not kept):** stronger augmentation, knowledge distillation, weight soup, test-time flipping.
- **Working method:** feature branches → `dev` → pull requests into `main` (#11, #13, #14, #15), as the README asks.
  Branches still on the remote: `fix/move-inference-files`, `update-model`, `feature/backend-api`.

---

## 6. Files and folders

### 6.1 Overview

| Path | Kind | Purpose | V1 |
|---|---|---|---|
| `README.md` | Docs | Goals, setup, team rules | — |
| `requirements.txt` | Config | Notebook environment (incomplete: no `timm`, `scipy`) | 11 |
| `.gitignore` | Config | Keeps data, weights, CSVs and build outputs out of git | 11 |
| `backend/server.py` | Source | FastAPI app: `/health`, `/predict` | 1 |
| `backend/test_server.py` | Tests | 11 API tests with a fake model | 2 |
| `backend/requirements.txt`, `backend/README.md` | Config, docs | Server dependencies; how to run and connect the app | 11 |
| `model/dermaxrai_predictor.py` | Source | Loads checkpoints, preprocesses, predicts | 3 |
| `model/mainmodel.ipynb` | Source | The whole training pipeline, 67 cells in 4 parts | 4–7 |
| `model/requirements.txt` | Config | Inference dependencies (`timm` pinned) | 11 |
| `model/*.md` | Docs | Reports: data review, colour cleaning, coverage, notebook review, baseline, model, ConvNeXt experiments | — |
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
| Gallery upload | Working | Pick any photo | Skips the face check; useful for body lesions |
| Skin analysis | **Working end to end** | Loading → top 3 conditions with percentages, or a clear error with retry | Raw bytes → FastAPI → two ConvNeXt-Base models → averaged probabilities |
| Error handling | Working | Different messages for no image, network, bad image, server | `ScanException.Reason` mapped from the HTTP status |
| Theme | Working | Light, dark, or follow system | Saved in SharedPreferences; the whole app recolours |
| Camera permission shortcut | Working | Switch opens system app settings | `ACTION_APPLICATION_DETAILS_SETTINGS` |
| About page | Placeholder content | Logo, disclaimer, 6 "Member N" cards | Team list is a TODO |
| Home dashboard | **Static** | Welcome, scan card, "last scan", routine cards, tip | All fixed strings and sample numbers |
| Skin routine | **Static** | 4 morning steps, ingredients, reminder card | Same for everyone; buttons do nothing |
| Heat map | **Placeholder** | "XRAI neural attribution map" box | No attribution computed |
| Medicine tables | **Data only** | Nothing in the app | 225 rows ready in `medicine/` |
| Server health check | Working | — | `GET /health` lists models, device and classes |

---

## 8. Running it

### 8.1 Run the server

```bash
pip install -r backend/requirements.txt
python backend/server.py
```

1. **Start-up:** `create_app` builds the FastAPI app. In `lifespan` it loads the two weight files from `model/` (or
   from `--weights` / `DERMAXRAI_WEIGHTS`) on the chosen device, and creates a lock.
2. **Listening:** Uvicorn on `0.0.0.0:8000`; API docs at `http://localhost:8000/docs`.
3. **No weights:** the server stops with a message saying where to put them. The tests need no weights:

```bash
pytest backend/
```

### 8.2 Run the app

1. Open `android/DermaXRAI` in Android Studio.
2. **Real phone:** add `dermaxrai.apiUrl=http://<computer IP>:8000` to `local.properties`. The emulator needs nothing
   (`10.0.2.2`).
3. Run the debug build. The first launch shows onboarding: tick the acknowledgement and press Start.
4. Press the centre scan button and allow the camera.
5. Hold the face in the oval in good light until the overlay turns green, then capture (or choose a gallery photo).
6. The result screen shows "Analyzing your photo…", then the top three conditions.

### 8.3 One scan, step by step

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

- **Example response** (from `backend/README.md`): basal cell carcinoma 59.67 %, squamous cell carcinoma 37.67 %,
  melanoma 1.4 %.

### 8.4 Reproduce the model

1. Run `model/mainmodel.ipynb` sections 1–11 (data).
2. Then the ConvNeXt cells of Part 2 with `runsToTrain = ["convnext_base_22k_cleandata_v2", "convnext_base_22k_cleandata_noyt_v2"]`
   (`modelName = "convnext"`, `useExternalImages = True`; see `model/convnext_experiments.md`, section 6).

It needs:

- a Hugging Face account that accepted Derm1M's terms;
- a CUDA GPU (the team used 6 GB);
- the cache folders in cell 50 changed from `D:\…` to local paths;
- `timm` and `scipy` installed (missing from the root `requirements.txt`).

---

## 9. Algorithms

| Algorithm | Purpose | Where |
|---|---|---|
| Pixel-hash deduplication | Remove exact copies, including copies of validation images | Notebook sections 7–8 |
| `StratifiedGroupKFold` split | Keep class balance; keep each video/post/page on one side | Section 9 |
| Data audit with neighbour votes | Flag generic frames, near-duplicates and likely wrong labels | Section 10 |
| Class weighting (`1/√count`), label smoothing 0.1 | Handle imbalance and noisy labels | Section 21 |
| Transfer learning, ConvNeXt-Base 22K | Strong pretrained features for a small, noisy dataset | Sections 20–22 |
| AdamW, warmup + cosine, fp16, gradient accumulation, drop-path | Stable, memory-efficient fine-tuning on a 6 GB GPU | Section 21 |
| Probability-averaging ensemble | +0.009 to +0.010 macro F1 over one model | Sections 23–24, predictor |
| Graph connected components for CV units | Keep near-duplicate clusters inside one fold | Section 27 |
| ICC → sRGB, pad-to-square preprocessing | Same colours and geometry as training | Predictor |
| Face count + mean luma | Simple photo-quality gate | `FaceQualityAnalyzer` |
| Join / anti-join with scope priority | Build medicine tables | Section 28 |

More detail: V1 Part 12, section 4; line by line: V1 Parts 3–9.

---

## 10. Testing and debugging

### 10.1 Tests and their results

| Test | What it checks | Result |
|---|---|---|
| `backend/test_server.py` (10 test functions, 11 cases) | Health endpoint; ranked prediction format; default `top_k` = 3; `top_k` limits (422, two cases); not an image (400); truncated image (400); empty body (400); oversize (413); multipart form (415); curl's default content type accepted | **11 passed in 1.59 s**: re-run while writing (4 Dec 2026, project `.venv`) |
| Predictor vs training evaluation | Same class on 30 validation images | Earlier pair: 30 / 30, within 0.0016. Current pair: 30 / 30, within 0.0019 (re-run 11 Dec 2026) |
| Corrupt ICC profile | Edge case in the predictor | Fails with HTTP 400 rather than a warning: checked by hand on 4 Dec 2026 (V1 Part 3) |
| Notebook leak checks | No file or group in both training and validation | Assertions in sections 9 and 10 (V1 Part 4) |
| Medicine table checks | Every label mapped; valid scopes; indications exist in repoDB; no stale exclusions | Four assertions in section 28; tables built on 4 Dec 2026 (V1 Part 7) |
| Android `ExampleUnitTest`, `ExampleInstrumentedTest` | Template checks (2 + 2 = 4; package name) | Not run for this document |

**Note:** not tested: the Android networking, the view model and the camera analyser. The app was not built or run
for this documentation. The model has no independent test set.

### 10.2 Debugging history

| Problem found | How it was found | Fix | Source |
|---|---|---|---|
| Early stopping could stop before the lower learning rate was tried | Notebook review, reproduced with a real scheduler | Scheduler patience 1; check that early-stopping patience ≥ LR patience + 2 | `notebook_review.md` §1 |
| Re-running cells mixed old model state with a fresh epoch counter | Notebook review | Model and optimiser created together; a new timestamped output folder per run | §2 |
| Silent validation looked like a stall | Notebook review | Batch progress bars for training and validation | §3 |
| Confusion-matrix plot hid five diagnoses | Notebook review | Plot and report corrected | §5 |
| Validation crop did not match training; no class-frequency correction | Comparing transforms | Commit `4d20db2` | git |
| Missing downloads could silently change the class list | Data review | Require the 20 labels and 95 % coverage | `data_review.md` |
| Label noise in YouTube frames | Error analysis by source | Cap of 16 frames per video (earlier pair); audit flags; the current pair trains on cleaned data, one model without YouTube | `convnext_experiments.md` |
| Wrong repoDB link (404) | User report | `.v1` DOI in `medicine/README.md` and cell 65 | This session |

---

## 11. Challenges and solutions

| Challenge | Solution |
|---|---|
| **Noisy labels.** Derm1M labels come from captions; YouTube frames are often mislabelled | Data audit (generic frames, likely wrong labels, near-duplicates); "clean" scoring view; frame cap per video; honest limitation notes |
| **Class imbalance.** 1,914 psoriasis vs 103 pityriasis rosea validation images | `1/√count` class weights; balanced sampling and logit adjustment in earlier runs; macro F1 as the main metric |
| **Leakage** through frames of the same video | Group-aware split; leak assertions; graph-based CV units |
| **Small GPU (6 GB).** ConvNeXt-Base has 87.6 M parameters | Mixed precision; batch 16 with 2-step accumulation |
| **Slow training input.** CPU JPEG decoding was the bottleneck | One-time uint8 memmap cache of resized images |
| **Training–serving skew.** Colours and geometry must match | The predictor repeats the exact transform and handles EXIF and ICC; the app sends raw bytes |
| **Phone-to-laptop connection** | `10.0.2.2` default, `local.properties` override, debug-only cleartext config |
| **Reliable medicine data** | Public repoDB, hand-checked mapping with scopes, exclusion list, assertions |
| **Dataset access** | Gated Hugging Face dataset; optional browser sign-in in notebook section 2a (a link and a short code, no token to paste; cached on the machine, never saved in the notebook or git). It replaced the earlier hidden-token login after `798a966` |

---

## 12. Current status (4 December 2026)

| Component | Status |
|---|---|
| Model | Trained; two-model ensemble at accuracy 0.640, macro F1 0.572 on "clean, max 5 per group" (updated 11 Dec 2026). Cross-validation 3 of 5 folds done; no independent test |
| Inference module | Complete; used by the server |
| Backend | Complete for local or trusted-network use; 11 tests pass; no authentication |
| Android scan flow | Complete end to end against the local server (debug build) |
| Other Android screens | Designed and built, mostly fixed content and inactive buttons |
| Explainability (XRAI) | Not started (named in the UI only) |
| Medicine data | Built and checked; not reviewed by a clinician; not shown in the app |
| Documentation | Reports for each model stage; this documentation added (uncommitted) |
| Main open risks | Unsupported privacy/accuracy text in the app (V1 Part 12, B17–B19); out-of-scope photos always get one of 20 labels (B1) |

The README's "In Progress" badge matches.

---

## 13. Conclusion

DermaXRAI works as a full system: a phone photo goes to a server and comes back as a ranked list of 20 skin
conditions from a ConvNeXt ensemble.

**Strongest parts:**

- **Data handling:** deduplication, a group-aware split, a data audit, honest reporting of label noise.
- **Prediction path:** identical preprocessing in training and serving, clear HTTP errors, tests, debug/release
  network rules.
- **Measured progress:** every model change compared on the same split; macro F1 0.42 → 0.57.
- **Cleaner data paid off:** the cleaned-data pair beats the earlier pair (0.640 against 0.627 accuracy on the clean view).

**Weakest parts:**

- **App's other screens:** promise features that do not exist yet (history, personal routines, explanation maps,
  end-to-end encryption).
- **No independent evaluation:** no separate test set.

**Next steps (suggestions):**

1. Make the app's text match what it does.
2. Finish the cross-validation (3 of 5 folds done) and report a held-out score.
3. Add a "not sure" answer.
4. Connect the medicine tables after a clinical review.

---

## 14. Presentation and viva

### 14.1 One- to two-minute explanation

DermaXRAI is a skin-condition assistant. You take a photo of a skin problem in our Android app; the app checks that the
photo is usable, sends it to our server, and in about a second gets back the three most likely of twenty conditions,
such as eczema, psoriasis, melanoma or acne, with their probabilities and a reminder to see a dermatologist.

Behind it is a deep-learning model we trained on Derm1M, a large public dermatology dataset. The data was very noisy,
so most of our work went into cleaning it: removing duplicates, keeping frames of the same video on the same side of
the split, and auditing suspicious labels. We compared several models on the same validation set: ResNet18 reached a
macro F1 of 0.43, and moving to ConvNeXt-Base pre-trained on ImageNet-22K and averaging two such models reached 0.57.
Training those two models on the cleaned data brought the accuracy to 64 % across 20 classes, on validation images
without copies and with at most five per source.

The server is a FastAPI service that repeats exactly the same image preprocessing as training. The app is written in
Kotlin with Jetpack Compose, uses CameraX and ML Kit for the live photo check, and has onboarding, a theme switch and a
care-routine screen. It is a research project, not a medical device.

### 14.2 Technical explanation (3–5 minutes)

1. **Data:** Derm1M from Hugging Face at a fixed revision.
   - Keep single-label images of 20 diseases; check every file.
   - Remove pixel-identical copies and copies of official validation images.
   - Split 80/20 with `StratifiedGroupKFold`, grouped by source (video, post, page): 36,777 training, 9,195
     validation images.
2. **Audit:** flag generic caption frames, near-duplicates, training copies of validation images, conflicting labels
   and likely wrong labels (by neighbour vote). These give the "clean" scoring view.
3. **Models:** baselines ResNet18 and Swin-Tiny. Final: two ConvNeXt-Base (ImageNet-22K) models, all layers
   fine-tuned for 6 epochs on the cleaned data plus checked extra images from outside Derm1M:
   - AdamW: learning rate 1e-4 backbone, 1e-3 head, weight decay 0.05;
   - 1 warmup epoch, then cosine;
   - cross-entropy with `1/√count` class weights and label smoothing 0.1;
   - drop-path 0.3;
   - fp16, effective batch 32.

   The second model leaves out every YouTube frame. Their probabilities are averaged.
4. **Results:** on "clean, max 5 per group" (6,351 images) accuracy 0.640, macro F1 0.572; without YouTube frames
   0.669 / 0.592. The earlier pair (full data, and at most 16 frames per video): 0.627 / 0.563.
   - Best classes: seborrheic keratoses (F1 0.85), molluscum (0.74), nevus (0.74).
   - Weakest: bullous pemphigoid (0.32), rosacea (0.36), scabies (0.36).
   - Weak on YouTube frames (0.358 accuracy), which are often mislabelled.
5. **Serving:** `DermaXRAIPredictor` loads the checkpoints (they store the class list and architecture).
   - Each image: EXIF rotation → ICC to sRGB → pad with the ImageNet mean colour → resize to 224 → normalise → both
     models → average the softmax → top k.
   - FastAPI takes the raw bytes; bad input gets 400 / 413 / 415 / 422.
   - One prediction at a time, behind a lock.
6. **App:** MVVM for the scan.
   - `CameraActivity` allows capture only with ML Kit's exactly-one-face and enough brightness.
   - `ScanResultViewModel` calls `DermaApi` on the IO dispatcher and exposes Loading / Success / Error.
   - The server address comes from `local.properties` through `BuildConfig`.
   - Release builds refuse HTTP.

### 14.3 Viva questions and answers

#### Data and evaluation

1. **Why macro F1 and not just accuracy?**
   - The classes are very imbalanced (1,914 psoriasis vs 103 pityriasis rosea validation images).
   - Accuracy rewards predicting common classes; macro F1 gives every disease equal weight.
2. **How did you prevent data leakage?**
   - Images are grouped by source (video, post, article, page); `StratifiedGroupKFold` keeps each group on one side.
   - Pixel hashes removed exact duplicates and training copies of validation images; assertions check for overlaps.
3. **Are your scores reliable?**
   - They are internal validation scores; the same set chose the best epoch and the ensemble, so they are slightly
     optimistic.
   - The 5-fold cross-validation (section 21) never lets held-out images choose the model. 3 of 5 folds are done:
     0.589 accuracy, 0.542 macro F1 on all their held-out images.
   - We quote the "clean, max 5 per group" view: no copies of training images or unhelpful frames, and at most 5
     images per source, so one long video cannot dominate the score.
4. **Why is accuracy higher without YouTube frames?**
   - YouTube frames are 28.7 % of validation but 43.8 % of the current pair's errors.
   - Many are labelled psoriasis but show moles or melanomas, so part of the "error" is label noise.
5. **Why does one model leave out YouTube, and what was `cap16`?**
   - `cleandata_noyt_v2` trains without any YouTube frames; it scores the same as the model with them on the clean
     view (0.630), and averaging the two helps.
   - `cap16` was the earlier pair's second model: at most 16 frames per YouTube video, so long (often mislabelled)
     videos did not dominate training.

#### Model

6. **Why ConvNeXt over ResNet18 or Swin-Tiny?**
   - Backbone changes were the only large gains: ResNet18 → ConvNeXt-Tiny +0.08 macro F1; Tiny → Base 22K +0.043.
   - ImageNet-22K pre-training gives richer features for a small, noisy dataset.
7. **What is label smoothing and why use it?**
   - The target is 0.9 for the true class, with 0.1 spread over the others, instead of 1.
   - With noisy labels, it stops the model from becoming over-confident on possibly wrong targets.
8. **How did ConvNeXt-Base fit on a 6 GB GPU?**
   - Mixed precision (float16 with a `GradScaler`).
   - Gradient accumulation: two batches of 16 = an effective batch of 32.
9. **What did not work?**
   - Stronger augmentation (lower score).
   - Knowledge distillation (0.5065 F1).
   - Weight soup (0.512).
   - Flip test-time augmentation (+0.001 for double the time).
   - Adding Tiny models to the Base ensemble (no gain).
10. **What if someone uploads a photo of a cat?**
    - The model still returns one of the 20 conditions: there is no rejection threshold.
    - A known limit; a confidence threshold or an "other / not skin" class is future work.

#### System

11. **Why run the model on a server, not the phone?**
    - Each ConvNeXt-Base checkpoint is about 350 MB and the ensemble uses two: too large and slow for the phone
      without conversion and compression **(inferred reason)**.
    - A server can be updated without an app release.
    - The README first planned on-device inference; LiteRT is declared but unused.
12. **How does the server see the same image as training?**
    - `dermaxrai_predictor.py` repeats the validation transform exactly: pad colour (124, 116, 104), EXIF rotation,
      ICC to sRGB.
    - The app sends the raw file bytes, so nothing is lost on the way.
13. **How does the app reach a server on a laptop?**
    - Emulator: `10.0.2.2` is the host computer. Phone: the IP goes in `local.properties`.
    - Gradle writes it into `BuildConfig.API_BASE_URL`; the debug network config allows HTTP; release requires HTTPS.
14. **Why one request at a time?**
    - PyTorch already uses every CPU core for one image; parallel requests only add memory, so a lock serialises
      predictions.
15. **What does the face/light check do, and its limit?**
    - Every 300 ms ML Kit counts faces and the analyser measures average brightness; capture needs exactly one face
      and brightness ≥ 35 %.
    - It suits facial conditions, but many classes appear on the body; those photos must come from the gallery.
16. **How are errors shown?**
    - The server returns 400 / 413 / 415 / 422; `DermaApi` maps these and network failures to four reasons
      (`NO_IMAGE`, `NETWORK`, `BAD_IMAGE`, `SERVER`).
    - Each has its own message; "Try again" appears only where retrying can help.
17. **How was the backend tested without 700 MB of weights?**
    - `create_app` accepts a fake predictor, so `test_server.py` runs 11 cases (format, limits, error codes, content
      types) in under two seconds.

#### Ethics, privacy and scope

18. **Is the app a medical device?**
    - No: a research and educational project. Onboarding requires acknowledging this; every screen and the API carry
      a disclaimer. Derm1M's licence is also non-commercial.
19. **Does the app store photos?**
    - The server never writes them to disk. The phone keeps captures in its cache folder; the app's privacy text
      overstates this, and fixing it is a listed improvement.
20. **What are the medicine tables, and why are they not in the app?**
    - For each label: approved generic medicines from repoDB, using a hand-checked mapping and exclusions.
    - General reference information, not prescriptions; a dermatologist or pharmacist must review them first.
21. **What next?**
    - Finish the cross-validation and add a held-out test.
    - Add a confidence threshold.
    - Build a real explanation map (Grad-CAM/XRAI).
    - Make the app's text match its features; add scan history.
    - Translate the app to Arabic.
    - Deploy the server behind HTTPS with authentication.
