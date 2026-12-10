# 🔎 Data and training review: 25 October 2026

The full dataset is now extracted; the current cleaning and colour results are in the
[26 October full-data audit](color_cleaning_report.md). The missing-file findings below describe the earlier
partial-data run.

---

## 1.  📉 What the supplied results show

- **Screenshot run:** over six epochs, training loss falls 4.6511 → 3.0246 and validation macro F1 rises
  0.0336 → 0.1169.
  - The model is learning, but performance across classes is still weak.
  - The output had no training accuracy, validation loss or per-class prediction counts, so accuracy alone cannot
    explain the problem.
  - The palette/transparency warning is an image-conversion problem, not proof that the network failed.

- **Local saved run:** different from the screenshot. Its image-check reports:

| Local evidence | Value |
| --- | ---: |
| Readable training candidates in the old scope | 4,000 |
| Missing training candidates in the old scope | 186,456 |
| Readable official held-out images | 0 of 9,806 |
| Classes surviving the old local image/support checks | 3 |
| Training images after the old fast cap | 150 |
| Per-epoch validation images | 30 |

- **Only Reddit and Twitter images** are available locally, so the local results cannot show what happened in the
  Colab run.
- **Old bug:** the code counted missing files but did not enforce `REQUIRE_ALL_IMAGES`, so incomplete data reached
  training. The new per-class coverage guard rejects this partial download, as intended.

### ⚠️ A label conflict

- `twitter/554_0.png` is labelled `psoriasis`, but the image contains the text "Dermatomyositis" and its caption lists
  differential diagnoses. This shows ambiguity; the review does not assign a new diagnosis.
- **New caption screen:** flags explicit uncertain/differential wording, excludes those candidates, and keeps them in a
  review report. It flags 9,455 rows across the cached raw CSV (including rows outside the selected task).
- **Limit:** the heuristic can also exclude valid examples, and it does not replace a qualified label review.

---

## 2.  🔄 Decisions changed

| Previous choice | Revised choice | Reason |
| --- | --- | --- |
| Hundreds of labels with up to 50 training images each | User-approved 20-label experiment, up to 300 images per class | More examples per decision while keeping epochs small |
| Ten validation images per class | Up to 50, with minimum support checks | Less sensitive to a handful of examples |
| Let available files decide which classes survive | Require the explicit 20 labels and 95 % image coverage per class | Missing downloads must not silently redefine the task |
| Drop every copy of a duplicate | Keep one same-label copy; reject conflicts and official copies | Keep useful unique examples |
| File-byte hashes only | File and decoded-pixel hashes | Catch identical pixels with different file metadata |
| Crop images for training/evaluation | Resize with padding | Keep content near the image edges |
| Unfreeze the whole network after two epochs | Unfreeze the final block and classifier | Less change to pretrained features on a small dataset |
| Judge training by loss/accuracy/F1 alone | Add validation loss, training accuracy, class coverage, errors and timing | Tell overfitting, collapse and speed problems apart |

- **The old 50-image cap:** a speed-oriented smoke-test setting, too aggressive as a default for judging performance
  across hundreds of classes.
- **Different task:** a higher score on 20 classes does not prove improvement on the original task.
- **The 20 names:** visible in the notebook, with dataset spelling. No synonyms, parent/child diagnoses or uncertain
  strings are silently merged.
- **Cellulitis instead of seborrheic dermatitis:** the first candidate failed the metadata support criteria and was
  replaced before training. The choice used support counts, not validation performance.

---

## 3.  ✅ What was checked

Using the cached repository CSVs, after label selection and official-group exclusion:

- **Labels:** all 20 requested labels pass the metadata support criteria.
- **Candidates:** 46,651 before image quality/duplicate checks.
- **Group split:** 37,321 training and 9,330 internal validation candidates.
- **Sampling:** 6,000 training and 1,000 per-epoch validation rows.

⚠️ **Note:** these are **metadata-only counts**. Readable-image and pixel-duplicate checks may lower them; the notebook
rechecks every class before training.

- **Regression checks:** 16 pass.
- **Small generated-image run:** completed the colour/texture baseline, head warmup, final-block fine-tuning, checkpoint
  reload, full validation report and official prediction path, with the cached pretrained ResNet-18 weights.
  Synthetic scores are not presented as dermatology performance.
- **Incomplete-data rejection:** tested against the real local file paths.

---

## 4.  🧪 Feature engineering and open decisions

- **12-feature colour/texture classifier:** a simple comparison on the same rows as the CNN.
  - Measures whether global RGB/brightness/saturation/edge statistics are useful in this dataset.
  - Does **not** prove they should be added to the network: ResNet already learns visual features.
  - Evaluate this baseline before adding another branch or a larger backbone.
- **Still needed for evidence of better accuracy:** a fresh Colab run with the complete archives.
  - Inspect the training montage and error report for wrong labels, non-photo content and source artefacts.
  - Grouping is a leakage precaution, not a patient-independence guarantee.
  - The official CSV has no diagnosis targets, so a truly independent score needs a suitable labelled evaluation set.

---

## 5.  📚 References

- [Derm1M dataset card](https://huggingface.co/datasets/redlessone/Derm1M)
- [PyTorch transfer learning](https://docs.pytorch.org/tutorials/beginner/transfer_learning_tutorial.html)
- [PyTorch automatic mixed precision](https://docs.pytorch.org/docs/stable/amp.html)
- [Pillow image operations](https://pillow.readthedocs.io/en/stable/reference/ImageOps.html)
- [Scikit-learn logistic regression](https://scikit-learn.org/stable/modules/generated/sklearn.linear_model.LogisticRegression.html)
