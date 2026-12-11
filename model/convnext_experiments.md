# DermaXRAI model: ConvNeXt experiments and the model for the backend

The 20-class skin-disease classifier trained on Derm1M: what was tried after the ResNet18 baseline, the model to use
now, and how the backend calls it.

---

## 1. Summary

| Item | Value |
|---|---|
| Model to use | Ensemble (average of probabilities) of `convnext_base_22k_cleandata_v2` + `convnext_base_22k_cleandata_noyt_v2` |
| Architecture | ConvNeXt-Base, ImageNet-22K pre-training (`timm`: `convnext_base.fb_in22k_ft_in1k`), 87.6M parameters each |
| Training data | The cleaned data of section 10 plus the checked extra images of section 10a; the second model also leaves out every YouTube frame |
| Input | One RGB image, padded to square, 224 x 224 |
| Output | Probabilities for 20 classes (top-k) |
| **Score to quote:** "clean, max 5 per group" (6,351 images) | **accuracy 0.640, macro F1 0.572** |
| Without YouTube frames (6,560 images) | accuracy 0.669, macro F1 0.592 |
| Earlier backend pair (`convnext_base_22k_v1` + `convnext_base_22k_cap16_v1`), same view | accuracy 0.627, macro F1 0.563 |

- **Slightly optimistic:** the validation set also chose each model's best epoch and the final pair.
- **Cross-validation:** 3 of 5 folds are done (section 2.4). They score the training recipe, not these two models.
- **App:** no longer shows a model accuracy (it used to show a hard-coded "96.4%", which was wrong).

---

## 2. Results

- **Split:** section 9 of the notebook (`StratifiedGroupKFold`, seed 42, grouped by video / post / article / page):
  36,777 training and 9,195 validation images. Every model below is scored on the same 9,195 images.
- **Views** (section 10.12):

| View | Images | What it is |
|---|---:|---|
| Original validation | 9,195 | Every validation image |
| Without YouTube | 6,560 | Every validation image that is not a YouTube frame |
| YouTube only | 2,635 | Only the YouTube frames |
| Clean validation | 6,831 | Without copies of training images, repeated pictures, one picture with two labels, generic or unnamed YouTube frames, blank and greyscale images |
| **Clean, max 5 per group** | **6,351** | The clean images, at most 5 per video, post, article or page (seeded random pick). **The score to quote** |

### 2.1 Models and ensembles

All four are ConvNeXt-Base (ImageNet-22K), 6 epochs, the same recipe (section 4).

| Run | Training data | Clean, max 5 (acc / F1) | Without YouTube (acc / F1) | Original (acc / F1) | YouTube only (acc) |
|---|---|---|---|---|---:|
| convnext_base_22k_v1 | Original data | 0.615 / 0.546 | 0.653 / 0.575 | 0.598 / 0.538 | 0.462 |
| convnext_base_22k_cap16_v1 | Original, at most 16 frames per YouTube video | 0.615 / 0.551 | 0.652 / 0.578 | 0.596 / 0.542 | 0.456 |
| convnext_base_22k_cleandata_v2 | Cleaned + extra images | 0.630 / 0.564 | 0.658 / 0.584 | 0.577 / 0.532 | 0.376 |
| convnext_base_22k_cleandata_noyt_v2 | Cleaned + extra images, no YouTube; best epoch on clean, max 5 | 0.630 / 0.558 | 0.660 / 0.578 | 0.563 / 0.519 | 0.323 |
| v1 + cap16 | Earlier backend pair | 0.627 / 0.563 | 0.663 / 0.590 | 0.608 / 0.553 | 0.468 |
| **cleandata_v2 + cleandata_noyt_v2** | **Backend pair (model to use)** | **0.640 / 0.572** | **0.669 / 0.592** | 0.580 / 0.537 | 0.358 |
| cleandata_v2 + cap16 | | 0.634 / 0.570 | 0.665 / 0.591 | 0.599 / 0.550 | 0.434 |
| v1 + cap16 + cleandata_v2 | | 0.635 / 0.573 | 0.669 / 0.600 | 0.609 / 0.559 | 0.458 |
| All four | | 0.640 / 0.577 | 0.672 / 0.600 | 0.607 / 0.560 | 0.444 |

- **Why this pair:** it beats the earlier pair on the two views that matter (+1.3 points of accuracy on clean, max 5,
  +0.6 without YouTube). All four together add only +0.005 macro F1 for twice the work per photo.
- **Weaker on YouTube frames:** 0.358 against 0.468 for the earlier pair, so the original view (28.7 % YouTube) is
  lower. App photos are not video frames, and many YouTube labels are wrong (section 3.1), but this has not been
  tested on real app photos.
- **Without YouTube in training:** `cleandata_noyt_v2` matches `cleandata_v2` on clean, max 5 (0.630 both), so the
  YouTube frames add little for photos.
- **Noise:** gaps under about 0.01 can come from the seed or the epoch choice.
- **Saved tables:** `convnext_comparison.csv`, `all_models_ranking.csv`, `<run>_summary.csv`, `<run>_report.csv`.

### 2.2 Validation errors by image source (backend pair, 3,864 errors on 9,195 images)

```mermaid
pie showData
    "YouTube frames" : 1693
    "public datasets" : 588
    "IIYI" : 561
    "Textbooks" : 493
    "PubMed" : 444
    "Other (Twitter, Reddit, public medical)" : 85
```

- **YouTube is over-represented in errors:** 28.7 % of validation, 43.8 % of the errors.
- **Psoriasis-heavy:** 50.3 % of YouTube validation frames are labelled psoriasis (9.0 % elsewhere).

### 2.3 Per-class scores of the backend pair (all 9,195 validation images)

| Class | Precision | Recall | F1 | Images |
|---|---:|---:|---:|---:|
| acne | 0.494 | 0.596 | 0.540 | 319 |
| basal cell carcinoma | 0.576 | 0.639 | 0.605 | 501 |
| bullous pemphigoid | 0.269 | 0.405 | 0.323 | 131 |
| cellulitis | 0.308 | 0.479 | 0.375 | 117 |
| eczema | 0.619 | 0.653 | 0.636 | 1007 |
| folliculitis | 0.368 | 0.511 | 0.428 | 178 |
| herpes zoster | 0.661 | 0.596 | 0.627 | 285 |
| impetigo | 0.462 | 0.507 | 0.483 | 144 |
| lichen planus | 0.346 | 0.408 | 0.375 | 267 |
| melanoma | 0.612 | 0.545 | 0.577 | 877 |
| molluscum contagiosum | 0.675 | 0.810 | 0.736 | 357 |
| nevus | 0.689 | 0.788 | 0.735 | 1248 |
| pityriasis rosea | 0.432 | 0.702 | 0.535 | 104 |
| psoriasis | 0.645 | 0.353 | 0.457 | 1916 |
| rosacea | 0.309 | 0.423 | 0.357 | 111 |
| scabies | 0.364 | 0.362 | 0.363 | 163 |
| seborrheic keratoses | 0.872 | 0.833 | 0.852 | 353 |
| squamous cell carcinoma | 0.490 | 0.654 | 0.560 | 381 |
| urticaria | 0.620 | 0.622 | 0.621 | 458 |
| vitiligo | 0.489 | 0.637 | 0.553 | 278 |

- **Psoriasis recall is low (0.353)** mostly because of the YouTube frames labelled psoriasis (section 2.2).
- **Weakest classes:** rosacea, scabies, bullous pemphigoid, cellulitis and lichen planus (F1 under 0.38), all with
  few images.

### 2.4 Cross-validation (section 21, 3 of 5 folds)

- **Recipe:** `convnext_base_22k_v1` settings on the cleaned data plus the extra images
  (`cvName = "cv5_convnext_base_22k_external"`), last epoch kept, so the held-out images never choose the model.
- **Status:** folds 0 to 2 finished; fold 3 stopped after epoch 2 when the Mac restarted (11 Dec 2026). Running the
  notebook again resumes it.

| Fold | Held-out accuracy | Held-out macro F1 |
|---|---:|---:|
| 0 | 0.588 | 0.550 |
| 1 | 0.587 | 0.533 |
| 2 | 0.591 | 0.544 |
| Mean of 3 | 0.589 | 0.542 |

- **On every held-out image:** these are like the "original validation" view, not "clean, max 5". Cell 21.4 adds the
  other views when the folds are scored.
- **Small spread:** the three folds are within 0.4 points of accuracy of each other.

---

## 3. Earlier results (older split)

These runs used an older split (`StratifiedGroupKFold`, 5 folds, seed 42, grouped by video / post / article / page):
36,677 training and 9,169 validation images, before the data audit. The scores are on all validation images, so they
cannot be compared with section 2.

| Run | Change | Accuracy | Macro F1 | Without YouTube (acc / F1) |
|---|---|---:|---:|---|
| simple_run_1 | ResNet18 baseline | 0.5041 | 0.4152 | - |
| gpu_run_1 | ResNet18, layer4 fine-tuned | 0.5119 | 0.4279 | 0.5402 / 0.4533 |
| convnext_tiny_v2 | ConvNeXt-Tiny, all layers, AdamW + cosine, label smoothing, drop-path 0.3 | 0.5716 | 0.5106 | 0.6295 / 0.5554 |
| convnext_tiny_v2_seed7 | same, training seed 7 | 0.5783 | 0.5140 | 0.6341 / 0.5587 |
| convnext_tiny_288_v1 | same, 288 px | 0.5761 | 0.5135 | 0.6320 / 0.5575 |
| Tiny ensemble (v2 + seed7 + 288) | average of 3 | 0.5893 | 0.5298 | - |
| convnext_base_22k_v1 | ConvNeXt-Base, ImageNet-22K | 0.6084 | 0.5568 | 0.6644 / 0.5965 |
| convnext_base_22k_cap16_v1 | same, at most 16 frames per YouTube video | 0.6053 | 0.5536 | 0.6668 / 0.6008 |
| Base + Base cap16 | average of 2 (backend pair until Dec 2026) | 0.6152 | 0.5671 | 0.6743 / 0.6106 |

**Tried and not kept:**

- Stronger augmentation on ResNet18 (lower score).
- Knowledge distillation (0.5065 F1).
- Weight soup (0.512 F1).
- Horizontal-flip test-time augmentation (+0.001 F1 on the ensemble for double the time).
- Adding Tiny models to Base (no gain).

### 3.1 Validation errors by image source (Base + Base cap16, 3,528 errors)

```mermaid
pie showData
    "YouTube frames" : 1333
    "public datasets" : 631
    "IIYI" : 611
    "Textbooks" : 439
    "PubMed" : 429
    "Other (Twitter, Reddit, public medical)" : 85
```

- **YouTube is over-represented in errors:** 26.5 % of validation, 38 % of the errors.
- **Psoriasis-heavy:** 55 % of YouTube frames are labelled psoriasis (8.5 % elsewhere).
- **Wrong video labels:** several "psoriasis" videos show moles or melanomas (for example `youtube:Xl3sMLqhK30`,
  314 validation frames of a pigmented mole). Part of the measured error is label noise, not model error.

**Note:** checked visually by a non-specialist; a clinician should confirm.

### 3.2 Per-class scores of Base + Base cap16 (validation)

| Class | Precision | Recall | F1 | Images |
|---|---:|---:|---:|---:|
| acne | 0.576 | 0.572 | 0.574 | 318 |
| basal cell carcinoma | 0.639 | 0.687 | 0.662 | 501 |
| bullous pemphigoid | 0.444 | 0.455 | 0.449 | 132 |
| cellulitis | 0.403 | 0.552 | 0.465 | 116 |
| eczema | 0.660 | 0.634 | 0.646 | 1007 |
| folliculitis | 0.344 | 0.438 | 0.385 | 178 |
| herpes zoster | 0.677 | 0.682 | 0.680 | 283 |
| impetigo | 0.453 | 0.438 | 0.445 | 144 |
| lichen planus | 0.425 | 0.447 | 0.436 | 266 |
| melanoma | 0.677 | 0.541 | 0.601 | 863 |
| molluscum contagiosum | 0.698 | 0.756 | 0.726 | 357 |
| nevus | 0.629 | 0.808 | 0.707 | 1243 |
| pityriasis rosea | 0.359 | 0.495 | 0.416 | 103 |
| psoriasis | 0.638 | 0.532 | 0.580 | 1914 |
| rosacea | 0.437 | 0.532 | 0.480 | 111 |
| scabies | 0.470 | 0.387 | 0.424 | 163 |
| seborrheic keratoses | 0.890 | 0.824 | 0.856 | 353 |
| squamous cell carcinoma | 0.550 | 0.505 | 0.527 | 380 |
| urticaria | 0.620 | 0.691 | 0.654 | 459 |
| vitiligo | 0.654 | 0.604 | 0.628 | 278 |

---

## 4. Method and decisions

| Decision | Choice | Reason |
|---|---|---|
| Backbone | ConvNeXt-Base, ImageNet-22K | The only large gains came from the backbone: ResNet18 to ConvNeXt-Tiny +0.08 macro F1, Tiny to Base 22K +0.043 |
| Training | All layers, AdamW (backbone 1e-4, head 1e-3, weight decay 0.05), 1 warmup epoch then cosine, 6 epochs, effective batch 32 (16 x 2 accumulation), fp16, drop-path 0.3 | Same recipe for every ConvNeXt run, so runs are comparable |
| Loss | Cross-entropy, class weights 1/sqrt(count), label smoothing 0.1 | Class imbalance; noisy labels |
| Augmentation | Horizontal flip, rotation 10, small brightness/contrast jitter | Stronger augmentation lowered the score |
| Speed | Images pre-resized once into uint8 memmap caches | Training was limited by CPU image loading, not the GPU |
| Final model | Average of two Base models on the cleaned data plus the extra images, one without YouTube frames | Best pair on clean, max 5 (0.640 / 0.572), +0.013 accuracy over the earlier pair (Base + Base cap16) |
| YouTube data | Kept in one model, left out of the other | Capping frames per video did not change the score; leaving YouTube out did not lower the clean score (section 2.1) |

---

## 5. Using the model in the backend

- **Code:** `model/dermaxrai_predictor.py`.
- **Install:** `pip install -r model/requirements.txt`.
- **HTTP server the app calls:** `backend/server.py` (see `backend/README.md`).

```python
from dermaxrai_predictor import DermaXRAIPredictor

predictor = DermaXRAIPredictor([
    "weights/convnext_base_22k_cleandata_v2_model.pth",
    "weights/convnext_base_22k_cleandata_noyt_v2_model.pth",
])  # load once at server start; uses the GPU if there is one

result = predictor.predict(image_bytes, top_k=3)  # path, bytes, file object or PIL image
# {"predictions": [{"label": "melanoma", "probability": 0.9019}, ...],
#  "models": ["convnext_base_22k_cleandata_v2", "convnext_base_22k_cleandata_noyt_v2"], "warnings": []}
```

Command-line test: `python model/dermaxrai_predictor.py photo.jpg --weights <file1> <file2>`

| Item | Value |
|---|---|
| Class order (index 0 to 19) | acne, basal cell carcinoma, bullous pemphigoid, cellulitis, eczema, folliculitis, herpes zoster, impetigo, lichen planus, melanoma, molluscum contagiosum, nevus, pityriasis rosea, psoriasis, rosacea, scabies, seborrheic keratoses, squamous cell carcinoma, urticaria, vitiligo (also stored in each checkpoint as `classes`) |
| Preprocessing | EXIF rotation; ICC profile to sRGB; transparent pixels on white; pad to square with colour (124, 116, 104) and resize to 224 x 224 (bilinear); scale to 0-1; normalise with mean (0.485, 0.456, 0.406), std (0.229, 0.224, 0.225) |
| Errors | A file that is not an image raises `PIL.UnidentifiedImageError` (return HTTP 400). Images whose colour data could not be handled as in training are still predicted and get a message in `warnings` |
| Check done | On 30 validation images, the predictor with the backend pair gave the same class as the notebook for 30 of 30, with probabilities within 0.0019 (CPU float32 vs MPS float16). The earlier pair: 30 of 30, within 0.0016 |
| Speed | Not measured on a server. Apple-silicon Mac CPU: about 0.18 s per image per model (batch of 30); a cloud CPU: about 0.23 s |

### 5.1 Weights (not in the repository)

- **Size:** about 350 MB each; not committed (team rule).
- **Where to get them:** ask Ismaiel.
- **Check:** compare SHA-256 hashes; the predictor warns if a hash is unknown.

| File | SHA-256 |
|---|---|
| `convnext_base_22k_cleandata_v2_model.pth` | `b817f697e67bea54d510416b17f10a7ac26a4d57c66c8eb00ea882cb5216504e` |
| `convnext_base_22k_cleandata_noyt_v2_model.pth` | `376954714d7137c257741f97bde7c65fac5b90efe88dc1de050180f988f8c696` |
| `convnext_base_22k_v1_model.pth` (earlier pair) | `a89806d65e58b7c186ad30bfd46a968fdeaaebb7c12090379225495f008e17ce` |
| `convnext_base_22k_cap16_v1_model.pth` (earlier pair) | `ce3f850c226cca4778a5d9b1a34a3a30dec78242eb933b51507a91a51cd7cf97` |

---

## 6. Reproduce

Everything is in `model/mainmodel.ipynb`; there are no separate training scripts. Run sections 1–11 (data, split,
data audit), then the ConvNeXt cells.

| Step | Where in `model/mainmodel.ipynb` |
|---|---|
| Cleaning and split (keep `seed = 42`, `splitReferenceRun = "dropout_040_run"`) | Sections 1–9 |
| Data audit and fixes (`data_audit/data_audit_report.md`) | Section 10 |
| Image cache, ConvNeXt models, training function | Cells 15.2–15.5 |
| Every run in the table above, and the cleaned-data runs | Cell 15.6: `convnextRuns` lists each run's settings; put names in `runsToTrain` (section 2), or set `trainAllRuns = True` to train every run of the table |
| Train | Cell 16.7 |
| Evaluation | Cell 17.2; cell 17.5 ranks every trained model on one view (`rankingView`, `rankingMetric`) |
| Ensembles, horizontal-flip TTA | Section 18 (`ensembleRuns`, `ensembleCombinations`, `useFlip`) |
| Weight soup, knowledge distillation | Section 19 (`runWeightSoup`, `runDistillation`; off by default) |
| 5-fold cross-validation of one recipe (`cvRecipe`, `cvData`); folds keep groups and near-duplicate clusters together and keep the last epoch (`cvKeepEpoch = "last"`). Default: `cvData = "cleaned_plus_external"` (`cvName = "cv5_convnext_base_22k_external"`), the cleaned data plus the extra images of section 10a in every training fold, never held out | Section 21: results in `<cvName>_summary.csv`, `<cvName>_fold_scores.csv` and `<cvName>_out_of_fold_predictions.csv` |
| Trained by default (`runsToTrain`) | `convnext_base_22k_v1`, `convnext_base_22k_cap16_v1`, `convnext_base_22k_cleandata_v2` and `convnext_base_22k_cleandata_noyt_v2` (the two v2 runs: the current cleaning plus the checked extra images). `convnext_base_22k_cleandata_v1` was trained before the section 10.9 cleaning fixes and is out of date |
| Not run yet | `convnextv2_base_22k_v1`, `*_noyt_v1`, `convnext_small_22k_*` in cell 15.6; folds 3 and 4 of the cross-validation in section 21 |

- **Environment used:** Windows, RTX 4050 Laptop 6 GB, Python 3.14.7, torch 2.11.0+cu128, timm 1.0.31 (earlier runs);
  an Apple-silicon MacBook Air with MPS for the v2 runs and the cross-validation.
- **Time:** about 10 to 14 minutes per Base epoch on the RTX 4050; about 24 to 30 minutes on the MacBook Air.

### Cross-validation with the extra images

- **Choices:** `cvData = "plus_external"` (original data) or `"cleaned_plus_external"` (cleaned data) add the extra
  images of section 10a to every training fold. They are never held out, so the scores are still on Derm1M images only.
- **Needs:** `useExternalImages = True` and sections 3a–3e and 10a run first; otherwise the folds stop with "No extra images".
- **Extra leak check (cell 21.2):** section 10a only compares the extra images with the validation images, but in
  cross-validation every Derm1M image is held out once. So cell 21.2 compares every extra image with every Derm1M image
  (the Swin-T features saved by section 10a) and stops if one is the same image or lesion (cosine similarity
  ≥ `duplicateSimilarity`, 0.93). It also stops if those saved features are out of date (run section 10a again).
- **New name:** the fold assignment is saved under `cvName`, so a different `cvData` needs a different `cvName`.

---

## 7. Limitations

- **No independent test:** scores are on internal validation that also selected the model; the cross-validation
  scores the recipe, not the backend's two models.
- **YouTube frames:** the backend pair is weaker on them than the earlier pair (0.358 against 0.468 accuracy).
- **Noisy labels:** they come from Derm1M captions, mostly wrong in YouTube frames; no clinician has reviewed them.
- **No "not sure" answer:** the model always picks one of the 20 classes, even for a photo that is not skin or shows
  another disease. A rejection threshold has not been tested.
- **Not a medical device:** a research model. Derm1M is CC BY-NC 4.0 (non-commercial use only).
