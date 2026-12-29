# DermaXRAI Android app

- **Project:** `android/DermaXRAI/` (Kotlin + Jetpack Compose, package `com.codenytra.amme.dermaxrai`).
- **UI design (Figma):** https://www.figma.com/design/sM1tzYM7aCtP6QWxNpAjC1/DermaXRAI?node-id=0-1&t=sWvFTtLvmxx35Xcu-1
- **The model runs on the phone:** the app needs no server and has no internet permission.

---

## 1. Install the app

1. Download the APK from the repository's **Releases** page on the phone.
2. Open it and allow installing apps from this source.

- **Size:** about 600 MB, because both ConvNeXt networks and the search model of the chat are inside. The chat also needs
  a 2.5 GB file once (section 4.1).
- **Needs:** Android 8.0 or newer. A scan uses about 1.3 GB of memory while it runs.

---

## 2. Build the app

### 2.1 Make the model file

`skin_model.tflite` (352 MB) is too large for Git. Make it once from the two `.pth` files in `model/`, in a separate
Python environment:

```bash
pip install litert-torch timm pillow
cd model
python convert_to_litert.py --output ../android/DermaXRAI/app/src/main/assets
```

- **Default, 16-bit:** on 200 validation photos it gave the same top class as the backend every time; no probability
  differed by more than 0.0021.
- **`--bits 8`:** half the size, but the top class changed on 14 of the 200 photos, so the app does not use it.

### 2.2 Make the case database for the chat

`cases.db` (the case texts) and the search model (164 MB) are not in Git either. First accept Google's terms on the
[model's Hugging Face page](https://huggingface.co/litert-community/embeddinggemma-biomed-text-270m-litert-lm). The
script also needs the two Derm1M CSV files in `model/`, and takes 10 to 20 minutes:

```bash
pip install pandas litert-lm-api huggingface_hub
hf auth login
cd model
python make_case_database.py
```

- **Derm1M is non-commercial (CC BY-NC 4.0) and must be requested on its own page.** An APK with `cases.db` contains
  its texts: share it only for non-commercial use, and keep the credit to its authors (`assets/Notice.txt`).
- **The search model is under Google's
  [Health AI Developer Foundations terms](https://developers.google.com/health-ai-developer-foundations/terms).** Before
  sharing an APK, state in the release that their use restrictions (section 3.2) apply to every user. The notice and a
  copy of the terms are inside the app (`assets/Notice.txt` and `assets/HAI-DEF-Terms-of-Use.txt`).

### 2.3 Build

Open `android/DermaXRAI` in Android Studio and press **Run**. The medicine tables are copied from `medicine/`
automatically.

---

## 3. How a scan works

| Step | File in `core/data/local` | What it does |
|---|---|---|
| 1 | `PhotoReader.kt` | Opens the photo: sRGB colours, transparent parts on white, turned upright |
| 2 | `PillowResize.kt` | Pads to a square and resizes to 224 x 224, with the same pixels as Pillow in the backend |
| 3 | `SkinClassifier.kt` | Runs the model with LiteRT and keeps the 3 most likely classes |
| 4 | `MedicineTable.kt` | Looks up the generic medicines of the top class |

---

## 4. How the chat works

Open it with **Ask about this result** under a scan, or with the chat icon on the home screen.

| Step | File | What it does |
|---|---|---|
| 1 | `ChatPrompt.kt` | Decides what to search for. "Is it contagious?" means the most likely class of the photo, unless the question names a disease |
| 2 | `CaseSearch.kt` | EmbeddingGemma for Biomedicine turns the question into 768 numbers; the 6 closest of the 9,217 cases are taken |
| 3 | `ChatPrompt.kt` | Writes the prompt: scan result, numbered cases, question |
| 4 | `ChatModel.kt` | Gemma 4 E2B writes the answer, on the GPU, or on the CPU when the phone does not support that |
| 5 | `features/chat` | Shows the answer with the cases behind it. The chat is never saved |

### 4.1 First use

Gemma is a 2.5 GB file and the app has no internet permission. The chat screen therefore asks once to:

1. Download the file in the browser, on Wi-Fi.
2. Choose the downloaded file. The app copies it, so keep 5 GB free; the download can be deleted afterwards.

### 4.2 How good is the search?

`model/test_case_search.py` uses 62 questions written by hand, each from one case:

| Search | Right case in the first 5 | Right case in the first 10 |
|---|---|---|
| Equal words (BM25) | 45% | 52% |
| EmbeddingGemma 2 | 60% | 73% |
| **EmbeddingGemma for Biomedicine (used)** | **71%** | **74%** |
| EmbeddingGemma for Biomedicine and equal words | 68% | 74% |

62 questions is a small test, so differences of a few points can be chance.

---

## 5. Tests

Run these from `android/DermaXRAI`:

```bash
sh gradlew testDebugUnitTest
```

The other tests need an emulator or a phone. `PhoneModelTest` compares the phone with the backend on real photos;
`ChatOnPhoneTest` tries the case search, and Gemma when its file is in the app:

```bash
python ../../model/make_phone_test.py
sh gradlew connectedDebugAndroidTest
```

**Result on 29 December 2026** (Android emulator): 39 photos, including rotated, mirrored, transparent and gray ones.
The largest difference from the backend was 0.0018, at about 1 s per photo.

**Chat, same day and emulator** (Gemma on the CPU, because the emulator's graphics chip cannot run it): the case search
takes about 0.1 to 0.4 s and an answer mostly 5 to 15 s (30 s for the first one, while Gemma loads), using about 1.8 GB of memory. Gemma on a real phone's GPU is not tested yet.

---

## 6. Limitations

- **Always one of 20 classes:** a photo of something else also gets a class. The app hides results below 40%.
- **The chat can be wrong:** Gemma may misread a case. The cases it used are shown under each answer.
- **Treatments:** the chat may repeat which treatments a case mentions. It is told to never give a dose.
- **Not a diagnosis:** this is a research model.
