# Data audit of the 20-class Derm1M split — 28 November 2026

Audit of the exact training/validation split used by every ConvNeXt and Swin run (`mainmodel.ipynb` sections 1 to 9, seed 42: 36,777 training and 9,195 validation images). The question was how much of the remaining error comes from the data rather than the model.

## Summary

| # | Finding | Size | Effect |
|---|---|---:|---|
| 1 | YouTube "psoriasis" frames whose caption is a generic template that never names psoriasis. When checked by eye they are almost all something else: moles, melanoma, teeth, whiteboards, a mite | 4,033 train + 1,077 val | **52% of psoriasis training images and 56% of psoriasis validation images are random labels** |
| 2 | Validation images that are the same image or lesion as a training image, but in a different group (mostly ISIC dermoscopy, DermNet) | 485 val | Inflates the measured score by about +0.01 macro F1 |
| 3 | The same image or lesion appears with two different labels | 904 rows (102 melanoma/nevus clusters) | Teaches contradictory labels on the hardest class pair |
| 4 | Validation SCC is mostly one video: 309 of its 381 images are near-duplicate crops of one dermoscopy lecture | 1 group | **The reported SCC F1 is not meaningful. Swin: 0.455 reported, 0.275 on the clean view** |
| 5 | Image source predicts the class: psoriasis is 70% YouTube; seborrheic keratosis is 96% public dermoscopy datasets | — | Shortcut risk for phone photos in the app |
| 6 | Images dropped only because their label is a subtype, e.g. `psoriasis, pustular psoriasis` or `rhinophyma` | 2,061 kept (narrow list) | Rosacea +0.10 F1, psoriasis +0.03, acne +0.01 on the probe |
| 7 | Labels that both an out-of-fold probe and neighbours from other groups strongly reject | 946 (724 train) | About half are clearly wrong when checked by eye |

**Bottom line:** the current validation number is wrong in both directions. About 1,100 junk labels push it down, and about 500 leaked images push it up. The single largest data defect is finding 1, which also makes the model learn "YouTube frame ⇒ psoriasis". The audit and all fixes are section 10 of `mainmodel.ipynb`, and the run `convnext_base_22k_cleandata_v1` (section 22) trains ConvNeXt-Base on the result. The ConvNeXt retraining has **not been run** (no GPU here); the gains below come from a cheap proxy and from re-scoring an existing model's predictions.

## How the audit was done

1. Rebuilt the split from the raw CSVs with the notebook's own cells (same 36,777 / 9,195 rows).
2. Checked captions against labels for every image, and found captions that are reused as templates across many videos.
3. Extracted frozen ImageNet Swin-T features for all 48,098 images (split plus subtype candidates), then:
   - found near-duplicates (cosine ≥ 0.93, chosen by looking at pairs in each similarity band: at 0.93 and above, pairs are the same image or lesion; at 0.90 they are only similar dermoscopy images) and joined them into clusters;
   - computed out-of-fold (group 5-fold) probabilities with an MLP probe, and a vote from the 15 nearest neighbours **in other groups**.
4. Tested each fix by training the probe on the changed training rows and scoring it on fixed validation views (3 to 5 seeds each).
5. Looked at image montages for every flag type (in `figures/`).

Code: section 10 of `mainmodel.ipynb` computes every flag (set `reuse_audit_flags = False` to recompute) and, with `run_audit_ablation = True`, the probe test. Per-image results: `image_flags.csv` (12,263 flagged rows, written by the notebook; images with no flag are not listed).

## Findings in detail

### 1. Generic-caption YouTube frames labelled psoriasis

5,100 frames share captions such as *"This image shows a close-up view of a skin disease characterized by red, inflamed patches … overproduction of skin cells …"*. The same text is reused across more than 2,000 videos. The Derm1M labeller apparently mapped "overproduction of skin cells" to psoriasis. Of 36 frames sampled from different videos, at most 2 or 3 could be psoriasis; the rest are moles, melanoma, teeth, slides and similar content (`figures/generic_caption_psoriasis_frames.jpg`). The fine-tuned Swin-T predicts psoriasis for only 34% of them, and on these frames its macro F1 is 0.025.

Even YouTube psoriasis frames whose caption *does* name psoriasis are mostly other lesions: about 4 of 18 sampled looked like psoriasis. YouTube labels describe the video's topic, not the frame. The two biggest raw labels in Derm1M, `allergic contact dermatitis` (47,510, all YouTube) and `irritated seborrheic keratosis (from "sk/isk")` (15,906), are the same kind of artefact. The current pipeline already excludes them; never add them back.

### 2. Train/validation leakage across groups

Grouping by video, article or post does not catch the same image re-used elsewhere. It also misses ISIC, which has several images of one lesion under different IDs. 485 validation images have a training twin (359 from `public`). Removing them lowers the Swin-T score, so they were inflating it (table below).

### 3. Conflicting duplicates

There are 2,767 near-duplicate clusters; 904 rows sit in clusters that carry more than one label. The most common pairs are melanoma/nevus (102 clusters), eczema/psoriasis (30) and BCC/SCC (8). Melanoma versus nevus is also the model's most costly confusion.

### 4. Validation depends on a few groups

| Class (val) | Images | Groups | Effective groups* | Share of top 5 groups |
|---|---:|---:|---:|---:|
| squamous cell carcinoma | 381 | 70 | **1.5** | 83% |
| rosacea | 111 | 64 | 24 | 36% |
| scabies | 163 | 66 | 33 | 29% |
| pityriasis rosea | 104 | 60 | 35 | 28% |
| impetigo | 144 | 84 | 40 | 26% |

\*1 / Σ(group share)², the number of equally sized groups that would give the same concentration.

One near-duplicate dermoscopy video (`youtube:1O4E-aTIIiY`, `figures/scc_validation_video.jpg`) decides the SCC score. The fix scores at most 5 images per group (`clean_validation_scored`).

### 5. Source shortcuts

| Class | YouTube | Public datasets | Other |
|---|---:|---:|---:|
| psoriasis | 70% | 2% | 28% |
| seborrheic keratoses | 1% | 96% | 3% |
| molluscum contagiosum | 2% | 72% | 26% |
| nevus | 8% | 66% | 26% |

The model can score well by recognising the *source* (video compression, dermoscopy circle, DermNet watermark). App users send phone photos, which look like none of these. Finding 1 makes this worse for psoriasis. Report scores per source, and build a small test set of real phone photos.

### 6. Synonym and subtype labels

`clean_label` drops every label string with a comma. 11,529 raw rows carry exactly one of the 20 classes plus subtype or parent terms (`melanocytic nevus, nevus` 1,722; `psoriasis, pustular psoriasis` 256; `eczema, hand eczema` 293 …). A probe test per class found that adding them **helps** rosacea (rhinophyma, +0.10), psoriasis (+0.03), vitiligo, acne and herpes zoster. Adding them **hurts** melanoma (−0.06, from the extra nevus subtypes), folliculitis (−0.05, pityrosporum folliculitis looks different) and SCC (Bowen's disease). So section 10 recovers only the eczema, psoriasis, acne and rosacea subtypes: 2,061 images.

### 7. Probably wrong labels

There are 946 images where the out-of-fold probe gives the given label under 3% and no cross-group neighbour shares it (`likely_wrong_label`). In a sample of 30, about half were clearly wrong: a mole labelled psoriasis, a doctor's portrait labelled BCC, a tongue labelled nevus, a melanoma labelled eczema, a psoriasis plaque labelled melanoma (`figures/likely_wrong_label_sample.jpg`). The rest were ambiguous. These are dropped from training only; they are **not** removed from validation, because that would score the model with its own judgement. This list is the right starting point for a clinician review.

## Measured effects

### The existing fine-tuned Swin-T, re-scored on cleaner validation views (no retraining)

| Validation view | Images | Accuracy | Macro F1 |
|---|---:|---:|---:|
| Original (as reported) | 9,195 | 0.508 | 0.449 |
| Without YouTube | 6,560 | 0.567 | 0.486 |
| YouTube only | 2,635 | 0.360 | 0.219 |
| Clean (no generic frames, leaks, conflicts or duplicates) | 7,007 | 0.519 | 0.457 |
| Clean, at most 5 images per group (**the number to quote**) | 6,467 | 0.532 | 0.462 |

Removing only the generic-caption frames raises macro F1 to 0.470; removing the leaked copies then brings it back down by about 0.01, which shows they were inflating the score.

The ConvNeXt-Base ensemble's prediction files are not in this checkout. Section 24 of the notebook prints the same views for `convnext_base_22k_v1` when its model file or `_validation_probabilities.npy` is next to the notebook; section 10 does the same for any saved `_validation_predictions.csv` (`rescore_runs`).

### Probe test of the training fixes (frozen ImageNet Swin-T features + MLP, mean of 3 seeds, section 10 with `run_audit_ablation = True`)

| Training data | Images | Macro F1, original val | Macro F1, clean val | Macro F1, clean scored |
|---|---:|---:|---:|---:|
| A. Original | 36,777 | 0.404 | 0.392 | 0.399 |
| B. − generic-caption frames | 32,744 | 0.387 | 0.393 | 0.399 |
| C. B + subtype rows | 34,849 | 0.380 | 0.384 | 0.389 |
| D. C − leaked copies and conflicts | 33,651 | 0.371 | 0.391 | 0.397 |
| **E. D − likely wrong labels (section 10 defaults)** | 32,966 | 0.381 | **0.398** | **0.404** |
| F. E + weights 1/sqrt(group size) | 32,966 | 0.378 | 0.398 | 0.405 |

On the clean views the defaults gain about +0.005 macro F1 (seed std about 0.004). On the original validation set they lose about 0.02, because that set rewards predicting the junk "psoriasis" frames as psoriasis. A frozen probe barely memorises noise, so this is a **lower bound**: full fine-tuning of an 88M-parameter model memorises wrong labels, so cleaning usually matters more there. In earlier tests, removing near-duplicates did **not** help the probe (−0.004 to −0.01), matching the earlier "16 frames per video" run, so `collapse_duplicates` is off by default. Group weights gave +0.006 in one probe run and +0.001 in another, so they are not included.

## How to use it (GPU machine)

In `mainmodel.ipynb`: run sections 1 to 11 (section 10 prints what was removed and added), then sections 20 to 22 with
`runs_to_train = ["convnext_base_22k_cleandata_v1"]` (the default). It caches the recovered images once, trains, and prints
every validation view next to `convnext_base_22k_v1`. Part 2 (Swin/ResNet) uses the cleaned data when `use_cleaned_data = True`.

- From now on, quote **"clean, max 5 per group"** as the validation score. Keep "original validation" only to compare with older runs.
- The best epoch is chosen on clean validation, not on the original set, so junk labels no longer pick the model.
- Each fix has a switch at the top of section 10, so it can be tested on its own.

## Recommended next steps (in order of value)

1. Train `convnext_base_22k_cleandata_v1` (section 22). If it beats `convnext_base_22k_v1` on the clean scored view, retrain the cap16 partner on the same data and re-form the ensemble.
2. Have a clinician review `likely_wrong_label` rows and a sample of YouTube frames per class. YouTube is 26% of the data and its labels describe the video topic, not the frame.
3. Build a test set that has never been used to pick a model: real phone photos if possible, otherwise a held-out set of whole sources. Today's validation set also selected the epoch and the ensemble.
4. Add more independent SCC, rosacea, scabies, pityriasis rosea and impetigo cases. Their validation sets have 24 to 40 effective groups, so their F1 moves ±0.05 between runs from sampling alone.

## Limitations

- Near-duplicate detection and the label-noise probe use ImageNet features, not dermatology features. Thresholds were set by looking at image pairs, not against a labelled ground truth.
- Visual checks were done by a non-clinician and are evidence, not diagnoses.
- No ConvNeXt retraining was done; the gain from training on the cleaned data is still a hypothesis.
- `image_flags.csv` lists files from this split; rows from a slightly different split (the ConvNeXt docs mention 36,677 / 9,169) that are not listed simply get no flag.
