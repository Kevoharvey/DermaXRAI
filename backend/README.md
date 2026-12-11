# DermaXRAI backend

The HTTP server between the Android app and the skin-disease model.

- **What it does:** the app sends a photo → the server runs the ConvNeXt model (`model/dermaxrai_predictor.py`) →
  it answers with the most likely classes and the generic medicines approved for the top class.
- **Privacy:** photos stay in memory for the request only. They are never written to disk, and the logs hold no image
  data and no prediction, as the app's privacy text promises.

---

## 1. Run it

From the repository root:

```bash
pip install -r backend/requirements.txt
python backend/server.py
```

- **Port:** 8000 on all network interfaces, so a phone on the same Wi-Fi can reach it.
- **API docs** (with a "Try it out" button): http://localhost:8000/docs
- **Speed:** about 1 s per photo for the two-model ensemble on an Apple-silicon CPU, after a few seconds of start-up.

### 1.1 Weights

The weight files (about 350 MB each) are not in Git. By default the server loads the final model, the ensemble of
these two files in `model/`:

| File | SHA-256 |
|---|---|
| `model/convnext_base_22k_cleandata_v2_model.pth` | `b817f697…216504e` |
| `model/convnext_base_22k_cleandata_noyt_v2_model.pth` | `37695471…f988f8c696` |

- **Scores:** 64.0% accuracy, macro F1 0.572 on the "clean, max 5 per group" validation view (see
  [`model/convnext_experiments.md`](../model/convnext_experiments.md)).
- **Earlier pair:** `convnext_base_22k_v1` + `convnext_base_22k_cap16_v1` (62.7%, 0.563). It still loads without a
  warning:

```bash
python backend/server.py --weights model/convnext_base_22k_v1_model.pth model/convnext_base_22k_cap16_v1_model.pth
```

### 1.2 Options

| Option | Environment variable | Default |
|---|---|---|
| `--weights` | `DERMAXRAI_WEIGHTS` (comma-separated) | the two files above |
| `--device` | `DERMAXRAI_DEVICE` | `auto` (CUDA, else MPS on an Apple Silicon Mac, else CPU) |
| `--max-upload-mb` | `DERMAXRAI_MAX_UPLOAD_MB` | 15 |
| `--host`, `--port` | | `0.0.0.0`, `8000` |

---

## 2. API

### 2.1 `POST /predict?top_k=3`

- **Body:** the image file itself (JPEG, PNG or WebP), **not** a form.
- **`top_k`:** 1 to 20 (default 3).

```bash
curl -X POST "http://localhost:8000/predict?top_k=3" --data-binary @photo.jpg
```

```json
{
  "scan_id": "751F9001",
  "predictions": [
    {"label": "basal cell carcinoma", "display_name": "Basal cell carcinoma", "probability": 0.5967},
    {"label": "squamous cell carcinoma", "display_name": "Squamous cell carcinoma", "probability": 0.3767},
    {"label": "melanoma", "display_name": "Melanoma", "probability": 0.014}
  ],
  "models": ["convnext_base_22k_cleandata_v2", "convnext_base_22k_cleandata_noyt_v2"],
  "warnings": [],
  "disclaimer": "Research model, not a medical diagnosis. Consult a dermatologist.",
  "medicines": {
    "label": "basal cell carcinoma",
    "items": [
      {"generic_name": "Fluorouracil", "scope": "exact"},
      {"generic_name": "Imiquimod", "scope": "exact"},
      {"generic_name": "Sonidegib", "scope": "exact"},
      {"generic_name": "Vismodegib", "scope": "exact"}
    ],
    "note": "",
    "disclaimer": "Generic medicines approved for this condition in repoDB. General information, not a prescription: ask a doctor or pharmacist before using any medicine."
  }
}
```

- **`warnings`:** unknown weight files, and images whose colours could not be handled exactly as in training.
- **`medicines`:** a lookup for the **top class only** in `medicine/disease_medicines.csv` (built by section 22 of the
  notebook; see [`medicine/README.md`](../medicine/README.md)).
  - `items` are ordered by `scope`: `exact` (approved for this disease) → `related` → `broader` (approved for a wider
    group that includes it).
  - `items` is empty for classes with no reliable medicine (for example rosacea, nevus), and `note` says why.
  - `medicines` is `null` if the tables are missing.

**Note:** the medicine tables have not been reviewed by a clinician yet.

### 2.2 Errors

| Status | When |
|---|---|
| 400 | Empty body, not an image, or a damaged image |
| 413 | Larger than the upload limit |
| 415 | Sent as a multipart form instead of raw bytes |
| 422 | `top_k` outside 1 to 20 |

Error bodies look like `{"detail": "..."}`.

### 2.3 `GET /health`

Returns `status`, the loaded `models`, `device`, the 20 `classes` and `medicines_loaded`.

---

## 3. Connect the Android app

The app reads the server address from `dermaxrai.apiUrl` in `android/DermaXRAI/local.properties` (not committed):

| Where the app runs | Value |
|---|---|
| Android emulator on the same computer as the server | nothing to set (default `http://10.0.2.2:8000`) |
| Real phone on the same Wi-Fi | `dermaxrai.apiUrl=http://<computer's IP>:8000` (macOS: `ipconfig getifaddr en0`) |
| Deployed server | `dermaxrai.apiUrl=https://your-server.example.com` |

- **After changing it:** sync Gradle.
- **HTTP vs HTTPS:** debug builds allow plain `http://`; release builds require `https://`.
- **Phone cannot connect:** check that the computer's firewall allows incoming connections on port 8000.
- **App code:** `core/data/remote/DermaApi.kt` (HTTP call) and `features/scan/ScanResultViewModel.kt` (loading,
  result and error states).

---

## 4. Tests

```bash
pytest backend/
```

The tests use a fake model, so they need no weight files.

---

## 5. Limitations

- **Always one of 20 classes:** even a photo that isn't skin, or shows another condition, gets a class. There is no
  rejection threshold yet.
- **No authentication:** run it on a trusted network, or put it behind HTTPS and an API key before exposing it to the
  internet.
- **Not a medical device:** a research model. Derm1M is CC BY-NC 4.0 (non-commercial use only).
