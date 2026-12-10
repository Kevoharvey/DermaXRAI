# Simple Derm1M notebook

Describes the old `testing_2.ipynb`, which was run from top to bottom. All processing, training and prediction code
was inside it: direct filenames, basic pandas, scikit-learn, and PyTorch for ResNet18.

**Note:** that notebook has been removed. The current pipeline is [`mainmodel.ipynb`](mainmodel.ipynb).

---

## 1. Inputs

CSV files beside the notebook:

- `Derm1M_v2_pretrain.csv`
- `Derm1M_v2_validation.csv`
- `image_color_audit.csv` (from the completed image audit)

- **Images:** the extracted image folders also sit beside the notebook. Locally they are links to the existing data;
  nothing was copied or changed. On Colab, arrange the inputs the same way.
- **No downloads:** no Hugging Face login or download runs inside the notebook.

---

## 2. Steps

1. Read the CSVs.
2. Clean the labels.
3. Group related pictures.
4. Check the images.
5. Select the 20 diagnoses.
6. Split by group.
7. Prepare the images.
8. Train.
9. Evaluate.

- **Kept simple:** no JSON reports, environment variables, automatic project-folder searches, or external Python
  helpers.

---

## 3. Main settings

```python
run_name = "simple_run_1"
fast_mode = False
images_per_class = 300
reuse_image_checks = True
batch_size = 32
number_of_epochs = 20
dropout_rate = 0.25
weight_decay = 0.001
```

- **Full mode:** the 36,777 training images of the 20 diagnoses: 1,150 batches of 32.
- **Fast mode:** up to 300 images per class per epoch (at most 6,000 images, 188 batches); a fixed validation sample.
  Small classes repeat sooner, and early stopping may end before every image is used.
- **Final report:** always the full 9,195-image internal validation split.
- **One `run_name` per experiment:** results save beside the notebook as CSV files and a `.pth` checkpoint. An existing
  checkpoint with the same name blocks accidental retraining. Restart the kernel and run every cell for a fresh
  experiment.

---

## 4. Reusing the image audit

- **`reuse_image_checks=True`:** reads the existing audit by filename instead of decoding every image again. Assumes
  the image files have not changed since the audit.
- **Images edited or audit missing:** set it to `False` and run from the start. The notebook checks the images itself
  and writes `<run_name>_image_checks.csv`, leaving the original audit untouched.
- **Colour conversion:** still runs every time a model input is loaded:
  - corrects EXIF orientation;
  - handles transparency;
  - converts valid embedded colour profiles to sRGB (untagged RGB is assumed to be sRGB);
  - flags unsupported colour cases instead of silently rescaling them.

---

## 5. What the scores mean

- **Training:** augmentation, dropout and a class-weighted loss.
- **Validation:** unmodified evaluation transforms and an unweighted loss.
- **Not an independent test:** the full validation report includes the sample that picked the checkpoint.
- **Official CSV:** has no diagnosis labels; it only supplies predictions.

**Note:** file-integrity and duplicate checks do not prove medical label accuracy. Source/case groups cannot prove
patient independence, and exact pixel hashes miss cropped or recompressed copies. The earlier cleaning and review
reports document these limits.

---

## 6. Verification

- **Same data:** the simplified notebook reproduces the previous full training/validation image, label, group and
  pixel-hash rows.
- **Tests:** colour conversion, label handling, image checks, training rotation, scheduling, checkpoint preservation,
  prediction row order. The notebook does not import the test file.

```bash
python3 -m unittest discover -s model -p 'test_notebook_review.py' -q
```
