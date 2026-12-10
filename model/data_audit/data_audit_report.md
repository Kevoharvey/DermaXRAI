# Data audit of the 20-class Derm1M split: 28 November 2026

An audit of the exact training/validation split every ConvNeXt and Swin run uses (`mainmodel.ipynb` sections 1–9,
seed 42: 36,777 training and 9,195 validation images).

- **The question:** how much of the remaining error comes from the data rather than the model?

---

## 1. Summary

| # | Finding | Size | Effect |
|---|---|---:|---|
| 1 | YouTube "psoriasis" frames whose caption is a generic template that never names psoriasis. Checked by eye, almost all are something else: moles, melanoma, teeth, whiteboards, a mite | 4,033 train + 1,077 val | **52 % of psoriasis training images and 56 % of psoriasis validation images are random labels** |
| 2 | Validation images that are the same image or lesion as a training image in a different group (mostly ISIC dermoscopy, DermNet) | 485 val | Inflates the measured score by about +0.01 macro F1 |
| 3 | The same image or lesion with two different labels | 904 rows (102 melanoma/nevus clusters) | Teaches contradictory labels on the hardest class pair |
| 4 | Validation SCC is mostly one video: 309 of its 381 images are near-duplicate crops of one dermoscopy lecture | 1 group | **The reported SCC F1 is not meaningful. Swin: 0.455 reported, 0.275 on the clean view** |
| 5 | Image source predicts the class: psoriasis is 70 % YouTube; seborrheic keratosis is 96 % public dermoscopy datasets | — | Shortcut risk for phone photos in the app |
| 6 | Images dropped only because their label is a subtype, e.g. `psoriasis, pustular psoriasis` or `rhinophyma` | 2,061 kept (narrow list) | Rosacea +0.10 F1, psoriasis +0.03, acne +0.01 on the probe |
| 7 | Labels that both an out-of-fold probe and neighbours from other groups strongly reject | 946 (724 train) | About half are clearly wrong when checked by eye |

- **The validation number is wrong in both directions:** about 1,100 junk labels push it down; about 500 leaked images
  push it up.
- **Largest defect:** finding 1. It also teaches the model "YouTube frame ⇒ psoriasis".
- **Where the fixes are:** section 10 of `mainmodel.ipynb`; the run `convnext_base_22k_cleandata_v1` (table in cell
  15.6) trains ConvNeXt-Base on the result.

**Note:** at the time of the audit the ConvNeXt retraining had **not been run** (no GPU here). The gains below come
from a cheap proxy and from re-scoring an existing model's predictions.

---

## 2. How the audit was done

1. **Rebuilt the split** from the raw CSVs with the notebook's own cells (same 36,777 / 9,195 rows).
2. **Checked captions against labels** for every image, and found captions reused as templates across many videos.
3. **Extracted frozen ImageNet Swin-T features** for all 48,098 images (split plus subtype candidates), then:
   - **near-duplicates:** cosine similarity ≥ 0.93, joined into clusters. The threshold was chosen by looking at pairs
     in each similarity band: at 0.93 and above pairs are the same image or lesion; at 0.90 they are only similar
     dermoscopy images;
   - **label check:** out-of-fold (group 5-fold) probabilities from an MLP probe, plus a vote from the 15 nearest
     neighbours **in other groups**.
4. **Tested each fix** by training the probe on the changed training rows and scoring it on fixed validation views
   (3 to 5 seeds each).
5. **Looked at image montages** for every flag type (in `figures/`).

- **Code:** section 10 of `mainmodel.ipynb` computes every flag (`reuseAuditFlags = False` recomputes them); with
  `runAuditAblation = True` section 10b also runs the probe test.
- **Per-image results:** `image_flags.csv` (12,263 flagged rows, written by the notebook; images with no flag are not
  listed).

---

## 3. Findings in detail

### 3.1 Generic-caption YouTube frames labelled psoriasis

- **What:** 5,100 frames share captions such as *"This image shows a close-up view of a skin disease characterized by
  red, inflamed patches … overproduction of skin cells …"*, reused across more than 2,000 videos. The Derm1M labeller
  apparently mapped "overproduction of skin cells" to psoriasis.
- **Checked by eye:** of 36 frames from different videos, at most 2 or 3 could be psoriasis; the rest are moles,
  melanoma, teeth, slides and similar (`figures/generic_caption_psoriasis_frames.jpg`).
- **Model on them:** the fine-tuned Swin-T predicts psoriasis for only 34 %; macro F1 on these frames is 0.025.
- **Even named-psoriasis YouTube frames** are mostly other lesions: about 4 of 18 sampled looked like psoriasis.
  YouTube labels describe the video's topic, not the frame.
- **Same artefact, already excluded:** the two biggest raw labels, `allergic contact dermatitis` (47,510, all YouTube)
  and `irritated seborrheic keratosis (from "sk/isk")` (15,906). Never add them back.

### 3.2 Train/validation leakage across groups

- **Why grouping misses it:** grouping by video, article or post does not catch the same image reused elsewhere, nor
  ISIC's several images of one lesion under different IDs.
- **Size:** 485 validation images have a training twin (359 from `public`).
- **Effect:** removing them lowers the Swin-T score, so they were inflating it (section 4).

### 3.3 Conflicting duplicates

- **Clusters:** 2,767 near-duplicate clusters; 904 rows sit in clusters with more than one label.
- **Most common pairs:** melanoma/nevus (102 clusters), eczema/psoriasis (30), BCC/SCC (8).
- Melanoma vs nevus is also the model's most costly confusion.

### 3.4 Validation depends on a few groups

| Class (val) | Images | Groups | Effective groups* | Share of top 5 groups |
|---|---:|---:|---:|---:|
| squamous cell carcinoma | 381 | 70 | **1.5** | 83% |
| rosacea | 111 | 64 | 24 | 36% |
| scabies | 163 | 66 | 33 | 29% |
| pityriasis rosea | 104 | 60 | 35 | 28% |
| impetigo | 144 | 84 | 40 | 26% |

\*1 / Σ(group share)²: the number of equal-sized groups that would give the same concentration.

- **SCC:** one near-duplicate dermoscopy video (`youtube:1O4E-aTIIiY`, `figures/scc_validation_video.jpg`) decides its
  score.
- **Fix:** score at most 5 images per group (the "clean, max 5 per group" view).

### 3.5 Source shortcuts

| Class | YouTube | Public datasets | Other |
|---|---:|---:|---:|
| psoriasis | 70% | 2% | 28% |
| seborrheic keratoses | 1% | 96% | 3% |
| molluscum contagiosum | 2% | 72% | 26% |
| nevus | 8% | 66% | 26% |

- **Risk:** the model can score well by recognising the **source** (video compression, dermoscopy circle, DermNet
  watermark). App users send phone photos, which look like none of these.
- Finding 1 makes this worse for psoriasis.
- **Advice:** report scores per source, and build a small test set of real phone photos.

### 3.6 Synonym and subtype labels

- **What:** `clean_label` drops every label string with a comma. 11,529 raw rows carry exactly one of the 20 classes
  plus subtype or parent terms (`melanocytic nevus, nevus` 1,722; `psoriasis, pustular psoriasis` 256;
  `eczema, hand eczema` 293 …).
- **Probe test per class:**
  - **Helps:** rosacea (rhinophyma, +0.10), psoriasis (+0.03), vitiligo, acne, herpes zoster.
  - **Hurts:** melanoma (−0.06, from the extra nevus subtypes), folliculitis (−0.05, pityrosporum folliculitis looks
    different), SCC (Bowen's disease).
- **So:** section 10 recovers only the eczema, psoriasis, acne and rosacea subtypes: 2,061 images.

### 3.7 Probably wrong labels

- **Rule (`likely_wrong_label`):** the out-of-fold probe gives the label under 3 %, and no cross-group neighbour shares
  it: 946 images.
- **Checked by eye (30 sampled):** about half clearly wrong: a mole labelled psoriasis, a doctor's portrait labelled
  BCC, a tongue labelled nevus, a melanoma labelled eczema, a psoriasis plaque labelled melanoma
  (`figures/likely_wrong_label_sample.jpg`). The rest were ambiguous.
- **Dropped from training only.** Not removed from validation, because that would score the model with its own
  judgement.
- This list is the right starting point for a clinician review.

---

## 4. Measured effects

### 4.1 The existing fine-tuned Swin-T, re-scored on cleaner views (no retraining)

| Validation view | Images | Accuracy | Macro F1 |
|---|---:|---:|---:|
| Original (as reported) | 9,195 | 0.508 | 0.449 |
| Without YouTube | 6,560 | 0.567 | 0.486 |
| YouTube only | 2,635 | 0.360 | 0.219 |
| Clean (no generic frames, leaks, conflicts or duplicates) | 7,007 | 0.519 | 0.457 |
| Clean, at most 5 images per group (**the number to quote**) | 6,467 | 0.532 | 0.462 |

- Removing only the generic-caption frames raises macro F1 to 0.470; then removing the leaked copies lowers it by about
  0.01, which shows they were inflating the score.
- **ConvNeXt:** its prediction files were not in this checkout. Section 17.2 prints the same views for any ConvNeXt run
  whose model file or `_validation_probabilities.npy` is next to the notebook; section 10b does the same for any saved
  `_validation_predictions.csv` (`rescoreRuns`).

### 4.2 Probe test of the training fixes

Frozen ImageNet Swin-T features + MLP, mean of 3 seeds (section 10b with `runAuditAblation = True`):

| Training data | Images | Macro F1, original val | Macro F1, clean val | Macro F1, clean scored |
|---|---:|---:|---:|---:|
| A. Original | 36,777 | 0.404 | 0.392 | 0.399 |
| B. − generic-caption frames | 32,744 | 0.387 | 0.393 | 0.399 |
| C. B + subtype rows | 34,849 | 0.380 | 0.384 | 0.389 |
| D. C − leaked copies and conflicts | 33,651 | 0.371 | 0.391 | 0.397 |
| **E. D − likely wrong labels (section 10 defaults)** | 32,966 | 0.381 | **0.398** | **0.404** |
| F. E + weights 1/sqrt(group size) | 32,966 | 0.378 | 0.398 | 0.405 |

- **On the clean views:** the defaults gain about +0.005 macro F1 (seed std about 0.004).
- **On the original validation set:** they lose about 0.02, because that set rewards predicting the junk "psoriasis"
  frames as psoriasis.
- **A lower bound:** a frozen probe barely memorises noise; full fine-tuning of an 88M-parameter model does, so
  cleaning usually matters more there.
- **Removing near-duplicates did not help** the probe (−0.004 to −0.01), matching the earlier "16 frames per video" run,
  so `collapseDuplicates` is off by default.
- **Group weights:** +0.006 in one probe run and +0.001 in another, so they are not included.

---

## 5. How to use it (GPU machine)

1. Run sections 1–11 of `mainmodel.ipynb` (section 10 prints what was removed and added).
2. Train `convnext_base_22k_cleandata_v1` with the ConvNeXt cells (put it in `runsToTrain`). It caches the recovered
   images once, trains, and prints every validation view next to `convnext_base_22k_v1`.
3. Part 2 (Swin/ResNet) uses the cleaned data when `useCleanedData = True`.

- **Quote "clean, max 5 per group"** from now on. Keep "original validation" only to compare with older runs.
- **Epoch choice:** the cleaned run picks its best epoch on clean validation, so junk labels no longer pick the model.
- **One switch per fix** at the top of section 10, so each can be tested on its own.

---

## 6. Recommended next steps (most valuable first)

1. **Train `convnext_base_22k_cleandata_v1`.** If it beats `convnext_base_22k_v1` on the clean scored view, retrain the
   cap16 partner on the same data and rebuild the ensemble.
2. **Clinician review** of the `likely_wrong_label` rows and a sample of YouTube frames per class. YouTube is 26 % of
   the data, and its labels describe the video topic, not the frame.
3. **A test set never used to pick a model:** real phone photos if possible, otherwise a held-out set of whole sources.
   Today's validation set also chose the epoch and the ensemble.
4. **More independent SCC, rosacea, scabies, pityriasis rosea and impetigo cases.** Their validation sets have 24 to 40
   effective groups, so their F1 moves ±0.05 between runs from sampling alone.

---

## 7. Limitations

- **ImageNet features, not dermatology features,** drive near-duplicate detection and the label-noise probe.
  Thresholds were set by looking at image pairs, not against a labelled ground truth.
- **Non-clinician checks:** the visual checks are evidence, not diagnoses.
- **No ConvNeXt retraining** was done for this audit; the gain from cleaned data was still a hypothesis.
- **Slightly different splits:** `image_flags.csv` lists files from this split; rows from a slightly different split
  (the ConvNeXt docs mention 36,677 / 9,169) that are not listed simply get no flag.
