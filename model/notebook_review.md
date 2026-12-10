# Full notebook review: 27 October 2026

Reviewed all 45 cells of `testing_2.ipynb`, the saved settings and histories, the real training/validation manifests
and the whole execution path.

- **Verdict:** the model is learning; nothing suggests ResNet-18 or the loss function is fundamentally broken.
- **Fixed:** several verified training-control and reporting problems (below).

---

## 1. Findings and fixes

### 1.1 Early stopping could stop before the lower learning rate was tried

- **Problem:** `PATIENCE=3` with scheduler patience 2. PyTorch lowers the rate only after the bad epochs **exceed** its
  patience, so the third non-improving epoch lowered the rate and stopped training at the same time. The model never
  trained at the lower rate.
- **Evidence:** reproduced with a real optimizer and scheduler, not just inferred from the parameter names.
- **Fix:**
  - `LR_PATIENCE=1`: the rate drops after two non-improving epochs, leaving one epoch before early stopping at three.
  - A configuration check requires `PATIENCE >= LR_PATIENCE + 2`.
  - Scheduler and early stopping use the same absolute macro-F1 improvement threshold.
  - The best checkpoint still uses the highest macro F1, including smaller improvements.
  - The learning rates used each epoch are recorded in the history.

Reference: [PyTorch scheduler semantics](https://docs.pytorch.org/docs/2.14/generated/torch.optim.lr_scheduler.ReduceLROnPlateau.html).

### 1.2 Rerunning cells could mix old model state with a fresh epoch counter

- **Problem:** model/optimizer set-up and the training loop were separate cells. Rerunning only training reset the
  history and epoch counter but kept the trained weights and optimizer state. The fixed output folder also let new
  manifests and histories overwrite earlier runs, and old final reports could sit beside a new run.
- **Fix:**
  - Training creates a fresh model and optimizer together.
  - Each run of the settings cell creates a new timestamped output folder.
  - A marker blocks a second start in the same folder.
  - Manifest hashes and configuration checks catch changes to rows, class order or sampling settings after splitting.
  - Each dataset keeps its own copy of the class mapping instead of reading a changeable notebook global.
- **Fresh experiment:** restart the kernel and run all cells in order (this is not resume-training).
- **Prediction only:** pick a model with `CHECKPOINT_TO_LOAD` and set `RUN_TRAINING=False`.

### 1.3 Silent validation looked like a stall

- **Problem:** in full mode, 36,777 images at batch size 32 = 1,150 training batches (the last has 9 images); validation
  then runs 9,195 images in 288 batches, with no progress bar.
- **Fix:** both phases show batch-labelled progress, and the notebook prints image and batch counts.
- **Settings:** `FAST_MODE=False` still means full training. `ROTATE_TRAINING_IMAGES` only matters in fast mode, and
  the settings cell now says so.

### 1.4 Regularization settings were scattered and not fully recorded

- **Problem:** dropout was hard-coded in model creation, and weight decay was repeated in two optimizer definitions.
  Changing only the warmup optimizer silently lost the change when fine-tuning began. These values and the scheduler
  settings were missing from the saved experiment settings.
- **Fix:** both optimizers share `WEIGHT_DECAY`; dropout, all three learning rates, warmup, stopping settings, class
  weights and the PyTorch version are recorded.
- **New defaults:** weight decay **0.001** (was 0.0001, the previously proposed experiment), dropout **0.25**.

**Note:** the new weight decay is a hypothesis to test, not a proven fix. Compare it with earlier runs using the same
data mode and the full validation report. The scheduling fixes also change the comparison, so it does not isolate
weight decay alone.

Reference: [PyTorch AdamW](https://docs.pytorch.org/docs/2.14/generated/torch.optim.AdamW.html).

### 1.5 The confusion-matrix plot hid five diagnoses

- **Problem:** the exported matrix had all 20 classes, but the plot showed only the 15 most common, so errors involving
  the other five could be missed.
- **Fix:** the plot includes and saves all 20 classes; validation loss is added to the learning curves; accuracy is saved
  in a separate summary instead of a misleading classification-report row (accuracy repeated under support).

### 1.6 Official predictions were slow

- **Problem:** one forward pass per image.
- **Fix:** predicts in batches and writes results back by original row position. Missing images keep a status and an
  empty prediction; output order is checked. Tests cover missing rows and the checkpoint's class order.

---

## 2. What checked out

- **Split:** 36,777 training and 9,195 validation images across 20 classes; rebuilding with the notebook gives
  identical manifests.
- **No overlap:** no training/validation source-case groups or exact canonical-pixel hashes overlap; no duplicate
  canonical-pixel hashes inside training.
- **Labels and loss:** label indices match output columns; raw logits feed cross-entropy (no wrong softmax before the
  loss).
- **Fine-tuning:** the classifier warms up first; then only the last feature block and classifier get gradients.
  Batch-normalization running statistics stay frozen.
- **Validation:** evaluation mode, no gradients, no training augmentation. The best saved weights are restored for the
  final report.
- **Image loading:** orientation, valid ICC colour conversion and transparency handled correctly. Feature scaling is
  fitted on training only.
- **No leaks through metadata:** captions and source metadata are not model inputs. The official CSV has no diagnosis
  targets, so no official-test accuracy is claimed.

---

## 3. Remaining data and evaluation limits

- **Overfitting:** the latest full-data history (v4 folder) reaches 84.2 % augmented training accuracy vs 50.5 %
  validation accuracy by epoch 12 (macro F1 0.4225). Validation loss rose from about 1.71 at epoch 5 to 2.20 at
  epoch 12: increasingly confident validation errors. This does not pin down one cause, or show that a larger network
  would help.
- **Imbalance:** 415 to 7,661 training images per class. Inverse-square-root loss weights help, but equal performance
  across diagnoses is not guaranteed.
- **Video frames:** less independent information than the same number of unrelated cases.
- **Grouping is a proxy:** not proof of patient independence; exact hashes miss recompressed or cropped near-duplicates.
- **Label correctness:** structural cleaning does not prove it. The image of feet/ankles whose caption describes a
  face/cheek stays flagged in `student_v5_rotating_20/verified_content_issues.csv` and the review queue; no replacement
  diagnosis was invented. The review did not medically check every image or estimate the dataset-wide error rate.
- **Internal validation:** the final report includes the examples that picked the checkpoint, so it is not an
  independent test.
- **Fast vs full mode:** they use different per-epoch validation samples; compare their final full-validation reports,
  not single-epoch accuracy.

---

## 4. Verification completed

- **11 regression tests passed:** scheduler timing, both optimizers, batch counts, gradients/frozen layers, stable class
  mapping, unweighted validation, sample rotation, colour conversion, checkpoint protection on accidental reruns,
  batched prediction row/class alignment.
- **Full data preparation rerun** on the real cached manifests and images. Unchanged colour-audit records were reused;
  stale ones could be reinspected. Full training, validation and official manifests matched the existing run. Evidence:
  `dataset/reviews/2026-10-27/verification_summary.json`.
- **Tiny real-image run of every model-stage cell:** feature baseline, preview, three training epochs through both
  phases, rotating coverage, best-checkpoint reload, full report, official predictions, single-image prediction.
  Temporary outputs were discarded. CPU only; CUDA/MPS speed was not measured. No full new accuracy experiment was run.
- **Saved:** the executed notebook from before editing, at `dataset/reviews/2026-10-27/testing_2_before_review.ipynb`.
- **New outputs:** `dataset/processed/student_v6_reviewed_20/<timestamp>/`. The edited notebook's old outputs were
  cleared so they cannot be mistaken for results of the corrected code.
