# DermaXRAI Android app

- **Project:** `android/DermaXRAI/` (Kotlin + Jetpack Compose, package `com.codenytra.amme.dermaxrai`).
- **UI design (Figma):** https://www.figma.com/design/sM1tzYM7aCtP6QWxNpAjC1/DermaXRAI?node-id=0-1&t=sWvFTtLvmxx35Xcu-1
- **The model runs on the phone:** the app needs no server and has no internet permission.

---

## 1. Install the app

1. Download the APK from the repository's **Releases** page on the phone.
2. Open it and allow installing apps from this source.

- **Size:** about 400 MB, because both ConvNeXt networks are inside.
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

### 2.2 Build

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

## 4. Tests

Run these from `android/DermaXRAI`:

```bash
sh gradlew testDebugUnitTest
```

The second test compares the phone with the backend on real photos. It needs an emulator or a phone:

```bash
python ../../model/make_phone_test.py
sh gradlew connectedDebugAndroidTest
```

**Result on 29 December 2026** (Android emulator): 39 photos, including rotated, mirrored, transparent and gray ones.
The largest difference from the backend was 0.0018, at about 1 s per photo.

---

## 5. Limitations

- **Always one of 20 classes:** a photo of something else also gets a class. The app hides results below 40%.
- **Not a diagnosis:** this is a research model.
