# Part 12. Architecture, execution flow, algorithms and review

Parts 1–11 explain the code line by line; this part puts the pieces together.

- **Sections 1–6:** what the code **does**.
- **Sections 7–8:** problems **found in the code and the documentation**, each with its evidence.
- **Section 9:** **suggestions only**; none of it is implemented.
- **Section 10:** glossary.
- **Section 11:** the coverage audit of this walkthrough.

References such as "Part 9, item 21" point to the numbered items in the earlier parts.

---

## 1. Execution flow

The project has two separate timelines:

- **Offline:** the model is trained once in the notebook.
- **Online:** every scan travels from the phone to the server and back.

### 1.1 Offline: from Derm1M to two weight files (`model/mainmodel.ipynb`)

| Step | Notebook section | Part | What happens |
|---|---|---|---|
| 1 | 1 | 4 | Libraries, paths, Hugging Face login (browser sign-in, cached on this machine, nothing saved in the notebook or git; updated after `798a966`) |
| 2 | 2 | 4 | Experiment settings: `seed = 42`, `fast_mode`, images per class, hyperparameters |
| 3 | 3–5 | 4 | Download the gated Derm1M CSVs and images from Hugging Face at a fixed revision; check every image path |
| 4 | 6–8 | 4 | Keep single-label images of the 20 chosen diseases; check that each file opens, measure it and fingerprint its pixels; drop exact duplicates and copies of the official validation images |
| 5 | 9 | 4 | Split into 36,777 training and 9,195 validation images with `StratifiedGroupKFold` (5 folds, one used), grouped by video, post, article or page so related images never sit on both sides |
| 6 | 10 | 4 | Data audit: flags generic caption frames, near-duplicates, training copies of validation images, label conflicts and likely wrong labels; builds a "clean" view |
| 7 | 11 | 4 | Per-epoch sampling and the scoring views (full, clean, max 5 per group) |
| 8 | 12–19 | 5 | Earlier models: Swin-Tiny or ResNet18 with frequency-adjusted logits, ReduceLROnPlateau, early stopping, resumable checkpoints |
| 9 | 20–22 | 6 | ConvNeXt: images pre-resized once into a uint8 memmap cache; `fit_convnext` trains each run listed in `convnext_runs` |
| 10 | 23–24 | 6 | Evaluation of single runs and ensembles (average of probabilities), optional horizontal-flip test-time augmentation |
| 11 | 25–26 | 6 | Experiments not kept: knowledge distillation, weight soup |
| 12 | 27 | 6 | 5-fold cross-validation of one recipe (defined, not run) |
| 13 | 28 | 7 | Medicine tables from repoDB (independent of steps 1–12) |

**Result:**

- **Files:** `convnext_base_22k_v1_model.pth` and `convnext_base_22k_cap16_v1_model.pth` (about 350 MB each, not in
  git).
- **Score:** their ensemble reaches accuracy 0.6152 and macro F1 0.5671 on the internal validation set
  (`model/convnext_experiments.md`; slightly optimistic, see B7).

### 1.2 Online: one scan

```mermaid
sequenceDiagram
    actor U as User
    participant OB as OnboardingActivity
    participant MA as MainActivity
    participant CA as CameraActivity + FaceQualityAnalyzer
    participant SR as ScanResultActivity + ScanResultViewModel
    participant API as DermaApi (HttpURLConnection)
    participant BE as backend/server.py (FastAPI)
    participant P as DermaXRAIPredictor (2 × ConvNeXt-Base)

    U->>OB: open app
    OB->>MA: onboarding already done (or finished)
    U->>MA: centre scan button
    MA->>CA: startActivity
    CA->>CA: ML Kit every 300 ms → GOOD (1 face, light ≥ 35 %) or BAD
    U->>CA: capture (or pick from gallery)
    CA->>SR: EXTRA_IMAGE_URI (JPEG in cache folder, or gallery URI)
    SR->>API: analyze(bytes) on Dispatchers.IO
    API->>BE: POST /predict?top_k=3, raw image bytes
    BE->>BE: multipart check (415), streamed size check (413), empty body (400)
    BE->>P: predict under a lock, in a worker thread (Pillow errors → 400)
    P->>P: EXIF rotate → sRGB → pad (124,116,104) → 224² → normalise → softmax × 2 → average
    P-->>BE: top-3 labels + probabilities + warnings
    BE-->>API: JSON {scan_id, predictions, models, warnings, disclaimer}
    API-->>SR: ScanResult or ScanException(reason)
    SR-->>U: Success list, or Error with message and retry
```

**Step by step:**

1. **App start (Part 10).**
   - `OnboardingActivity` is the launcher.
   - When the SharedPreferences flag is set, it opens `MainActivity` at once.
2. **Navigation (Part 8).**
   - `MainActivity` shows the Home or Skin tab and a floating bottom bar.
   - Only the bar's centre button starts a scan.
3. **Camera (Part 9).**
   - `CameraActivity` asks for the camera permission, shows a CameraX preview and runs `FaceQualityAnalyzer` on frames
     every 300 ms.
   - The capture button appears only in the GOOD state; the gallery button is always available.
   - A photo is saved as a JPEG in the app's cache folder.
4. **Request (Part 9).**
   - `ScanResultActivity` creates `ScanResultViewModel`, which reads the photo's bytes.
   - It calls `DermaApi.analyze`, which POSTs them unchanged to `{API_BASE_URL}/predict?top_k=3`.
   - Timeouts: 10 s to connect, 60 s to read.
5. **Server (Part 1).** FastAPI receives the body:
   - Rejects multipart forms (415).
   - Reads the body in chunks and stops as soon as it passes 15 MB (413), or reports an empty body (400).
   - Runs the prediction in a thread-pool worker, one at a time behind a lock. Pillow decode errors in the predictor
     become 400.
   - Returns JSON with a random 8-character scan ID.
6. **Model (Part 3).**
   - `DermaXRAIPredictor` repeats the training preprocessing exactly.
   - It runs both ConvNeXt-Base models, averages their softmax probabilities and returns the top-k.
7. **Display (Part 9).**
   - The view model maps the result to `Success` (one finding per prediction, as a percentage) or to `Error`.
   - Each `ScanException.Reason` has its own message; a retry is offered only where it could help.

---

## 2. Architecture

```mermaid
flowchart LR
    subgraph Offline["Offline (team GPU laptop)"]
        HF[(Hugging Face<br/>Derm1M, gated)] --> NB[model/mainmodel.ipynb<br/>Parts 4–6]
        NB --> W[(2 × .pth weights<br/>not in git)]
        RDB[(repoDB full.csv<br/>figshare)] --> NB7[notebook section 28<br/>Part 7]
        NB7 --> MED[(medicine/*.csv)]
    end
    subgraph Server["Python server"]
        SV[backend/server.py<br/>FastAPI · Part 1] --> PR[model/dermaxrai_predictor.py<br/>Part 3]
        W --> PR
    end
    subgraph Phone["Android app (Kotlin, Compose)"]
        UI[Screens<br/>Parts 8–10] --> VM[ScanResultViewModel]
        VM --> API[DermaApi]
        CAM[CameraX + ML Kit] --> UI
    end
    API -- "HTTP(S) POST /predict<br/>raw image bytes" --> SV
    SV -- JSON --> API
    MED -. "not connected yet" .-> SV
```

| Layer | Technology | Responsibility | Parts |
|---|---|---|---|
| Training | Jupyter, pandas, scikit-learn, PyTorch, torchvision, timm, SciPy | Data cleaning, split, training, evaluation | 4–6 |
| Reference data | pandas, repoDB | Disease → generic medicine tables | 7 |
| Inference | PyTorch, timm, Pillow (ImageCms) | Same preprocessing as training; ensemble prediction | 3 |
| API | FastAPI, Starlette, Uvicorn | Validates uploads, serialises predictions, health check | 1–2 |
| Presentation | Kotlin, Jetpack Compose, Material 3 | Screens, theme, navigation | 8, 10 |
| Capture | CameraX, ML Kit face detection | Live preview, face and light check, capture | 9 |
| Client networking | `HttpURLConnection`, `org.json`, coroutines | Upload and parse | 9 |
| Local storage | SharedPreferences, app cache folder | Onboarding flag, theme, captured photos | 8, 9 |

**Architectural style:**

- The app is a **thin client**: it holds no model, and all inference happens on the server.
- Inside the app, the scan feature follows a small **MVVM** pattern: `ScanResultViewModel` exposes a `ScanUiState`
  that the screen observes. The other screens are stateless composables with fixed content.
- The server is **stateless**: it keeps no data between requests and stores no photos.

---

## 3. Cross-file dependency map

| File | Depends on | Used by |
|---|---|---|
| `backend/server.py` | `model/dermaxrai_predictor.py` (via `sys.path`), FastAPI, Pillow | Android `DermaApi` over HTTP; `backend/test_server.py` |
| `backend/test_server.py` | `server.create_app`, `dermaxrai_predictor.load_image`, a fake predictor | `pytest` |
| `model/dermaxrai_predictor.py` | PyTorch, timm, Pillow, NumPy; the `.pth` files | `server.py`; command line |
| `model/mainmodel.ipynb` | Derm1M (Hugging Face), repoDB (figshare), `medicine/label_indications.csv`, `medicine/excluded_drugs.csv` | Produces the `.pth` files, split CSVs, reports and `medicine/disease_medicines*.csv` |
| `DermaApp.kt` | `ThemeViewModel`, `ThemePreferences` | `DermaXRAITheme`, `SettingsActivity` (through `DermaApp.instance`) |
| `OnoardingScreen.kt` (`OnboardingActivity`) | `OnboardingUtiles`, onboarding components, `MainActivity` | Android launcher |
| `MainActivity.kt` | `AppDestinations`, `CradleBottomBar`, `HomeScreen`, `RoutineScreen`, `CameraActivity`, `SettingsActivity`, `PermissionsUtiles` | `OnboardingActivity` |
| `CameraActivity.kt` | CameraX, `FaceQualityAnalyzer`, `GoodState`, `BadState`, `FaceGuide`, `ScanResultActivity` | `MainActivity` (bottom bar) |
| `FaceQualityAnalyzer.kt` | ML Kit face detection | `CameraActivity` |
| `ScanResultActivity.kt` | `ScanResultViewModel`, `ScanUiState` | `CameraActivity` |
| `ScanResultViewModel.kt` | `DermaApi`, `ContentResolver` | `ScanResultActivity` |
| `DermaApi.kt` | `BuildConfig.API_BASE_URL` (from `app/build.gradle.kts` and `local.properties`), `org.json` | `ScanResultViewModel` |
| `ui/theme/Theme.kt` | `DermaApp.instance.themeViewModel`, `Color.kt`, `Type.kt` | Every screen |
| `ui/DermaComponents.kt` | `Theme.kt` (`MaterialTheme.derma`) | Home, routine, settings, onboarding, scan screens |
| `SettingsActivity.kt` | `ThemeViewModel`, `AppearanceCard`, `SettingRow`, `TrustedProcessorCard`, `AboutActivity` | `MainActivity` (gear icon) |
| `res/values/strings.xml` | — | All screens; manifest labels |
| `res/xml/network_security_config.xml` (main / debug) | — | Manifest; decides whether `http://` is allowed |
| `medicine/*.csv` | Notebook section 28 | **Nothing** in the backend or the app |

---

## 4. Algorithms

| # | Algorithm | Where | How it works, in short |
|---|---|---|---|
| A1 | **Exact-duplicate detection** | Notebook sections 7–8 (Part 4) | Hash of the decoded pixels. Two files with the same hash are the same picture even with different names or JPEG metadata. |
| A2 | **Grouped stratified split** | Section 9 (Part 4) | `StratifiedGroupKFold`: each fold has about the same class proportions, and all images of one group (video, post, page) stay in one fold. This prevents near-identical frames from appearing in both training and validation. |
| A3 | **Near-duplicate clustering for CV** | Section 27 (Part 6) | Groups and near-duplicate clusters are nodes of a graph; an image links its group to its cluster. `scipy.sparse.csgraph.connected_components` merges linked nodes into one cross-validation unit. |
| A4 | **Class imbalance handling** | Parts 5 and 6 | Part 2 models: balanced per-epoch sampling (`WeightedRandomSampler`) and logit adjustment (adding log class priors). ConvNeXt: class weights `1/√count` in the loss. |
| A5 | **Label smoothing** | Part 6 | Targets of 0.9 for the true class and the remaining 0.1 spread over the others; reduces over-confidence on noisy labels. |
| A6 | **Transfer learning** | Parts 5, 6 | ImageNet-pretrained backbones (Swin-T, ResNet18, ConvNeXt-Tiny/Base 22K) with a new 20-class head; ConvNeXt fine-tunes all layers with a 10× higher head learning rate. |
| A7 | **AdamW + linear warmup + cosine decay** | Part 6 | The learning rate rises for 1 epoch, then follows a half cosine to near zero; weight decay is decoupled from the gradient step. |
| A8 | **Mixed precision and gradient accumulation** | Part 6 | float16 forward passes with `GradScaler`; 2 micro-batches of 16 add up to an effective batch of 32 on a 6 GB GPU. |
| A9 | **Stochastic depth (drop-path 0.3)** | Part 6 | Randomly skips residual blocks during training, a regulariser for deep networks. |
| A10 | **Ensembling** | Parts 3, 6 | Average of the softmax probabilities of the two Base models; +0.010 macro F1. |
| A11 | **Knowledge distillation, weight soup** (tried, not kept) | Part 6 | KD trains a student on a mix of true labels and softened teacher outputs (temperature 2); a soup averages the weights of several fine-tuned models. |
| A12 | **Test-time augmentation** (optional) | Part 6 | Averages predictions on the image and its mirror; +0.001 F1, not used. |
| A13 | **Inference preprocessing** | Part 3 | EXIF transpose → ICC profile to sRGB → alpha on white → pad to square with the ImageNet mean colour → bilinear resize to 224 → ImageNet normalisation → softmax → top-k. |
| A14 | **Image quality gate** | Part 9 | ML Kit face count on each analysed frame plus average luma of the Y plane; GOOD needs exactly one face and brightness ≥ 35 %. |
| A15 | **Medicine table join** | Part 7 | Inner join of hand-checked indication mappings with approved repoDB rows, anti-join with the exclusion list, group by label and drug keeping the most specific scope. |

---

## 5. How the major components work together

- **Shared preprocessing is the contract between training and serving.**
  - `dermaxrai_predictor.py` reproduces the ConvNeXt validation transform: padding colour (124, 116, 104), 224 px, the
    ImageNet mean and standard deviation.
  - It reads the class list and the architecture name from each checkpoint.
  - `model/convnext_experiments.md` records a check: the predictor gave the same class as the training evaluation on
    30 of 30 validation images.
  - `DermaApi` sends the raw bytes unchanged, so EXIF rotation and colour profiles reach the server intact.
- **Configuration links the app to the server.**
  - `local.properties` → `app/build.gradle.kts` → `BuildConfig.API_BASE_URL` → `DermaApi`.
  - The network security configs decide whether that address may be `http://` (debug) or must be `https://` (release).
- **Errors are translated at each boundary:**
  - Pillow errors become HTTP 400.
  - Size and format problems become 413 and 415.
  - The HTTP status becomes a `ScanException.Reason` (`BAD_IMAGE`, `SERVER`, `NETWORK`, `NO_IMAGE`).
  - Each reason maps to a message string and a retry decision in `ScanUiState.Error`.
- **Theme state is global.** `DermaApp` creates one `ThemeViewModel` backed by `ThemePreferences`. `DermaXRAITheme`
  reads it on every screen, so a change in Settings recolours the whole app.
- **Notebook outputs that the app does not use yet:** the medicine tables and per-class scores. Nothing connects
  them to the server.

---

## 6. Implementation decisions and their reasons

| Decision | Reason (stated in the code or docs unless marked *inferred*) | Part |
|---|---|---|
| Server-side inference instead of on-device | *Inferred:* two 350 MB ConvNeXt-Base models are too large for a phone, and the server can be updated without an app release | 1, 3 |
| Raw bytes body instead of multipart | The bytes reach the server unchanged, with their EXIF rotation and colour profile (`DermaApi` comment); `415` explains the mistake if a form is sent | 1, 9 |
| One prediction at a time behind a lock | PyTorch already uses every CPU core for one image; parallel requests would only add memory | 1 |
| `HttpURLConnection` instead of Retrofit/OkHttp | *Inferred:* one endpoint, so no extra dependency is needed | 9 |
| ConvNeXt-Base 22K | Only backbone changes gave large gains (+0.08 and +0.043 macro F1) | 6 |
| Two-model ensemble (full data + cap 16 frames per video) | +0.010 macro F1; the cap reduces the weight of long YouTube videos | 6 |
| Padding instead of centre-cropping for ConvNeXt | *Inferred:* keeps lesions near the image edge in view (the earlier Swin-T validation uses a centre crop, set by commit `4d20db2`) | 3, 5 |
| uint8 memmap image cache | Training was limited by CPU JPEG decoding, not by the GPU | 6 |
| Group-aware split and CV | Frames of one video, post or page are near-identical; splitting them would inflate scores (notebook markdown, Part 4) | 4, 6 |
| Medicine data from repoDB with hand-checked mappings | Public, citable, approved-indication data; mapping by hand avoids wrong string matches | 7 |
| Debug HTTP, release HTTPS only | Local development without certificates, safety in production | 11 |
| Arabic code comments, English strings | *Inferred:* the Android code was written with Arabic comments and Arabic previews; only English strings exist | 8–11 |

---

## 7. Bugs, weaknesses and edge cases

- **Source:** all entries come from reading the code; none were reproduced by running the Android app.
- **Severity:** *High* = wrong results or misleading users; *Medium* = a broken feature or a likely failure;
  *Low* = code quality.

### 7.1 Model and data

| ID | Severity | Finding | Evidence |
|---|---|---|---|
| B1 | High | The model always answers with one of 20 diseases, even for non-skin photos or other conditions; no rejection threshold | `dermaxrai_predictor.py` top-k (Part 3); `convnext_experiments.md` limitations |
| B2 | High | No independent test set; the reported 0.6152 / 0.5671 was used to choose epochs and the final model, so it is optimistic. The 5-fold CV (section 27) is defined but has not been run | Parts 5, 6; `convnext_experiments.md` line 17 |
| B3 | High | Noisy labels: YouTube frames are 26.5 % of validation but 38 % of errors, and some "psoriasis" videos show moles | `convnext_experiments.md`; audit in section 10 (Part 4) |
| B4 | Medium | `fast_mode = True` is saved in cell 6, while the markdown says to keep it `False` for a full comparison | Part 4, item 8 |
| B5 | Medium | ConvNeXt cache folders are Windows `D:\…` paths | Part 6, item 1 |
| B6 | Low | `fit_convnext` computes macro F1 without `labels=`, so a class absent from a small validation subset would be left out of the average. Every other F1 call passes `labels=` | Cell 52 line 148 (Part 6) |
| B7 | Low | Epoch selection on the same validation set as reporting (see B2) | Parts 5, 6 |
| B8 | Low | Part 2's resume logic rebuilds `seen_images` from `training_pool` instead of `training_rows` | Part 5, item 32 |
| B9 | Low | Part 2 checkpoints (Swin-T, ResNet18) cannot be served: they lack the `architecture` key and use centre-crop preprocessing | Parts 3, 5 |
| B10 | Low | The queue in section 22 holds only `convnext_base_22k_cleandata_v1`, which is marked "not run yet" | Part 6 |
| B11 | Low | Root `requirements.txt` lacks `timm` and `scipy` (both imported by the notebook) and lists unused `torchaudio` and `accelerate` | Part 11 |

### 7.2 Backend and inference

| ID | Severity | Finding | Evidence |
|---|---|---|---|
| B12 | Medium | A non-numeric `DERMAXRAI_MAX_UPLOAD_MB` raises `ValueError` at import, because `app = create_app()` runs on import | `server.py` lines 80, 165 (Part 1) |
| B13 | Low | `--device auto` never selects Apple's `mps`, although the docstring and README list it | Part 1 item 3, Part 3 line 122 |
| B14 | Low | A corrupt embedded ICC profile raises `OSError`; the fallback only catches the expected error, so the request fails with 400 instead of a warning | Part 3 (edge case, verified on 4 Dec 2026) |
| B15 | Medium | No authentication or rate limit; the README says to use only on a trusted network | `backend/README.md` |
| B16 | Low | One lock serialises all predictions. With about 1 s per photo, simultaneous users wait in a queue with no limit or timeout on the server side (the app gives up after 60 s) | `server.py` lines 89, 141–146 (Part 1); `DermaApi` timeouts (Part 9) |

### 7.3 Android app

| ID | Severity | Finding | Evidence |
|---|---|---|---|
| B17 | High | Privacy and security claims go beyond the code: "E2EE 256-bit", "sent encrypted", "never storing your photos", "XRAI vectors kept locally". Debug builds use plain HTTP, captured photos stay in the cache folder, and no XRAI exists | Parts 9, 10, 11 |
| B18 | High | Fixed "results" look like real analysis: last-scan card (acne 78 % etc.), "Combination skin" / "oily and combination", "Match accuracy 96 %", attribution-map placeholder | Parts 9, 10 |
| B19 | High | Onboarding Skip calls `onFinish`, which completes onboarding **without** the medical-disclaimer acknowledgement | Part 10, `OnoardingScreen.kt` line 105 |
| B20 | Medium | The server's `disclaimer` and `warnings` are parsed but never shown | Part 9 |
| B21 | Medium | Many buttons do nothing (empty callbacks): home scan hero, View details, routine cards, step actions, reminder time, log routine, guide, info, export PDF, open routine, privacy policy | Parts 8–10 |
| B22 | Medium | The routine reminder switch schedules nothing; there is no notification code or permission | Part 10 |
| B23 | Medium | Captured photos in the cache folder are never deleted | Part 9, item 21 |
| B24 | Medium | Camera gating requires exactly one **face**, but many classes (cellulitis, scabies, herpes zoster…) occur on the body; such photos need the gallery | Part 9 |
| B25 | Medium | `excludeFromRecents="true"` on the launcher activity probably hides the whole app from Recents (not tested on a device) | Part 11 |
| B26 | Medium | A release build with the default `http://10.0.2.2:8000` fails every scan, because release refuses cleartext | Part 11 |
| B27 | Low | `DermaXRAITheme` ignores its `darkTheme` parameter, and previews need `DermaApp.instance` | Part 8 (`ui/theme/Theme.kt`) |
| B28 | Low | `ThemeViewModel` is created with its constructor, not through a `ViewModelProvider` | Part 8 |
| B29 | Low | Bad-state metrics are fixed: distance always 35 cm, focus always "unstable", "(very weak)" always shown; the same "too dim" text appears when the problem is the face count | Part 9 |
| B30 | Low | Onboarding "Ready" chip checks `page == 3` with pages 0–2 (dead code); KDoc lists non-existent parameters | Part 10 |
| B31 | Low | Settings camera switch is remembered once and does not refresh after returning from system settings | Part 10 |
| B32 | Low | About page: placeholder team members and links; version "1.0.0 (Build 123)" hard-coded while Gradle says 1.0 / 1 | Part 10 |
| B33 | Low | No Arabic translation (`values-ar`), though previews and comments target Arabic; language switch commented out; bottom-bar labels hard-coded | Parts 8, 10, 11 |
| B34 | Low | Unused code and resources: 15 strings, 5 template drawables, `colors.xml`, `Color.kt` values, `LogoTile`, `ConsentCard`, `LanguageSwitch`, `activeLabel`, several imports | Parts 8–11 |
| B35 | Low | Unused dependencies: LiteRT, material3-adaptive-navigation-suite, `ACCESS_NETWORK_STATE`; `camera-view` declared at two versions | Part 11 |
| B36 | Low | Only the two Android Studio template tests exist; no tests for `DermaApi`, the view model or the analyzer | Part 8 |

### 7.4 Medicine data

| ID | Severity | Finding | Evidence |
|---|---|---|---|
| B37 | Medium | The tables are not used by the backend or the app; showing them would need clinical review first, as `medicine/README.md` says | Part 7 |
| B38 | Low | The repoDB figshare item has no licence set; the paper is CC BY 4.0. Reuse terms should be confirmed | `medicine/README.md` |

---

## 8. Documentation compared with the code

| Document | Statement | Code | Verdict |
|---|---|---|---|
| `README.md` | "On-device model inference", "Mobile model conversion" | Inference runs on the server; LiteRT is declared but unused | **Outdated** |
| `README.md` | "Analysis history" planned | Not implemented; home shows fixed sample | Planned, not done |
| `README.md` | Requirements list (11 packages) | Root `requirements.txt` has 14 and still lacks `timm`, `scipy` | **Inconsistent** |
| `README.md` | Project structure: `android/`, `model/`, `dataset/`, `docs/` | Also `backend/`, `medicine/`; `dataset/` is git-ignored | Outdated |
| `README.md` | Work on `dev`, never on `main` | Branch `dev` exists; this work is on `feature/disease-medicine-dataset` | Consistent |
| `model/convnext_experiments.md` | "36,677 training and 9,169 validation images" | The split files, `convnext_retrain.log` and the saved fast_v1 probability array all have **36,777 / 9,195**. The per-class table in the same document sums to 9,169, so 26 validation images may have been excluded at evaluation time; the code does not show where. The training figure looks like a typo | **Contradiction (unresolved)** |
| `model/convnext_experiments.md` | "The Android app no longer shows a model accuracy (it used to show '96.4%')" | `RoutineScreen` shows "Match accuracy 96 %"; onboarding shows "94 %" and "89 %" | **Contradiction** |
| `model/convnext_experiments.md` | "Reproduce" table | A table header with no rows, followed by a sentence, then a second table (lines 126–130): a formatting slip | Minor |
| `backend/README.md` | "`auto` (CUDA if available, else CPU); `mps` for Apple GPUs" | Matches: `mps` only when set explicitly | Consistent |
| `backend/README.md` | Photos never written to disk; logs hold no image data | Matches `server.py` | Consistent |
| `backend/README.md` | "Debug builds allow plain http://; release builds require https://" | Matches the two `network_security_config.xml` files | Consistent |
| App strings | "E2EE 256-bit", "never storing your photos", attribution maps | See B17, B18 | **Contradiction** |
| `android/README.md` | Only a Figma link | No build or run instructions; those are in `backend/README.md` | Incomplete |
| `medicine/README.md` | repoDB link | Fixed this session to the working `.v1` DOI | Consistent |

---

## 9. Suggested improvements (not implemented)

**Note:** everything in this section is a **suggestion**. None of it exists in the code.

### 9.1 Safety and honesty of the app (highest priority)

1. Remove or reword the unsupported claims (B17, B18): drop "E2EE", "never stored" (or delete cached photos after the
   upload, B23), the fixed accuracies and the fixed skin-type lines. Show "No scan yet" instead of sample data.
2. Make Skip go to the disclaimer page instead of finishing (B19). For example, pass
   `onSkip = { scope.launch { pagerState.animateScrollToPage(PAGE_COUNT - 1) } }`.
3. Show the server's `disclaimer` on the result screen, and its `warnings` when not empty (B20).
4. Add a rejection rule (B1). One option: show "Not sure, please consult a dermatologist" when the top probability is
   below a threshold chosen on validation data.

### 9.2 Evaluation

5. Run the 5-fold CV of section 27 and report mean ± standard deviation; keep a small held-out test set that nothing
   selects on (B2).
6. Pass `labels=range(len(class_names))` in `fit_convnext`'s F1 (B6).
7. Correct `convnext_experiments.md` to the measured split sizes, or explain the 26 images (Section 8).

### 9.3 Engineering

8. Wire the empty callbacks or hide the buttons (B21). Make the home scan button open `CameraActivity`.
9. Let the camera accept body photos: a "skin, not face" mode that checks only light and focus (B24).
10. Remove `excludeFromRecents` from the launcher activity, or move it to a separate splash activity (B25).
11. Fail the release build when `API_BASE_URL` is not `https://` (B26).
12. Use `BuildConfig.VERSION_NAME` on the About page and fill in the real team (B32).
13. Add `values-ar/strings.xml` and re-enable the language switch (B33).
14. Remove unused dependencies, strings and drawables (B34, B35), and align CameraX to one version.
15. Validate `DERMAXRAI_MAX_UPLOAD_MB` with a clear message; add `mps` to `auto` (B12, B13).
16. Add an API key or token and HTTPS in front of the server before deployment (B15).
17. Add unit tests for `DermaApi` (with a fake server) and `ScanResultViewModel`, and screenshot tests for the main
    screens (B36).
18. Complete the root `requirements.txt` and pin versions (B11).
19. Replace hard-coded Windows paths with settings relative to the repository (B5).

### 9.4 Features already hinted at by the code

20. Attach the medicine summary to a prediction, after clinical review (B37).
21. Store scan history locally (Room) to feed the home card and the routine.
22. Implement the reminder with WorkManager and the notification permission (B22).
23. Compute a real explanation map (for example Grad-CAM or XRAI) on the server and draw it in the existing `HeatMap`
    slot.

---

## 10. Glossary

| Term | Meaning in this project |
|---|---|
| **AdamW** | Optimiser that adapts the step size per weight and applies weight decay separately from the gradient |
| **AGP** | Android Gradle Plugin, the build logic for Android apps |
| **Augmentation** | Random changes to training images (flip, rotation, brightness) so the model generalises |
| **Backbone** | The pretrained feature-extraction part of a network; the *head* is the final classifier |
| **BOM** | Bill of materials: a list of library versions known to work together (Compose BOM) |
| **BuildConfig** | Class generated by Gradle holding build-time constants such as `API_BASE_URL` |
| **CameraX** | Android Jetpack camera library; `LifecycleCameraController` binds the camera to a screen's lifecycle |
| **Checkpoint** | A saved `.pth` file with model weights and metadata (classes, architecture, settings) |
| **Cleartext traffic** | Unencrypted `http://` requests; forbidden in release builds here |
| **Composable** | A Kotlin function annotated `@Composable` that describes part of the UI |
| **ConvNeXt** | A convolutional network family (2022) with a modernised ResNet design; Base 22K is pretrained on ImageNet-22K |
| **Cosine schedule** | Learning rate that decreases along half a cosine curve |
| **Cross-validation (k-fold)** | Training k models, each tested on a different held-out fold, to estimate performance more reliably |
| **Derm1M** | A public dermatology image-text dataset (CC BY-NC 4.0), downloaded from Hugging Face |
| **Drop-path** | Randomly skipping residual blocks during training (stochastic depth) |
| **EXIF** | Photo metadata, including the camera orientation |
| **Ensemble** | Combining several models; here, averaging their probabilities |
| **FastAPI** | Python web framework used for the backend |
| **GradScaler** | PyTorch helper that scales the loss to avoid underflow in float16 training |
| **ICC profile** | Colour-space description embedded in an image; converted to sRGB before prediction |
| **Knowledge distillation** | Training a student model to mimic a teacher's softened outputs |
| **Label smoothing** | Replacing one-hot targets by slightly softer ones (here 0.9/0.1) |
| **Logit adjustment** | Adding log class frequencies to the model's scores to correct class imbalance |
| **Macro F1** | The F1 score computed per class and averaged equally, so rare classes count as much as common ones |
| **Memmap** | A NumPy array stored in a file and paged into memory on demand |
| **ML Kit** | Google's on-device ML library; used only for face detection |
| **MVVM** | Model–View–ViewModel: the screen observes state held by a view model |
| **Network security config** | Android XML that sets which connections an app may make |
| **Padding to square** | Adding borders so an image becomes square without cropping or distortion |
| **repoDB** | A public database of approved and failed drug–indication pairs (Brown & Patel, 2017) |
| **Softmax** | Turns raw scores into probabilities that sum to 1 |
| **State hoisting** | Passing state and callbacks into a composable instead of keeping them inside |
| **StratifiedGroupKFold** | Split that keeps class proportions and never separates a group |
| **Swin Transformer** | A vision transformer with shifted windows; Swin-Tiny was an earlier model here |
| **timm** | PyTorch Image Models: library that builds ConvNeXt by name |
| **Top-k** | The k highest-probability classes |
| **Uvicorn** | ASGI server that runs the FastAPI app |
| **Version catalogue** | `gradle/libs.versions.toml`, one list of library names and versions |
| **Weight soup** | Averaging the weights of several fine-tuned models into one model |
| **XRAI** | An attribution method that highlights image regions behind a prediction; named in the app but not implemented |

---

## 11. Coverage audit (Phase 4)

- **How it was built:** a script made each part from the source files and the explanation notes.
- **Exact copies:** it copies the source lines into the document and stops if any non-blank line is covered zero times
  or more than once.

| Part | Source | Units | Coverage check |
|---|---|---|---|
| 1 | `backend/server.py` | 1 file | Line ranges checked against the source |
| 2 | `backend/test_server.py` | 1 file | Line ranges checked; tests run: 11 passed |
| 3 | `model/dermaxrai_predictor.py` | 1 file | Line ranges checked |
| 4 | Notebook cells 0–30 | 17 code + 14 markdown cells | Every non-blank line exactly once |
| 5 | Notebook cells 31–47 | 8 code + 9 markdown cells | Every non-blank line exactly once |
| 6 | Notebook cells 48–64 | 8 code + 9 markdown cells | Every non-blank line exactly once |
| 7 | Notebook cells 65–66 | 1 code + 1 markdown cell | Every non-blank line exactly once |
| 8 | Android core and navigation | 15 Kotlin files, 999 lines | Every non-blank line exactly once |
| 9 | Android scan feature | 8 Kotlin files, 2,105 lines | Every non-blank line exactly once |
| 10 | Android home, onboarding, routine, settings | 21 Kotlin files, 4,120 lines | Every non-blank line exactly once |
| 11 | Build and configuration | 26 files, 702 lines | Every non-blank line exactly once |

**Totals:** 44 of 44 Kotlin files; 3 of 3 Python source files; 67 of 67 notebook cells; all hand-written build,
manifest, resource and requirement files. The generated, binary and template files listed in Part 0 and Part 11 are
identified but not walked line by line.
