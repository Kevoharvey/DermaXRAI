# Part 5. Notebook `model/mainmodel.ipynb`, Part 2: Swin-Tiny or ResNet18 (sections 12–19)

## Purpose

- **Role:** fine-tunes one torchvision network, Swin-Tiny (`swin_t`, the default) or ResNet18, on the data from
  Part 1.
- **History:** the project's main model before ConvNeXt (Part 3 of the notebook, Part 6 of this document) replaced it.
- **Not loadable by the backend:** its checkpoints have no `architecture` key and use a centre crop, while
  `dermaxrai_predictor.py` builds `timm` models and pads (Part 3).

| | |
|---|---|
| Cells | 31–47 (8 code cells, 9 markdown cells) |
| Needs | Every variable from Part 1, especially `training_rows`, `validation_data`, `full_validation_data`, `training_rows_for_epoch`, `score_views` |
| Files written | `<run_name>_model.pth`, `_history.csv`, `_training.csv`, `_validation.csv`, `_report.csv`, `_summary.csv`, `_validation_predictions.csv`, `_mistakes.csv`, `_source_scores.csv`, `_views.csv`, `_official_predictions.csv`; backups `_before_resume_<time>` when resuming |
| Recorded result | `claude-run-swin_t` on the saved split: 50.8% accuracy and 0.449 macro F1 with padded validation, 53.5% / 0.481 with the centre crop, 56.4% / 0.476 with the centre crop plus frequency correction (cell 5 and commit `4d20db2`) |

**Cell 31 (markdown)** is the Part 2 title: run sections 1–11 first and choose the model in section 2.

---

## Section 12. Denoise, resize and normalise (cells 32–33)

**Cell 32 (markdown):** all inputs share one conversion; optional mild bilateral denoising; training crops a random
square covering 50–100% of the image, so validation and prediction scale the shorter side and keep the centre
square. Earlier versions padded with grey bars, which training never produced. The crop can cut off the edges of
wide images.

### 1. Cell 33, lines 1–9 — Choosing the pretrained weights and their settings

```python
pretrained_weights = {
    "resnet18": ResNet18_Weights.DEFAULT,
    "swin_t": Swin_T_Weights.DEFAULT,
}.get(model_name)
if pretrained_weights is None:
    raise ValueError('model_name must be "resnet18" or "swin_t".')
pretrained_transform = pretrained_weights.transforms()
image_size = pretrained_transform.crop_size[0]
padding_color = tuple(round(channel * 255) for channel in pretrained_transform.mean)
```


- **Explanation:** Looks up the torchvision weights for `model_name` and reads their preprocessing settings.
- **How it works:**
  - `{…}.get(model_name)` returns `None` for an unknown name, which stops the run.
  - Each weights object knows the transform it was trained with: `crop_size[0]` is 224 for both models, and `mean` is
    the ImageNet mean.
  - So `padding_color` becomes (124, 116, 104), the same colour as Part 3's padding.

### 2. Cell 33, line 12 — The centre crop

```python
center_crop = transforms.Compose([transforms.Resize(image_size), transforms.CenterCrop(image_size)])
```


- **How it works:** `Resize(224)` with a single number scales the *shorter* side to 224 and keeps the aspect ratio;
  `CenterCrop(224)` keeps the middle square.
- **Example:** A 640 × 480 photo becomes 299 × 224, then its central 224 × 224; about 37 pixels are cut from each
  side.

### 3. Cell 33, lines 15–21 — `resize_image` with optional denoising

```python
def resize_image(image, apply_denoise):
    # Match the training crops: scale the shorter side, then keep the center square.
    resized = center_crop(image)
    if apply_denoise:
        pixels = np.asarray(resized)
        resized = Image.fromarray(cv2.bilateralFilter(pixels, d=5, sigmaColor=18, sigmaSpace=1.5))
    return resized
```


- **How it works:**
  - `cv2.bilateralFilter` averages each pixel with neighbours that are both close in position (`sigmaSpace=1.5`,
    within `d=5` pixels) and close in colour (`sigmaColor=18`).
  - It smooths noise and JPEG artefacts but not across strong edges such as a lesion border.

### 4. Cell 33, lines 24–30 — `preprocess_image` and the checkpoint check

```python
def preprocess_image(image):
    return resize_image(image, apply_denoise=denoise_images)


def check_checkpoint_preprocessing(checkpoint):
    if checkpoint.get("denoise_images", False) != denoise_images:
        raise ValueError("Match denoise_images to the saved checkpoint before using it.")
```


- **Explanation:** `preprocess_image` applies the current `denoise_images` setting. `check_checkpoint_preprocessing`
  stops if a saved model was trained with the other setting, because its inputs would look different.

### 5. Cell 33, lines 33–34 — Normalisation and the validation transform

```python
normalization = transforms.Normalize(pretrained_transform.mean, pretrained_transform.std)
validation_transform = transforms.Compose([preprocess_image, transforms.ToTensor(), normalization])
```


- **How it works:** `transforms.Compose` chains steps: crop (and maybe denoise), `ToTensor` (PIL image to a
  `3 × 224 × 224` float tensor in 0–1), then `Normalize` with ImageNet mean and std.

### 6. Cell 33, lines 35–44 — The training transform (augmentation)

```python
training_transform = transforms.Compose([
    transforms.RandomResizedCrop(image_size, scale=(0.5, 1.0), ratio=(0.8, 1.25)),
    transforms.RandomHorizontalFlip(),
    transforms.RandomVerticalFlip(),
    transforms.RandomApply([transforms.RandomRotation(180, fill=padding_color)], p=0.5),
    transforms.ColorJitter(0.3, 0.3, 0.3, 0.03),
    transforms.RandomApply([transforms.GaussianBlur(5)], p=0.2),
    validation_transform,
    transforms.RandomErasing(p=0.25),
])
```


- **Explanation:** *Augmentation* shows the model a different random variant of each image every epoch, so it learns
  the disease rather than one exact picture.
- **How it works:** in order:
  1. a random crop of 50–100% of the area, aspect ratio 0.8–1.25, resized to 224;
  2. horizontal and vertical flips (skin has no "up");
  3. a rotation up to 180° half of the time, corners filled with the mean colour;
  4. random brightness, contrast, saturation (±30%) and hue (±3%);
  5. a Gaussian blur 20% of the time;
  6. the validation transform;
  7. `RandomErasing`, which blanks a random rectangle 25% of the time.
- **Note:** Because `validation_transform` runs after `RandomResizedCrop`, the image is already 224 × 224 and the
  centre crop inside it changes nothing.

### 7. Cell 33, lines 46–58 — Showing example images

```python
examples = training_data.groupby("label").sample(n=1, random_state=seed)
examples = examples.sample(n=min(4, len(examples)), random_state=seed)
figure, axes = plt.subplots(2, len(examples), squeeze=False, figsize=(10, 5))
for column, row in enumerate(examples.itertuples()):
    image = load_image(row.filename)
    axes[0, column].imshow(resize_image(image, apply_denoise=False))
    axes[0, column].set_title(row.label, fontsize=9)
    axes[1, column].imshow(resize_image(image, apply_denoise=True))
figure.suptitle("Center-cropped (top) and center-cropped with optional denoising (bottom)")
for axis in axes.flat:
    axis.axis("off")
plt.tight_layout()
plt.show()
```


- **Explanation:** Draws four example images from different classes, centre-cropped on the top row and also denoised
  on the bottom row, so the effect of the filter can be checked by eye.

## Section 13. Put images into batches (cells 34–35)

**Cell 34 (markdown):** one small `Dataset` class loads images one at a time; zero worker processes keep it simple to
run in a notebook.

### 8. Cell 35, lines 1–14 — `SkinDataset`

```python
class SkinDataset(Dataset):
    def __init__(self, rows, transform):
        self.rows = rows.reset_index(drop=True)
        self.transform = transform
        self.label_numbers = label_numbers.copy()

    def __len__(self):
        return len(self.rows)

    def __getitem__(self, index):
        row = self.rows.iloc[index]
        image = self.transform(load_image(row["filename"]))
        label = self.label_numbers[row["label"]]
        return image, label
```


- **Explanation:** A PyTorch `Dataset` needs two methods: `__len__` (how many items) and `__getitem__` (item number
  *i*). Here item *i* is the transformed image of row *i* and its class number.
- **Why:** Images are read from disk only when needed, so 37,000 images never have to fit in memory.

### 9. Cell 35, lines 17–20 — Validation loaders

```python
validation_loader = DataLoader(SkinDataset(validation_data, validation_transform), batch_size=batch_size)
full_validation_loader = DataLoader(SkinDataset(full_validation_data, validation_transform), batch_size=batch_size)
print("Training batches per epoch:", (len(training_data) + batch_size - 1) // batch_size)
print("Validation batches per epoch:", len(validation_loader))
```


- **How it works:**
  - A `DataLoader` groups items into batches of 32 (no shuffling by default).
  - `validation_loader` is the selection set (smaller in fast mode); `full_validation_loader` is the whole saved
    validation split.
  - `(n + 32 − 1) // 32` is a ceiling division: the number of batches including a last partial one.

## Section 14. Optional: simple feature engineering (cells 36–37)

**Cell 36 (markdown):** a baseline using 12 global colour and texture numbers; they include the background and are
not a diagnosis rule.

### 10. Cell 37, lines 1–9 — `image_features`: 12 hand-made numbers

```python
def image_features(image):
    pixels = np.asarray(image.resize((64, 64)), dtype=np.float32) / 255.0
    gray = pixels[:, :, 0] * 0.299 + pixels[:, :, 1] * 0.587 + pixels[:, :, 2] * 0.114
    saturation = (pixels.max(axis=2) - pixels.min(axis=2)) / np.maximum(pixels.max(axis=2), 0.000001)
    return np.concatenate([
        pixels.mean(axis=(0, 1)), pixels.std(axis=(0, 1)),
        [gray.mean(), gray.std(), saturation.mean(), saturation.std(),
         np.abs(np.diff(gray, axis=0)).mean(), np.abs(np.diff(gray, axis=1)).mean()]
    ])
```


- **How it works:** 12 numbers from a 64 × 64 copy:
  - mean and standard deviation of R, G and B (6);
  - mean and standard deviation of grey brightness (luma weights 0.299, 0.587, 0.114) and of saturation (4);
  - mean absolute difference between neighbouring rows and between neighbouring columns of grey, a simple texture
    measure (2).

### 11. Cell 37, lines 12–22 — Logistic-regression baseline

```python
if run_feature_baseline:
    training_features = [image_features(load_image(name)) for name in tqdm(training_data["filename"])]
    validation_features = [image_features(load_image(name)) for name in tqdm(validation_data["filename"])]
    scaler = StandardScaler()
    training_features = scaler.fit_transform(training_features)
    validation_features = scaler.transform(validation_features)
    baseline = LogisticRegression(max_iter=1000, class_weight="balanced")
    baseline.fit(training_features, training_data["label"])
    baseline_predictions = baseline.predict(validation_features)
    print("Feature baseline accuracy:", accuracy_score(validation_data["label"], baseline_predictions))
    print("Feature baseline macro F1:", f1_score(validation_data["label"], baseline_predictions, labels=class_names, average="macro", zero_division=0))
```


- **How it works:**
  - `StandardScaler` rescales each feature to mean 0 and standard deviation 1. It is fitted on training only, so no
    validation information leaks in.
  - `LogisticRegression(class_weight="balanced")` weights classes by inverse frequency.
- **Why:** A floor to compare the neural network against. It is off by default (`run_feature_baseline = False`).

## Section 15. Write the validation step (cells 38–39)

**Cell 38 (markdown):** the function below is reused each epoch and for the final report. When the class-frequency
correction is on, the log training frequency of each diagnosis is added to the outputs before scoring.

### 12. Cell 39, lines 1–6 — The class-frequency correction (logit adjustment)

```python
class_frequencies = training_rows["label"].value_counts(normalize=True).reindex(class_names).to_numpy()
use_logit_adjustment = balanced_sampling and adjust_for_class_frequency
logit_adjustment = torch.tensor(
    np.log(class_frequencies) if use_logit_adjustment else np.zeros(len(class_names)),
    dtype=torch.float32, device=device)
print("Class-frequency correction:", "on" if use_logit_adjustment else "off")
```


- **Explanation:** Computes each class's share of the training rows and, when balanced sampling and the correction
  are both on, keeps `log(share)` as a vector to add to the model's outputs.
- **How it works:**
  - With balanced sampling, the model learns as if every class were equally likely (prior 1/20).
  - By Bayes' rule, adding `log(real prior)` to the logits moves its predictions back to the real class mix.
  - This is called *logit adjustment*.
- **Example:** If psoriasis is 20% of training rows and vitiligo 2%, psoriasis's output gets `log 0.20 = −1.61` and
  vitiligo's `log 0.02 = −3.91`, a difference of 2.3 in favour of psoriasis.

### 13. Cell 39, lines 9–11 — `adjusted_outputs`

```python
def adjusted_outputs(outputs):
    # Balanced sampling trains for equal class frequencies; restore the real ones for scoring.
    return outputs + logit_adjustment
```


- **Explanation:** Adds the correction (a zero vector when it is off).

### 14. Cell 39, lines 14–27 — `evaluate_model`

```python
def evaluate_model(model, loader):
    model.eval()
    actual_labels = []
    predicted_labels = []
    total_loss = 0.0
    with torch.no_grad():
        for images, labels in tqdm(loader, desc="Validation", unit="batch", leave=False):
            images = images.to(device)
            labels = labels.to(device)
            outputs = adjusted_outputs(model(images))
            total_loss += nn.functional.cross_entropy(outputs, labels, reduction="sum").item()
            actual_labels.extend(labels.cpu().tolist())
            predicted_labels.extend(outputs.argmax(dim=1).cpu().tolist())
    return actual_labels, predicted_labels, total_loss / len(actual_labels)
```


- **How it works:**
  - `model.eval()` turns off dropout and uses BatchNorm's stored statistics.
  - Under `torch.no_grad()`, every batch is moved to the device, adjusted and scored with cross-entropy.
  - The loss is summed per batch (`reduction="sum"`), so the final average weights every image equally.
  - `argmax` picks the predicted class.
- **Returns:** true labels, predicted labels and mean loss.

## Section 16. Build or resume the model and train it (cells 40–41)

**Cell 40 (markdown)** explains the training plan: two warm-up epochs train only the new classifier; afterwards
ResNet18 also trains `layer4`, and Swin-T trains `features[-1]` and its final LayerNorm; earlier stages stay frozen.
The learning rate falls, and training stops, when validation macro F1 stops improving. Resuming checks every setting
and backs up the existing files first.

### 15. Cell 41, lines 1–9 — Imports and run file names

```python
from pathlib import Path
from shutil import copy2
from datetime import datetime, timezone

model_filename = run_name + "_model.pth"
history_filename = run_name + "_history.csv"
resume_checkpoint = None
start_epoch = 0
history = []
```


- **Explanation:** Every file of a run starts with `run_name`. `start_epoch` and `history` change only when resuming.

### 16. Cell 41, lines 11–20 — Checking the settings

```python
if min(warmup_learning_rate, backbone_learning_rate, head_learning_rate) <= 0:
    raise ValueError("Learning rates must be positive.")

if not 0 <= warmup_epochs < number_of_epochs:
    raise ValueError("warmup_epochs must be smaller than number_of_epochs.")
if learning_rate_patience < 0 or early_stopping_patience < learning_rate_patience + 2:
    raise ValueError("Early stopping must allow an epoch after the learning rate decreases.")

if not 0 <= label_smoothing < 1 or not 0 < learning_rate_factor < 1:
    raise ValueError("Check the label smoothing and learning-rate reduction settings.")
```


- **Explanation:** the checks:
  - learning rates are positive;
  - warm-up is shorter than training;
  - early stopping allows at least one epoch after a learning-rate cut (patience ≥ learning-rate patience + 2);
  - label smoothing is in [0, 1) and the reduction factor in (0, 1).
- **Why:** Mistakes fail immediately rather than after hours of training.

### 17. Cell 41, lines 22–43 — `training_settings`

```python
training_settings = {
    "dropout": dropout_rate,
    "weight_decay": weight_decay,
    "warmup_epochs": warmup_epochs,
    "fast_mode": fast_mode,
    "images_per_class": images_per_class,
    "validation_images_per_class": validation_images_per_class,
    "batch_size": batch_size,
    "seed": seed,
    "learning_rate_patience": learning_rate_patience,
    "early_stopping_patience": early_stopping_patience,
    "minimum_improvement": minimum_improvement,
    "warmup_learning_rate": warmup_learning_rate,
    "backbone_learning_rate": backbone_learning_rate,
    "head_learning_rate": head_learning_rate,
    "learning_rate_factor": learning_rate_factor,
    "denoise_images": denoise_images,
    "images_per_group": images_per_group,
    "label_smoothing": label_smoothing,
    "adjust_for_class_frequency": use_logit_adjustment,
    "use_cleaned_data": use_cleaned_data,
}
```


- **Explanation:** Every setting that changes what training does. It is saved inside each checkpoint and compared
  when resuming.

### 18. Cell 41, lines 44–52 — `legacy_settings`

```python
legacy_settings = {
    "validation_images_per_class": 50,
    "learning_rate_factor": 0.1,
    "denoise_images": False,
    "images_per_group": None,
    "label_smoothing": 0.0,
    "adjust_for_class_frequency": False,
    "use_cleaned_data": False,
}
```


- **Explanation:** The values that older checkpoints used before these settings existed. When a key is missing from a
  checkpoint, this value is assumed.

### 19. Cell 41, lines 54–78 — Resuming: checking the checkpoint and history

```python
if resume_training:
    if not Path(model_filename).is_file():
        raise ValueError("No saved model for this run. Set resume_training=False to start it.")
    resume_checkpoint = torch.load(model_filename, map_location="cpu", weights_only=True)
    if resume_checkpoint.get("model_name", "resnet18") != model_name:
        raise ValueError("This checkpoint uses a different model. Restore model_name or use a new run_name.")
    if resume_checkpoint.get("balanced_sampling", False) != balanced_sampling:
        raise ValueError("This checkpoint uses a different sampling mode. Use a new run_name to change it.")
    if resume_checkpoint["classes"] != class_names:
        raise ValueError("Saved classes differ. Use the original classes or choose a new run_name.")
    for setting, value in training_settings.items():
        if resume_checkpoint.get(setting, legacy_settings.get(setting, value)) != value:
            raise ValueError("Resume requires the saved " + setting + ". Use a new run_name to change it.")
    start_epoch = int(resume_checkpoint["epoch"])
    if start_epoch >= number_of_epochs:
        raise ValueError("Increase number_of_epochs above the saved checkpoint epoch to continue.")
    if not Path(history_filename).is_file():
        raise ValueError("Resume needs this run's history CSV to preserve its training history.")
    saved_history = pd.read_csv(history_filename)
    saved_history = saved_history[saved_history["epoch"] <= start_epoch]
    if saved_history["epoch"].tolist() != list(range(1, start_epoch + 1)):
        raise ValueError("The history CSV does not match the saved checkpoint epochs.")
    if not np.isclose(saved_history.iloc[-1]["macro_f1"], resume_checkpoint["macro_f1"]):
        raise ValueError("The history CSV does not match the saved checkpoint score.")
    history = saved_history.to_dict("records")
```


- **How it works:**
  - Requires the model file and loads it on the CPU.
  - Checks the architecture, the sampling mode, the classes and every training setting.
  - The saved epoch must be below the new limit.
  - The history CSV is cut to the checkpoint's epoch and must list epochs 1…n with the same macro F1 as the checkpoint
    (`np.isclose` allows tiny rounding differences).
- **Why:** The checkpoint is the *best* epoch, which can be earlier than the last logged one, so later history rows
  are discarded.

### 20. Cell 41, lines 79–92 — Resuming: checking the split

```python
    for suffix, current_rows in [("_training.csv", training_rows),
                                  ("_validation.csv", full_validation_data)]:
        manifest = Path(run_name + suffix)
        if not manifest.is_file():
            raise ValueError("Resume needs the original split file: " + str(manifest))
        saved_rows = pd.read_csv(manifest)
        columns = ["filename", "label", "group", "pixel_hash"]
        # These fields are text; CSV loading may infer a different Pandas text dtype.
        saved_rows = saved_rows[columns].astype("string").sort_values("filename").reset_index(drop=True)
        current_rows = current_rows[columns].astype("string").sort_values("filename").reset_index(drop=True)
        if not saved_rows.equals(current_rows):
            raise ValueError("The data split changed. Restore it or use a new run_name.")
    print("Continuing from best checkpoint at epoch", start_epoch,
          "with macro F1", round(resume_checkpoint["macro_f1"], 4))
```


- **Explanation:** The run's saved training and validation manifests must equal the current ones (same filenames,
  labels, groups and pixel hashes, compared as sorted text).

### 21. Cell 41, lines 93–94 — Refusing to overwrite a run

```python
elif Path(model_filename).exists() or Path(history_filename).exists():
    raise ValueError("This run already exists. Set resume_training=True or choose a new run_name.")
```


- **Explanation:** A new run with a name that already has files stops, so old results are never overwritten.

### 22. Cell 41, lines 96–98 — Re-seeding

```python
random.seed(seed)
np.random.seed(seed)
torch.manual_seed(seed)
```


- **Why:** Model initialisation and sampling start from the same random state on every run.

### 23. Cell 41, lines 99–108 — Building the network with a new head

```python
if model_name == "resnet18":
    model = resnet18(weights=None if resume_training else pretrained_weights)
    model.fc = nn.Sequential(nn.Dropout(dropout_rate), nn.Linear(model.fc.in_features, len(class_names)))
    classifier = model.fc
    finetuning_modules = [model.layer4]
else:
    model = swin_t(weights=None if resume_training else pretrained_weights)
    model.head = nn.Sequential(nn.Dropout(dropout_rate), nn.Linear(model.head.in_features, len(class_names)))
    classifier = model.head
    finetuning_modules = [model.features[-1], model.norm]
```


- **How it works:**
  - Loads ImageNet weights (or none when resuming, since the checkpoint replaces them).
  - The original 1,000-class layer (`fc` for ResNet18, `head` for Swin-T) is replaced by dropout and a 20-output
    linear layer.
  - `finetuning_modules` lists the last stage, unfrozen after warm-up.

### 24. Cell 41, lines 109–115 — Loading resumed weights and freezing

```python
if resume_checkpoint is not None:
    model.load_state_dict(resume_checkpoint["weights"])
model = model.to(device)
for parameter in model.parameters():
    parameter.requires_grad = False
for parameter in classifier.parameters():
    parameter.requires_grad = True
```


- **How it works:** `requires_grad = False` tells PyTorch not to compute gradients for a parameter, so the optimizer
  never changes it. All parameters are frozen, then the classifier is unfrozen.

### 25. Cell 41, lines 117–127 — Loss function and warm-up optimizer

```python
counts = training_rows_for_epoch(0)["label"].value_counts().reindex(class_names).to_numpy()
if balanced_sampling:
    class_weights = torch.ones(len(class_names), dtype=torch.float32, device=device)
    loss_function = nn.CrossEntropyLoss(label_smoothing=label_smoothing)
else:
    class_weights = np.sqrt(counts.sum() / (len(class_names) * counts))
    class_weights = torch.tensor(class_weights / class_weights.mean(), dtype=torch.float32, device=device)
    loss_function = nn.CrossEntropyLoss(weight=class_weights, label_smoothing=label_smoothing)
optimizer = torch.optim.AdamW(classifier.parameters(), lr=warmup_learning_rate, weight_decay=weight_decay)
print("Model:", model_name, "| Balanced sampling:", balanced_sampling,
      "| Training loss:", "unweighted" if balanced_sampling else "class-weighted")
```


- **How it works:**
  - **Balanced sampling on:** classes are already balanced, so the loss is unweighted.
  - **Off:** class weights are `√(total / (20 × count))`, normalised to mean 1.
  - **Both:** label smoothing. The target is 0.9 for the true class plus 0.1 spread over all classes, which discourages
    over-confident outputs.
  - The warm-up optimizer is AdamW on the classifier only.

### 26. Cell 41, lines 129–131 — Best-score trackers

```python
best_f1 = resume_checkpoint["macro_f1"] if resume_checkpoint is not None else -1.0
stopping_best = resume_checkpoint.get("stopping_best", best_f1) if resume_checkpoint is not None else -1.0
epochs_without_improvement = resume_checkpoint.get("epochs_without_improvement", 0) if resume_checkpoint is not None else 0
```


- **Explanation:** `best_f1` decides when to save a checkpoint; `stopping_best` and `epochs_without_improvement`
  drive early stopping. On resume they come from the checkpoint.

### 27. Cell 41, lines 134–143 — `make_finetuning_optimizer`

```python
def make_finetuning_optimizer():
    backbone_parameters = []
    for module in finetuning_modules:
        for parameter in module.parameters():
            parameter.requires_grad = True
            backbone_parameters.append(parameter)
    return torch.optim.AdamW([
        {"params": backbone_parameters, "lr": backbone_learning_rate},
        {"params": classifier.parameters(), "lr": head_learning_rate}
    ], weight_decay=weight_decay)
```


- **How it works:** Unfreezes the last stage and builds AdamW with two *parameter groups*: the backbone at 5e-5 and
  the head at 3e-4.

### 28. Cell 41, lines 146–149 — `make_scheduler`

```python
def make_scheduler(optimizer):
    return torch.optim.lr_scheduler.ReduceLROnPlateau(
        optimizer, mode="max", factor=learning_rate_factor, patience=learning_rate_patience,
        threshold=minimum_improvement, threshold_mode="abs")
```


- **How it works:** `ReduceLROnPlateau(mode="max")` multiplies every learning rate by 0.5 when macro F1 has not
  risen by at least 0.0001 (`threshold_mode="abs"`) for `patience` epochs.

### 29. Cell 41, lines 152–161 — `sampled_training_rows`: balanced sampling

```python
def sampled_training_rows(epoch):
    available_rows = training_rows_for_epoch(epoch)
    if not balanced_sampling:
        return available_rows
    class_counts = available_rows["label"].value_counts()
    sample_weights = available_rows["label"].map(1.0 / class_counts).to_numpy(dtype=np.float64, copy=True)
    generator = torch.Generator().manual_seed(seed + epoch)
    sampler = WeightedRandomSampler(sample_weights, num_samples=len(available_rows),
                                    replacement=True, generator=generator)
    return available_rows.iloc[list(sampler)].reset_index(drop=True)
```


- **How it works:** Each row gets weight `1 / (rows of its class)`, so every class has the same total weight.
  `WeightedRandomSampler` draws as many rows as there are, *with replacement*, using a generator seeded per epoch.
- **Example:** A class with 100 rows has each drawn about 20 times as often as a class with 2,000 rows.

### 30. Cell 41, lines 164–173 — `set_training_mode`

```python
def set_training_mode():
    # Keep frozen Swin stochastic-depth layers inactive as well as frozen BatchNorm.
    model.eval()
    classifier.train()
    if scheduler is not None:
        for module in finetuning_modules:
            module.train()
    for layer in model.modules():
        if isinstance(layer, nn.BatchNorm2d):
            layer.eval()
```


- **How it works:** Puts the whole model in evaluation mode, then only the classifier (and, after warm-up, the last
  stage) in training mode. BatchNorm layers are always kept in evaluation mode.
- **Why:** Frozen layers should behave as at inference: Swin-T's *stochastic depth* (randomly skipping blocks) stays
  off in frozen stages, and BatchNorm's running statistics stay fixed.

### 31. Cell 41, lines 176–194 — Restoring the optimizer and scheduler on resume

```python
scheduler = None
if resume_checkpoint is not None:
    if start_epoch > warmup_epochs:
        optimizer = make_finetuning_optimizer()
        scheduler = make_scheduler(optimizer)
    if "optimizer_state" in resume_checkpoint:
        optimizer.load_state_dict(resume_checkpoint["optimizer_state"])
        if scheduler is not None:
            scheduler.load_state_dict(resume_checkpoint["scheduler_state"])
    else:
        head_lr = float(history[-1]["head_learning_rate"])
        if scheduler is None:
            optimizer.param_groups[0]["lr"] = head_lr
        else:
            optimizer.param_groups[0]["lr"] = head_lr * (backbone_learning_rate / head_learning_rate)
            optimizer.param_groups[1]["lr"] = head_lr
            scheduler.step(stopping_best)
        print("Legacy checkpoint: weights and recorded learning rates restored;",
              "optimizer, scheduler, and early-stopping state restart.")
```


- **How it works:**
  - After warm-up, the fine-tuning optimizer and scheduler are rebuilt and their saved states loaded.
  - Older checkpoints without optimizer state get their learning rates back from the history CSV instead, and a
    message says the rest restarts.

### 32. Cell 41, lines 196–213 — Seen images, backups and split manifests

```python
seen_images = set()
if resume_training:
    if "seen_images" in resume_checkpoint:
        seen_images.update(resume_checkpoint["seen_images"])
    elif fast_mode or balanced_sampling:
        for previous_epoch in range(start_epoch):
            seen_images.update(sampled_training_rows(previous_epoch)["filename"])
    else:
        seen_images.update(training_pool["filename"])
    backup_stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%S%fZ")
    for filename in [model_filename, history_filename]:
        file_path = Path(filename)
        backup_path = file_path.with_name(file_path.stem + "_before_resume_" + backup_stamp + file_path.suffix)
        copy2(file_path, backup_path)
        print("Backup saved:", backup_path)
else:
    training_rows.to_csv(run_name + "_training.csv", index=False)
    full_validation_data.to_csv(run_name + "_validation.csv", index=False)
```


- **How it works:**
  - `seen_images` counts how many distinct images training has used; on resume it is restored or rebuilt.
  - On resume, the model and history files are first copied with a UTC time stamp.
  - A new run saves its training and validation manifests.
- **Note:** Line 204 rebuilds the set from `training_pool`, although training uses `training_rows`; with cleaned
  data the count of distinct images can therefore be slightly off for old resumed runs.

### 33. Cell 41, line 215 — Group weights for validation accuracy

```python
validation_group_weights = 1.0 / validation_data.groupby("group")["filename"].transform("size").to_numpy()
```


- **Explanation:** Each validation image gets weight `1 / (images in its group)`, so every group counts once.

### 34. Cell 41, lines 217–225 — Start of each epoch: this epoch's data

```python
for epoch in range(start_epoch, number_of_epochs):
    start_time = time.perf_counter()
    training_data = sampled_training_rows(epoch)
    training_loader = DataLoader(SkinDataset(training_data, training_transform), batch_size=batch_size,
                                 shuffle=not balanced_sampling,
                                 generator=torch.Generator().manual_seed(seed + epoch))
    if balanced_sampling:
        drawn_counts = training_data["label"].value_counts().reindex(class_names, fill_value=0)
        print("Balanced draws per class: min", int(drawn_counts.min()), "max", int(drawn_counts.max()))
```


- **How it works:** Draws this epoch's rows and wraps them in a shuffled `DataLoader` (balanced draws are already in
  random order). Prints the fewest and most draws per class.

### 35. Cell 41, lines 227–231 — Switching from warm-up to fine-tuning

```python
    if epoch == warmup_epochs and scheduler is None:
        optimizer = make_finetuning_optimizer()
        scheduler = make_scheduler(optimizer)
        if stopping_best >= 0:
            scheduler.step(stopping_best)
```


- **Explanation:** At the end of warm-up the fine-tuning optimizer and scheduler replace the warm-up optimizer.

### 36. Cell 41, lines 233–237 — Counters for the epoch

```python
    set_training_mode()
    correct_predictions = 0
    total_images = 0
    total_loss = 0.0
    total_weight = 0.0
```


- **Explanation:** Sets the training mode and resets the running totals.

### 37. Cell 41, lines 238–253 — The training loop for one epoch

```python
    for images, labels in tqdm(training_loader, desc=f"Epoch {epoch + 1}: training", unit="batch"):
        images = images.to(device)
        labels = labels.to(device)
        optimizer.zero_grad()
        outputs = model(images)
        loss = loss_function(outputs, labels)
        if not torch.isfinite(loss):
            raise ValueError("Training loss is invalid. Check the images and learning rate.")
        loss.backward()
        nn.utils.clip_grad_norm_(model.parameters(), max_norm=1.0)
        optimizer.step()
        batch_weight = class_weights[labels].sum().item()
        total_loss += loss.item() * batch_weight
        total_weight += batch_weight
        correct_predictions += (outputs.argmax(dim=1) == labels).sum().item()
        total_images += len(labels)
```


- **How it works:** for each batch:
  1. move it to the device and clear old gradients (`zero_grad`);
  2. forward pass and loss; stop if the loss is `NaN` or infinite;
  3. back-propagate (`backward` computes each parameter's gradient);
  4. limit the total gradient length to 1.0 (*gradient clipping*, so one bad batch cannot make a huge update);
  5. update the weights (`step`).
  - Running loss and accuracy are added up along the way.

### 38. Cell 41, lines 255–258 — Validation scores

```python
    actual, predicted, validation_loss = evaluate_model(model, validation_loader)
    validation_accuracy = accuracy_score(actual, predicted)
    group_accuracy = accuracy_score(actual, predicted, sample_weight=validation_group_weights)
    macro_f1 = f1_score(actual, predicted, labels=range(len(class_names)), average="macro", zero_division=0)
```


- **Explanation:** Accuracy, group-weighted accuracy and macro F1 on the selection set.

### 39. Cell 41, lines 259–271 — History and progress output

```python
    seen_images.update(training_data["filename"])
    history.append({"epoch": epoch + 1, "training_loss": total_loss / total_weight,
                    "training_accuracy": correct_predictions / total_images,
                    "validation_loss": validation_loss, "validation_accuracy": validation_accuracy,
                    "macro_f1": macro_f1, "validation_group_accuracy": group_accuracy,
                    "distinct_training_images": len(seen_images),
                    "head_learning_rate": optimizer.param_groups[-1]["lr"],
                    "backbone_learning_rate": optimizer.param_groups[0]["lr"] if scheduler is not None else 0.0,
                    "seconds": time.perf_counter() - start_time})
    pd.DataFrame(history).to_csv(run_name + "_history.csv", index=False)
    print(f"Train accuracy: {correct_predictions / total_images:.3f} | "
          f"Validation accuracy: {validation_accuracy:.3f} | Group-weighted: {group_accuracy:.3f}")
    print(f"Validation loss: {validation_loss:.3f} | Macro F1: {macro_f1:.3f} | Classes predicted: {len(set(predicted))}/{len(class_names)}")
```


- **Explanation:** Appends one row per epoch (losses, scores, number of distinct images, learning rates, duration)
  and rewrites the history CSV every epoch, so a crash keeps the progress so far.

### 40. Cell 41, lines 273–280 — Scheduler and early-stopping bookkeeping

```python
    improved_checkpoint = macro_f1 > best_f1
    if epoch >= warmup_epochs:
        scheduler.step(macro_f1)
    if macro_f1 > stopping_best + minimum_improvement:
        stopping_best = macro_f1
        epochs_without_improvement = 0
    elif epoch >= warmup_epochs:
        epochs_without_improvement += 1
```


- **How it works:** After warm-up, the scheduler sees this epoch's macro F1. An improvement of more than 0.0001
  resets the patience counter; otherwise the counter rises (only after warm-up).

### 41. Cell 41, lines 281–298 — Saving the best checkpoint

```python
    if improved_checkpoint:
        best_f1 = macro_f1
        torch.save({
            **training_settings,
            "weights": model.state_dict(),
            "classes": class_names,
            "model_name": model_name,
            "balanced_sampling": balanced_sampling,
            "validation_preprocessing": "center_crop",
            "logit_adjustment": logit_adjustment.cpu().tolist(),
            "seen_images": sorted(seen_images),
            "epoch": epoch + 1,
            "macro_f1": macro_f1,
            "optimizer_state": optimizer.state_dict(),
            "scheduler_state": scheduler.state_dict() if scheduler is not None else None,
            "stopping_best": stopping_best,
            "epochs_without_improvement": epochs_without_improvement,
        }, model_filename)
```


- **Explanation:** When macro F1 beats the best so far, saves the weights with every setting, the classes, the
  correction vector, the epoch, the score and the optimizer, scheduler and early-stopping state.
- **Why:** Everything needed to evaluate or resume exactly is in one file.

### 42. Cell 41, lines 299–301 — Early stopping

```python
    if epochs_without_improvement >= early_stopping_patience:
        print("Early stopping: validation macro F1 stopped improving.")
        break
```


- **Explanation:** Stops after 4 epochs without improvement.

## Section 17. Evaluate the best model (cells 42–43)

**Cell 42 (markdown):** reloads the best checkpoint and reports full validation scores. Because the same validation
set chose the checkpoint and there is no separate test set, the score is slightly optimistic. Quote "clean, max 5 per
group".

### 43. Cell 43, lines 1–14 — Reloading the best checkpoint and scoring the full validation set

```python
checkpoint = torch.load(model_filename, map_location=device, weights_only=True)
assert checkpoint["classes"] == class_names
assert checkpoint.get("model_name", "resnet18") == model_name
check_checkpoint_preprocessing(checkpoint)
print("Model:", model_name, "| Balanced sampling:", balanced_sampling)
model.load_state_dict(checkpoint["weights"])
actual, predicted, validation_loss = evaluate_model(model, full_validation_loader)
print("Best epoch:", checkpoint["epoch"])
print("Full validation accuracy:", accuracy_score(actual, predicted))
print("Full validation macro F1:", f1_score(actual, predicted, labels=range(len(class_names)), average="macro", zero_division=0))
print("Full validation loss:", validation_loss)
full_group_weights = 1.0 / full_validation_data.groupby("group")["filename"].transform("size").to_numpy()
group_accuracy = accuracy_score(actual, predicted, sample_weight=full_group_weights)
print("Group-weighted validation accuracy:", group_accuracy)
```


- **Explanation:** Checks classes, architecture and preprocessing, loads the weights and prints accuracy, macro F1,
  loss and group-weighted accuracy on all 9,195 validation images.

### 44. Cell 43, lines 16–31 — Per-class report and summary

```python
report = classification_report(actual, predicted, labels=range(len(class_names)), target_names=class_names, output_dict=True, zero_division=0)
report_table = pd.DataFrame(report).T.drop(index="accuracy", errors="ignore")
report_table.to_csv(run_name + "_report.csv")
summary = pd.DataFrame([{
    "run_name": run_name, "model_name": model_name, "balanced_sampling": balanced_sampling,
    "denoise_images": denoise_images, "validation_preprocessing": "center_crop",
    "class_frequency_correction": use_logit_adjustment, "images_per_group": checkpoint.get("images_per_group"),
    "label_smoothing": checkpoint.get("label_smoothing", 0.0),
    "dropout": checkpoint["dropout"], "best_epoch": checkpoint["epoch"],
    "validation_images": len(actual), "validation_accuracy": accuracy_score(actual, predicted),
    "validation_group_accuracy": group_accuracy, "macro_f1": report_table.loc["macro avg", "f1-score"],
    "macro_recall": report_table.loc["macro avg", "recall"], "validation_loss": validation_loss
}])
summary.to_csv(run_name + "_summary.csv", index=False)
print(summary.to_string(index=False))
print(report_table)
```


- **How it works:** `classification_report(..., output_dict=True)` returns precision, recall, F1 and support per
  class; it is saved as `_report.csv`. A one-row summary with the main settings and scores goes to `_summary.csv`.

### 45. Cell 43, lines 33–42 — Per-image predictions and validation views

```python
predictions = full_validation_data.copy()
predictions["predicted_label"] = [class_names[number] for number in predicted]
predictions["correct"] = predictions["label"] == predictions["predicted_label"]
predictions.to_csv(run_name + "_validation_predictions.csv", index=False)
predictions[~predictions["correct"]].to_csv(run_name + "_mistakes.csv", index=False)
print(predictions.groupby("source")["correct"].agg(["count", "mean"]))
predictions.groupby(["source", "label"])["correct"].agg(["count", "mean"]).to_csv(run_name + "_source_scores.csv")
views = score_views(predictions)
views.to_csv(run_name + "_views.csv", index=False)
print(views.to_string(index=False))
```


- **Explanation:** Saves every validation prediction, the mistakes only, accuracy per source and per (source, label),
  and the five views of `score_views`.

### 46. Cell 43, lines 44–50 — Confusion matrix

```python
matrix = confusion_matrix(actual, predicted, labels=range(len(class_names)))
plt.figure(figsize=(14, 11))
sns.heatmap(matrix, annot=True, fmt="d", cmap="Blues", xticklabels=class_names, yticklabels=class_names, annot_kws={"fontsize": 7})
plt.xlabel("Predicted diagnosis")
plt.ylabel("Dataset diagnosis")
plt.tight_layout()
plt.show()
```


- **Explanation:** A 20 × 20 heat map: row = true diagnosis, column = predicted. The diagonal holds correct
  predictions; bright cells off the diagonal show which diagnoses are confused.

### 47. Cell 43, lines 52–63 — Training curves

```python
history_table = pd.DataFrame(history)
figure, axes = plt.subplots(1, 3, figsize=(14, 3))
axes[0].plot(history_table["epoch"], history_table["training_accuracy"], label="Augmented training")
axes[0].plot(history_table["epoch"], history_table["validation_accuracy"], label="Validation")
axes[0].set_title("Accuracy")
axes[0].legend()
axes[1].plot(history_table["epoch"], history_table["macro_f1"])
axes[1].set_title("Validation macro F1")
axes[2].plot(history_table["epoch"], history_table["validation_loss"])
axes[2].set_title("Validation loss")
plt.tight_layout()
plt.show()
```


- **Explanation:** Plots training and validation accuracy, validation macro F1 and validation loss per epoch.

### 48. Cell 43, lines 65–72 — Training-sample check

```python
# Score training images the same way as validation (no augmentation or dropout).
train_check = training_rows.sample(n=min(2000, len(training_rows)), random_state=seed)
train_actual, train_predicted, _ = evaluate_model(
    model, DataLoader(SkinDataset(train_check, validation_transform), batch_size=batch_size))
print("Training sample accuracy:", round(accuracy_score(train_actual, train_predicted), 4),
      "| balanced:", round(balanced_accuracy_score(train_actual, train_predicted), 4))
print("Validation accuracy:     ", round(accuracy_score(actual, predicted), 4),
      "| balanced:", round(balanced_accuracy_score(actual, predicted), 4))
```


- **Explanation:** Scores 2,000 training images without augmentation, next to validation.
- **Why:** A large gap between the two means overfitting; a low training score means underfitting or labels the
  model cannot agree with.

## Section 18. Optional: predict the official images (cells 44–45)

**Cell 44 (markdown):** the official CSV has no labels; one output row per image; probabilities are not calibrated
medical confidence.

### 49. Cell 45, lines 1–20 — Predicting Derm1M's official set

```python
if predict_official_images:
    check_checkpoint_preprocessing(checkpoint)
    official_results = official_data.copy()
    official_results["image_status"] = official_checks["status"].to_numpy()
    official_results["predicted_label"] = pd.Series([None] * len(official_results), dtype="object")
    official_results["probability"] = np.nan
    model.eval()
    with torch.no_grad():
        for start in tqdm(range(0, len(official_results), batch_size), desc="Official predictions"):
            batch = official_results.iloc[start:start + batch_size]
            batch = batch[batch["image_status"] == "ok"]
            if len(batch) == 0:
                continue
            images = torch.stack([validation_transform(load_image(name)) for name in batch["filename"]]).to(device)
            probabilities = adjusted_outputs(model(images)).softmax(dim=1)
            values, numbers = probabilities.max(dim=1)
            official_results.loc[batch.index, "predicted_label"] = [class_names[number] for number in numbers.cpu().tolist()]
            official_results.loc[batch.index, "probability"] = values.cpu().numpy()
    official_results.to_csv(run_name + "_official_predictions.csv", index=False)
    print("Official rows saved:", len(official_results))
```


- **How it works:**
  - Copies the official table and adds each image's audit status.
  - Batches skip images that failed the audit, so they keep an empty prediction.
  - For each batch: corrected softmax probabilities, then the top class and its probability.
  - The result goes to `_official_predictions.csv`.

## Section 19. Optional: predict one image (cells 46–47)

### 50. Cell 47, lines 1–13 — Predicting one file

```python
new_image_filename = ""
if new_image_filename:
    check_checkpoint_preprocessing(checkpoint)
    image_path = Path(new_image_filename).expanduser()
    if image_path.is_file():
        image_path = image_path.resolve()
    image = validation_transform(load_image(image_path)).unsqueeze(0).to(device)
    model.eval()
    with torch.no_grad():
        probabilities = adjusted_outputs(model(image)).softmax(dim=1)[0]
    values, numbers = probabilities.topk(min(5, len(class_names)))
    print(pd.DataFrame({"diagnosis": [class_names[number] for number in numbers.cpu().tolist()],
                        "probability": values.cpu().tolist()}))
```


- **How it works:** when `new_image_filename` is set:
  - expand `~`;
  - load it with the training colour handling and the validation transform;
  - add a batch dimension with `unsqueeze(0)`;
  - print the five most likely classes.
- **Note:** `load_image` joins the name to `image_root`; an absolute path still works because joining a `Path` to an
  absolute path returns the absolute path.
