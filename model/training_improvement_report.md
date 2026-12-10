# 📈 Dataset coverage and next training experiment: 26 October 2026

---

## 1.  🔢 What "one million" means

- **Dataset card:** [Derm1M](https://huggingface.co/datasets/redlessone/Derm1M) reports 1,029,761 image–text
  **pairs** from 403,563 unique images. Pairs and independent photographs are different units.
- **Downloaded v2 manifests:** 413,210 training rows and 9,806 official held-out rows, matching the 423,016 files in
  the local audit.
- **Counts below:** from the actual files, not an assumed million-image inventory (the card and the local release
  differ).
- **Audit reuse:** this task reran preparation, reusing audit entries only where file size, modification time and
  colour-policy version still match. No manifest image was missing.

---

## 2.  📊 How much data can this classifier use?

| Stage | Images |
| --- | ---: |
| Downloaded training manifest | 413,210 |
| Clear single-label candidates after caption screening | 264,453 |
| Candidates after separating groups related to official inputs | 186,665 |
| Structurally cleaned single-label pool | 183,665 |
| Cleaned images matching the agreed 20 diagnoses | 45,972 |
| Training partition | 36,777 |
| Internal validation partition | 9,195 |

- **The rest is not extra data for the same 20 outputs:** other diagnoses, ambiguous/multiple targets, repeated
  content, and groups reserved to prevent leakage.
- **Broadening the list or merging label names** changes the task and needs a reviewed label mapping.
- Existing cleaning rules and all source files are unchanged.

---

## 3.  🔄 Applied changes

The notebook now defaults to a separate `student_v5_rotating_20` experiment.

- **Rotating fast mode:** up to 300 images per diagnosis per epoch, cycling through a reproducible queue instead of
  repeating one fixed subset.
  - Each class's queue starts with one image per group, then second images, and so on; it wraps when exhausted.
  - No image appears twice within an epoch; smaller classes repeat across epochs sooner.
  - ⚠️ Not guaranteed: independent images within a batch; near-duplicate video frames may remain.
- **Unchanged:** fixed validation, class list, split seed, image transforms, ResNet-18, batch size 32, learning rates,
  dropout, weight decay.
- **New records:**
  - `train_full.csv`: the whole training partition;
  - `train.csv`: the first sample;
  - `epoch_manifests/`: each selected epoch;
  - `training_coverage.csv`: exposure from completed epochs;
  - `validation_by_source_and_class.csv`: diagnosis recall and support per source (source accuracy alone misleads when
    class mixes differ).
- **Off by default while experimenting:** the feature baseline (uses first-epoch rows) and official predictions.
- **Switches:** `FAST_MODE=False` trains on the whole partition each epoch; `ROTATE_TRAINING_IMAGES=False` restores
  fixed-subset fast training. Use a different output folder per experiment. Early stopping stays on.

---

## 4.  📐 Verified coverage, not measured accuracy

The real training manifests were simulated through the sampling code:

| Completed epochs, if reached | Distinct training images | Pool coverage |
| --- | ---: | ---: |
| 1 | 6,000 | 16.3% |
| 5 | 21,722 | 59.1% |
| 10 | 28,586 | 77.7% |
| 15 | 33,123 | 90.1% |
| 20 | 35,116 | 95.5% |
| 26 | 36,777 | 100% |

- **Planned exposure only:** not completed epochs, and not a reason to ignore early stopping. The epoch ceiling stays 20.
- **Runtime:** the same number of images per epoch as the earlier fast run, but it must be measured on the device.

### 🔍 The v4 runs so far

- **Newer full-data run (v4 folder):** at inspection, epoch 11, full-validation accuracy 0.5052, macro F1 0.4200; best
  macro F1 0.4207 at epoch 9.
- **Earlier fast run:** accuracy 0.3570, macro F1 0.3189.
- ⚠️ **Not proof of the cause:** full mode also changes class proportions, loss weights, optimizer steps per epoch and
  checkpoint selection.
- The running job was not interrupted or overwritten.

---

## 5.  🖼️ Content quality findings

- **16-image montage:** four diagnoses and four source types; different framing, resolution, backgrounds, watermarks,
  dermoscopic vs ordinary photos. Too small to estimate dataset-wide error rates.
- **Verified mismatch:** `youtube/zuOTr65549g_frame_559_0_0.jpg` shows feet/ankles, but its caption describes a face and
  left cheek; the label is acne.
  - An image–caption alignment problem, not a replacement diagnosis.
  - Flagged for review, not relabelled. Captions stay out of model inputs.
- **Review queue:** up to three distinct groups per diagnosis/source, plus the verified mismatch. Review it before
  correcting labels or excluding whole sources.
- **Images ≠ cases:** the largest psoriasis training group has 314 images.

---

## 6.  💾 Artifacts

All under `dataset/processed/student_v5_rotating_20/`:

- `planned_training_coverage.csv`: the 26-epoch sampling simulation.
- `training_pool_support.csv`: image/group counts and coverage horizon per class.
- `training_pool_by_source_and_class.csv`: training source mix per diagnosis.
- `training_label_review.csv`: stratified review queue with blank annotation fields.
- `training_content_review.png` and `.csv`: the inspected montage and exact filenames.
- `verified_content_issues.csv`: the documented image/caption mismatch.
- `previous_validation_by_source_and_class.csv`: breakdown of the last available validation predictions; not a result
  for the new model.

---

## 7.  ✅ Validation and how to run

- **25 regression tests passed.**
- **Real-data checks:** unchanged full validation and official manifests; the same deterministic first-epoch samples;
  no training/validation group or pixel-hash overlap across all 26 sampled epochs.
- **Three-epoch test on real images:** exercised rotation, warmup, fine-tuning, coverage logs, best-checkpoint reload
  and source/class reports. Outputs discarded: a code check, not an accuracy estimate.

**To run:** open `testing_2.ipynb`, restart the kernel and run from the first cell. No extra download is needed. If a
full-data run is still active, let it finish and save first.

⚠️ **Note:** the rotating model has not finished a full training run yet, so no accuracy gain is claimed.
