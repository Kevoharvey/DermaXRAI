# Part 6. Notebook `model/mainmodel.ipynb`, Part 3: ConvNeXt (sections 20–27)

## Purpose

- **Role:** trains the models the backend uses.
- **Models:** ConvNeXt networks, mostly ConvNeXt-Base pretrained on ImageNet-22K (from `timm`).
- **Also:** compares runs and ensembles, and cross-validates one recipe over 5 folds.
- **Backend ensemble:** `convnext_base_22k_v1` + `convnext_base_22k_cap16_v1`.

| | |
|---|---|
| Cells | 48–64 (8 code cells, 9 markdown cells) |
| Needs | Part 1 of the notebook (sections 1–11); not Part 2 |
| Files read | Image caches `train.npy`, `validation.npy`, `train_extra_synonyms.npy` (plus `_files.csv` lists) in `convnext_cache_folders`; `<run>_model.pth` |
| Files written | Caches; per run `<run>_model.pth`, `_history.csv`, `_validation_probabilities.npy`, `_validation_predictions.csv`, `_mistakes.csv`, `_source_scores.csv`, `_report.csv`, `_summary.csv`; `convnext_comparison.csv`; `convnext_ensemble_official_predictions.csv`; cross-validation `<cv_name>_folds.csv`, `_fold<k>_model.pth`, `_fold_scores.csv`, `_out_of_fold_predictions.csv`, `_summary.csv` |
| Recorded results (from the notebook's markdown) | ConvNeXt-Tiny 0.511–0.514 macro F1; Base 22K 0.557; Base cap16 0.554; the two-Base ensemble 0.6152 accuracy and 0.5671 macro F1 (original validation, which also picked each run's best epoch) |

**Cell 48 (markdown)** names the backend ensemble and says this part replaces the earlier separate notebook and
scripts (`mainmodel_convnext.ipynb`, `overnight_queue.py`, `overnight_queue_v2.py`, `train_base_cap16.py`,
`train_convnextv2_base.py`, `data_audit/train_base_clean.py`). The shared recipe: pad to a square with
(124, 116, 104), cache resized images as `uint8` (about 7 GB at 224 px) because image loading was the bottleneck, train
all layers with AdamW (backbone 1e-4, head 1e-3, weight decay 0.05), 1 warm-up epoch then cosine decay, 6 epochs, class
weights `1/√count`, label smoothing 0.1, drop-path 0.3, float16 on CUDA, and mild augmentation, since stronger
augmentation scored lower.

---

## Section 20. ConvNeXt settings and image cache (cells 49–50)

**Cell 49 (markdown):** one cache per image size, built only if missing, and it must match the current split. The
recovered subtype rows get their own small cache file.

### 1. Cell 50, lines 1–4 — Cache folders, pretrained switch, pad colour, normalisation

```python
convnext_cache_folders = {224: Path(r"D:\dermaxrai_cache"), 288: Path(r"D:\dermaxrai_cache_288")}
convnext_pretrained = True
convnext_pad_color = (124, 116, 104)
convnext_normalization = transforms.Normalize([0.485, 0.456, 0.406], [0.229, 0.224, 0.225])
```


- **Explanation:**
  - The caches live on drive `D:` (one folder for 224 px, one for 288 px).
  - `convnext_pretrained = False` is only for quick code tests.
  - The padding colour and ImageNet normalisation are the same as in the backend (Part 3, item 3).
- **Note:** `D:\…` is a Windows path; on another machine these folders must be changed.

### 2. Cell 50, lines 7–8 — `pad_to_square`

```python
def pad_to_square(image, size=224):
    return ImageOps.pad(image, (size, size), method=Image.Resampling.BILINEAR, color=convnext_pad_color)
```


- **Explanation:** The ConvNeXt resize: fit the longer side to `size` and pad the rest. This is exactly the
  backend's `preprocess` before normalisation (Part 3, item 13).

### 3. Cell 50, lines 11–23 — `build_image_cache`

```python
def build_image_cache(rows, folder, name, size):
    filenames = rows["filename"].tolist()
    array = np.lib.format.open_memmap(folder / (name + ".npy"), mode="w+", dtype=np.uint8,
                                      shape=(len(filenames), size, size, 3))

    def fill(index):
        array[index] = np.asarray(pad_to_square(load_image(filenames[index]), size).convert("RGB"), dtype=np.uint8)

    with ThreadPoolExecutor(max_workers=12) as pool:
        list(tqdm(pool.map(fill, range(len(filenames))), total=len(filenames), desc=f"Caching {name} ({size} px)"))
    array.flush()
    del array
    pd.Series(filenames).to_csv(folder / (name + "_files.csv"), index=False)
```


- **How it works:**
  - `np.lib.format.open_memmap` creates a `.npy` file on disk of shape `(images, size, size, 3)` and maps it into
    memory, so the array can be filled without holding 7 GB in RAM.
  - `fill(index)` loads one image with the training colour handling, pads it and writes its pixels into row `index`.
  - 12 threads fill rows in parallel (decoding JPEGs releases Python's lock, so threads help).
  - `flush()` writes everything to disk. The list of filenames, in row order, is saved next to it.
- **Why:** Training reads a ready 224 × 224 array instead of decoding and resizing a full photo every epoch.

### 4. Cell 50, lines 26–45 — `load_convnext_cache`

```python
def load_convnext_cache(size):
    folder = convnext_cache_folders[size]
    folder.mkdir(parents=True, exist_ok=True)
    parts = [("train", training_pool), ("validation", full_validation_data)]
    if len(extra_training_rows):
        parts.append(("train_extra_synonyms", extra_training_rows))
    location = {}
    for name, rows in parts:
        files = folder / (name + "_files.csv")
        if not files.exists():
            build_image_cache(rows, folder, name, size)
        elif pd.read_csv(files, keep_default_na=False).iloc[:, 0].tolist() != rows["filename"].tolist():
            if name != "train_extra_synonyms":
                raise ValueError(f"Cache does not match the current split: {folder / name}")
            build_image_cache(rows, folder, name, size)
        array = np.load(folder / (name + ".npy"), mmap_mode="r")
        assert array.shape[1:] == (size, size, 3)
        for position, filename in enumerate(rows["filename"]):
            location[filename] = (array, position)
    return location
```


- **Explanation:** Returns a dictionary from each filename to `(array, row)` across the training, validation and
  subtype caches.
- **How it works:**
  - Missing caches are built.
  - An existing cache's filename list must equal the current rows exactly. A changed training or validation cache
    stops the run; the small subtype cache is simply rebuilt.
  - `np.load(..., mmap_mode="r")` opens the file read-only without loading it, so only the rows used are read from
    disk.
- **Why:** `training_pool` and `full_validation_data` never change (section 10 leaves them alone), so the expensive
  caches stay valid across audit changes.

### 5. Cell 50, lines 48–56 — Training augmentation

```python
def convnext_training_transform(size):
    return transforms.Compose([
        transforms.RandomHorizontalFlip(),
        transforms.RandomRotation(10, interpolation=transforms.InterpolationMode.BILINEAR, expand=True, fill=convnext_pad_color),
        transforms.Resize((size, size)),
        transforms.ColorJitter(brightness=0.1, contrast=0.1),
        transforms.ToTensor(),
        convnext_normalization,
    ])
```


- **How it works:** Random horizontal flip; rotation up to ±10° with `expand=True` (the canvas grows so corners are
  not cut, filled with the pad colour); resize back to `size × size`; brightness and contrast ±10%; tensor; normalise.
- **Why:** Mild changes only. The cell 48 markdown records that stronger augmentation scored lower.

### 6. Cell 50, line 59 — Validation transform

```python
convnext_validation_transform = transforms.Compose([transforms.ToTensor(), convnext_normalization])
```


- **Explanation:** Cached images are already padded and resized, so validation only converts and normalises.

### 7. Cell 50, lines 62–64 — Transform for images read from disk

```python
def convnext_file_transform(size):
    # For images read from disk (official set, single image): same padding as the cache.
    return transforms.Compose([lambda image: pad_to_square(image, size), transforms.ToTensor(), convnext_normalization])
```


- **Explanation:** For images not in the cache (the official set, a single photo): pad, convert, normalise, the same
  as the cache path and the backend.

### 8. Cell 50, lines 67–83 — `CachedSkinDataset`

```python
class CachedSkinDataset(Dataset):
    def __init__(self, rows, transform, location, with_index=False):
        self.rows = rows.reset_index(drop=True)
        self.transform = transform
        self.labels = [label_numbers[label] for label in self.rows["label"]]
        self.locations = [location[name] for name in self.rows["filename"]]
        self.with_index = with_index

    def __len__(self):
        return len(self.rows)

    def __getitem__(self, index):
        array, position = self.locations[index]
        image = self.transform(Image.fromarray(np.array(array[position])))
        if self.with_index:
            return image, self.labels[index], index
        return image, self.labels[index]
```


- **How it works:**
  - Stores each row's class number and cache location once.
  - `__getitem__` copies the row out of the memory map (`np.array(...)`) and turns it into a PIL image for the
    transforms.
  - Returns `(image, label)`, or `(image, label, index)` when `with_index` is set (for distillation).

## Section 21. Models, prediction and the training function (cells 51–52)

**Cell 51 (markdown):** `make_convnext` builds torchvision ConvNeXt-Tiny or any `timm` model; `fit_convnext` is the
single training loop used by every run and every cross-validation fold; a run whose model file exists is skipped;
`data="cleaned"` runs pick their best epoch on the clean validation set.

### 9. Cell 52, lines 1–9 — `make_convnext`

```python
def make_convnext(architecture, pretrained, drop_path=0.3):
    if architecture == "convnext_tiny":
        network = convnext_tiny(weights=ConvNeXt_Tiny_Weights.IMAGENET1K_V1 if pretrained else None,
                                stochastic_depth_prob=drop_path)
        network.classifier[2] = nn.Linear(network.classifier[2].in_features, len(class_names))
    else:
        import timm
        network = timm.create_model(architecture, pretrained=pretrained, num_classes=len(class_names), drop_path_rate=drop_path)
    return network.to(device).to(memory_format=torch.channels_last)
```


- **How it works:**
  - `"convnext_tiny"` builds torchvision's version (ImageNet-1K weights) and replaces the last classifier layer with a
    20-output layer.
  - Any other name goes to `timm.create_model`, which downloads pretrained weights when asked and builds a 20-class
    head.
  - `drop_path_rate` / `stochastic_depth_prob` set *drop-path*: during training each residual block is skipped at
    random (up to 30% in the deepest blocks), a regulariser for deep networks.
  - `channels_last` stores image tensors as height × width × channels in memory, which GPU convolution kernels run
    faster on, especially with float16.
- **Example:** `"convnext_base.fb_in22k_ft_in1k"` is ConvNeXt-Base pretrained by Facebook on ImageNet-22K (14 million
  images, about 22,000 classes) and then fine-tuned on ImageNet-1K.

### 10. Cell 52, lines 12–19 — `load_convnext_run`

```python
def load_convnext_run(name):
    checkpoint = torch.load(name + "_model.pth", map_location=device, weights_only=True)
    assert checkpoint["classes"] == class_names
    network = make_convnext(checkpoint.get("architecture", "convnext_tiny"), pretrained=False,
                            drop_path=checkpoint.get("drop_path", 0.3))
    network.load_state_dict(checkpoint["weights"])
    network.eval()
    return network, checkpoint
```


- **Explanation:** Rebuilds a saved run's network with its architecture and drop-path rate, loads its weights and
  switches it to evaluation mode. Old checkpoints without `architecture` are taken to be ConvNeXt-Tiny.

### 11. Cell 52, lines 22–37 — `predict_probabilities` (notebook version)

```python
def predict_probabilities(network, loader, flip=False):
    network.eval()
    probabilities, actual, total_loss = [], [], 0.0
    with torch.no_grad():
        for images, labels in loader:
            images = images.to(device, non_blocking=True)
            if flip:
                images = torch.flip(images, dims=[3])
            images = images.to(memory_format=torch.channels_last)
            labels = labels.to(device)
            with torch.autocast(device.type, dtype=torch.float16, enabled=device.type == "cuda"):
                outputs = network(images)
            total_loss += nn.functional.cross_entropy(outputs.float(), labels, reduction="sum").item()
            probabilities.append(torch.softmax(outputs.float(), 1).cpu())
            actual += labels.tolist()
    return torch.cat(probabilities).numpy(), np.array(actual), total_loss / len(actual)
```


- **How it works:**
  - Like the backend's version (Part 3, item 19), for one network but over a `DataLoader`.
  - Can flip each batch left to right (`dims=[3]` is the width axis), for *test-time augmentation*.
  - Returns probabilities, true labels and mean loss.
  - `non_blocking=True` lets the copy to the GPU overlap with other work.

### 12. Cell 52, lines 40–55 — `convnext_validation_probabilities`

```python
def convnext_validation_probabilities(name, flip=False):
    """Full-validation probabilities of a saved run; saved next to the model and reused."""
    saved = Path(name + ("_flip" if flip else "") + "_validation_probabilities.npy")
    if saved.exists():
        probabilities = np.load(saved)
        if probabilities.shape == (len(full_validation_data), len(class_names)):
            return probabilities
    network, checkpoint = load_convnext_run(name)
    location = load_convnext_cache(checkpoint.get("image_size", 224))
    loader = DataLoader(CachedSkinDataset(full_validation_data, convnext_validation_transform, location), batch_size=32)
    probabilities = predict_probabilities(network, loader, flip=flip)[0]
    np.save(saved, probabilities)
    del network
    if device.type == "cuda":
        torch.cuda.empty_cache()
    return probabilities
```


- **Explanation:** Returns a run's probabilities on the 9,195 validation images, computing them once and saving them
  as `<run>[_flip]_validation_probabilities.npy`.
- **Why:** Ensembles and reports then take seconds instead of a full model pass each time. A saved file of the wrong
  shape is ignored.

### 13. Cell 52, lines 58–62 — `as_predictions`

```python
def as_predictions(probabilities):
    predictions = full_validation_data.copy()
    predictions["predicted_label"] = [class_names[number] for number in probabilities.argmax(1)]
    predictions["correct"] = predictions["label"] == predictions["predicted_label"]
    return predictions
```


- **Explanation:** Turns a probability matrix into the validation table with `predicted_label` and `correct` columns,
  the format `score_views` expects.

### 14. Cell 52, lines 65–68 — `capped_training_rows`

```python
def capped_training_rows(pool, cap, cap_seed=42):
    order = pd.Series(np.random.default_rng(cap_seed).random(len(pool)))
    rank = order.groupby(pool["group"].to_numpy()).rank(method="first").to_numpy()
    return pool[(pool["source"] != "youtube").to_numpy() | (rank <= cap)]
```


- **How it works:** Gives every row a seeded random number, ranks rows inside each group, and keeps all non-YouTube
  rows plus at most `cap` rows of each YouTube video.
- **Why:** Some videos have hundreds of nearly identical frames; capping them stops one video from dominating a class.

### 15. Cell 52, lines 71–80 — `convnext_training_rows`

```python
def convnext_training_rows(data):
    if data == "original":
        return training_pool
    if data == "cap16":            # at most 16 frames per YouTube video
        return capped_training_rows(training_pool, 16)
    if data == "no_youtube":
        return training_pool[training_pool["source"] != "youtube"]
    if data == "cleaned":          # section 10
        return pd.concat([clean_training_pool, extra_training_rows], ignore_index=True)
    raise ValueError("Unknown data choice: " + data)
```


- **Explanation:** Maps a run's `data` choice to training rows: the original split, cap16, no YouTube at all, or the
  cleaned rows plus recovered subtypes from section 10.

### 16. Cell 52, lines 83–91 — `fit_convnext`: signature and check

```python
def fit_convnext(run, rows, selection_rows, location, architecture, batch=32, accumulate=1, epochs=6, image_size=224,
                 training_seed=42, drop_path=0.3, teacher=None, kd_temperature=2.0, kd_alpha=0.5,
                 selected_on="full", keep_epoch="best", checkpoint_details=None):
    """Train one ConvNeXt on rows and save it as <run>_model.pth.

    Every epoch is scored on selection_rows. keep_epoch="best" keeps the epoch with the highest macro F1 there;
    keep_epoch="last" keeps the final epoch, so the selection rows never choose the model (used by cross-validation)."""
    if keep_epoch not in ("best", "last"):
        raise ValueError('keep_epoch must be "best" or "last".')
```


- **Explanation:**
  - Trains one network on `rows`, scores every epoch on `selection_rows`, and saves `<run>_model.pth`.
  - `keep_epoch="best"` saves the epoch with the best macro F1.
  - `"last"` saves only the final epoch, so the scored rows never choose the model (cross-validation).
  - Parameters: batch size, gradient accumulation, epochs, image size, seed, drop-path and distillation.

### 17. Cell 52, lines 92–98 — Loaders and the weighted loss

```python
    torch.manual_seed(training_seed)
    loader = DataLoader(CachedSkinDataset(rows, convnext_training_transform(image_size), location,
                                          with_index=teacher is not None), batch_size=batch, shuffle=True)
    selection = DataLoader(CachedSkinDataset(selection_rows, convnext_validation_transform, location), batch_size=32)
    counts = rows["label"].value_counts()
    weights = torch.tensor([1 / math.sqrt(counts[name]) for name in class_names], dtype=torch.float32)
    loss_function = nn.CrossEntropyLoss(weight=(weights / weights.mean()).to(device), label_smoothing=0.1)
```


- **How it works:** Seeds PyTorch, builds a shuffled training loader with the augmentation and a plain loader for
  selection. Class weights are `1/√count`, normalised to mean 1, with label smoothing 0.1.
- **Example:** A class with 400 images gets weight ∝ 1/20 and one with 4,000 ∝ 1/63, so the rare class counts about
  3.2 times as much per image, not 10 times as with `1/count`.

### 18. Cell 52, lines 99–102 — Distillation targets

```python
    if teacher is not None:
        assert teacher.shape == (len(rows), len(class_names))
        soft_targets = torch.tensor(teacher, dtype=torch.float32) ** (1 / kd_temperature)
        soft_targets = (soft_targets / soft_targets.sum(1, keepdim=True)).to(device)
```


- **How it works:**
  - For *knowledge distillation*, a "teacher" probability matrix (one row per training image) is softened: raised to
    the power `1/T` (T = 2) and renormalised.
  - That equals dividing the teacher's logits by T, which spreads probability onto the runner-up classes the student
    can learn from.

### 19. Cell 52, lines 104–109 — Network, optimizer and step counts

```python
    network = make_convnext(architecture, pretrained=convnext_pretrained, drop_path=drop_path)
    head = [p for n, p in network.named_parameters() if n.startswith(("head.", "classifier."))]
    backbone = [p for n, p in network.named_parameters() if not n.startswith(("head.", "classifier."))]
    optimizer = torch.optim.AdamW([{"params": backbone, "lr": 1e-4}, {"params": head, "lr": 1e-3}], weight_decay=0.05)
    steps_per_epoch = math.ceil(len(loader) / accumulate)
    total_steps, warmup_steps = epochs * steps_per_epoch, steps_per_epoch
```


- **How it works:**
  - Parameters whose names start with `head.` (timm) or `classifier.` (torchvision) are the new head: learning rate
    1e-3.
  - Everything else is the pretrained backbone: 1e-4.
  - With `accumulate=2`, one optimizer step happens every two batches.
  - The warm-up is one epoch of steps.

### 20. Cell 52, lines 111–116 — Warm-up and cosine schedule

```python
    def factor(step):
        if step < warmup_steps:
            return (step + 1) / warmup_steps
        return 0.5 * (1 + math.cos(math.pi * (step - warmup_steps) / max(1, total_steps - warmup_steps)))

    scheduler = torch.optim.lr_scheduler.LambdaLR(optimizer, factor)
```


- **How it works:**
  - `LambdaLR` multiplies the base learning rates by `factor(step)`.
  - **Warm-up:** the factor rises linearly from `1/warmup` to 1.
  - **Afterwards:** half a cosine from 1 down to 0 at the last step: `0.5 × (1 + cos(π × progress))`.
- **Why:** Warm-up avoids large random updates to pretrained weights while the head is still random; cosine decay
  ends training with very small steps, so the last epoch is usually a good one to keep.

### 21. Cell 52, lines 117–118 — Gradient scaler and trackers

```python
    scaler = torch.amp.GradScaler(device.type, enabled=device.type == "cuda")
    run_history, best = [], -1
```


- **How it works:**
  - With float16, small gradients can round to zero.
  - `GradScaler` multiplies the loss by a large factor before `backward` and divides the gradients back before the
    step, skipping a step if they overflowed.
  - It is disabled off CUDA.

### 22. Cell 52, lines 119–143 — One epoch of training

```python
    for epoch in range(epochs):
        network.train()
        correct, seen = 0, 0
        optimizer.zero_grad()
        for batch_number, batch_data in enumerate(tqdm(loader, desc=f"{run} epoch {epoch + 1}")):
            images = batch_data[0].to(device, non_blocking=True).to(memory_format=torch.channels_last)
            labels = batch_data[1].to(device)
            with torch.autocast(device.type, dtype=torch.float16, enabled=device.type == "cuda"):
                outputs = network(images)
            outputs = outputs.float()
            loss = loss_function(outputs, labels)
            if teacher is not None:
                soft = nn.functional.kl_div(nn.functional.log_softmax(outputs / kd_temperature, 1),
                                            soft_targets[batch_data[2].to(device)], reduction="batchmean")
                loss = kd_alpha * loss + (1 - kd_alpha) * soft * kd_temperature ** 2
            scaler.scale(loss / accumulate).backward()
            if (batch_number + 1) % accumulate == 0 or batch_number + 1 == len(loader):
                scaler.unscale_(optimizer)
                torch.nn.utils.clip_grad_norm_(network.parameters(), 1.0)
                scaler.step(optimizer)
                scaler.update()
                optimizer.zero_grad()
                scheduler.step()
            correct += (outputs.argmax(1) == labels).sum().item()
            seen += len(labels)
```


- **How it works:** for each batch:
  1. move images (channels-last) and labels to the device;
  2. forward pass under float16 autocast; loss in float32;
  3. with a teacher, the loss is `α × cross-entropy + (1 − α) × T² × KL(student/T ‖ teacher)`; the `T²` keeps the
     soft part's gradients at a comparable size;
  4. divide the loss by `accumulate` and back-propagate;
  5. every `accumulate` batches (and at the last batch): unscale the gradients, clip them to length 1.0, apply,
     clear, and advance the schedule.
  - Training accuracy is counted on the augmented images.
- **Why:** Accumulating two batches of 16 behaves like one batch of 32 while needing only the GPU memory of 16
  ConvNeXt-Base images.

### 23. Cell 52, lines 144–153 — Scoring the epoch

```python
        probabilities, actual, validation_loss = predict_probabilities(network, selection)
        predicted = probabilities.argmax(1)
        row = {"epoch": epoch + 1, "training_accuracy": correct / seen,
               "validation_accuracy": accuracy_score(actual, predicted), "validation_loss": validation_loss,
               "macro_f1": f1_score(actual, predicted, average="macro"),
               "selected_on": selected_on}
        run_history.append(row)
        pd.DataFrame(run_history).to_csv(run + "_history.csv", index=False)
        print(f"{run} epoch {epoch + 1}: train acc {row['training_accuracy']:.3f} | val acc "
              f"{row['validation_accuracy']:.3f} | macro F1 {row['macro_f1']:.3f} | classes predicted {len(set(predicted))}")
```


- **Explanation:** Scores the selection rows, appends a history row and rewrites `<run>_history.csv`, then prints a
  one-line summary including how many classes were predicted at all.

### 24. Cell 52, lines 154–162 — Saving the kept epoch

```python
        improved = row["macro_f1"] > best
        best = max(best, row["macro_f1"])
        if (keep_epoch == "best" and improved) or (keep_epoch == "last" and epoch + 1 == epochs):
            torch.save({"weights": network.state_dict(), "classes": class_names, "epoch": epoch + 1,
                        "macro_f1": row["macro_f1"],
                        "selected_on": row["selected_on"], "architecture": architecture, "image_size": image_size,
                        "drop_path": drop_path, "training_seed": training_seed, **(checkpoint_details or {})},
                       run + "_model.pth")
            print("Saved best model" if keep_epoch == "best" else "Saved final epoch")
```


- **Explanation:** Saves the weights with `classes`, `epoch`, `macro_f1`, `selected_on`, `architecture`,
  `image_size`, `drop_path`, `training_seed` and any extra details.
- **Interaction:** `architecture`, `classes` and `image_size` are exactly the keys the backend's
  `DermaXRAIPredictor` reads (Part 3, items 16–18).

### 25. Cell 52, lines 163–165 — Freeing GPU memory

```python
    del network, optimizer
    if device.type == "cuda":
        torch.cuda.empty_cache()
```


- **Explanation:** Deletes the network and optimizer and empties PyTorch's GPU cache, so the next run in a queue
  starts with free memory.

### 26. Cell 52, lines 168–175 — `train_convnext_run`: skip existing runs, clear stale files

```python
def train_convnext_run(run, architecture, batch=32, accumulate=1, epochs=6, image_size=224, training_seed=42,
                       data="original", drop_path=0.3, reference_run="convnext_base_22k_v1",
                       teacher=None, kd_temperature=2.0, kd_alpha=0.5):
    if Path(run + "_model.pth").exists():
        print("Skipping (model file already exists, not overwriting):", run)
        return
    for stale in [Path(run + "_validation_probabilities.npy"), Path(run + "_flip_validation_probabilities.npy")]:
        stale.unlink(missing_ok=True)  # probabilities of an earlier model with this name
```


- **Explanation:** Never overwrites an existing model; deletes saved validation probabilities left by an earlier
  model of the same name.

### 27. Cell 52, lines 176–186 — Choosing rows and training

```python
    rows = convnext_training_rows(data)
    assert set(rows["label"]) == set(class_names) and not set(rows["group"]) & set(full_validation_data["group"])
    selection_rows = clean_validation_data if data == "cleaned" else full_validation_data
    location = load_convnext_cache(image_size)
    print(run, "|", architecture, "|", data, "data:", len(rows), "training images | best epoch picked on",
          "clean" if data == "cleaned" else "full", "validation")
    fit_convnext(run, rows, selection_rows, location, architecture, batch=batch, accumulate=accumulate, epochs=epochs,
                 image_size=image_size, training_seed=training_seed, drop_path=drop_path, teacher=teacher,
                 kd_temperature=kd_temperature, kd_alpha=kd_alpha, selected_on="clean" if data == "cleaned" else "full",
                 checkpoint_details={"data": data, "no_youtube": data == "no_youtube",
                                     "cap_per_video": 16 if data == "cap16" else None})
```


- **Explanation:**
  1. Gets the rows for the run's `data` choice.
  2. Checks that all classes are present and that no group is shared with validation.
  3. Picks the selection set: clean validation for cleaned runs, otherwise full validation.
  4. Opens the cache and calls `fit_convnext`.

### 28. Cell 52, lines 188–202 — Reporting the finished run

```python
    # Score the best epoch on the full validation set and on every view.
    checkpoint = torch.load(run + "_model.pth", map_location="cpu", weights_only=True)
    predictions = as_predictions(convnext_validation_probabilities(run))
    predictions.to_csv(run + "_validation_predictions.csv", index=False)
    predictions[~predictions["correct"]].to_csv(run + "_mistakes.csv", index=False)
    predictions.groupby(["source", "label"])["correct"].agg(["count", "mean"]).to_csv(run + "_source_scores.csv")
    report = classification_report(predictions["label"], predictions["predicted_label"], labels=class_names,
                                   output_dict=True, zero_division=0)
    pd.DataFrame(report).T.drop(index="accuracy", errors="ignore").to_csv(run + "_report.csv")
    summary = score_views(predictions).assign(run=run)
    if reference_run and reference_run != run and Path(reference_run + "_model.pth").exists():
        summary = pd.concat([summary, score_views(as_predictions(convnext_validation_probabilities(reference_run))).assign(run=reference_run)])
    summary.to_csv(run + "_summary.csv", index=False)
    print("Best epoch:", checkpoint["epoch"])
    print(summary.pivot(index="view", columns="run", values="macro_f1").to_string())
```


- **Explanation:** Scores the kept epoch on full validation: predictions, mistakes, per-source scores, the
  per-class report, and `score_views`, next to the reference run when it exists. Prints macro F1 per view and run.

## Section 22. Train ConvNeXt runs (cells 53–54)

**Cell 53 (markdown)** lists the runs with their macro F1 on the original validation set (table repeated in the
purpose section above) and the timing: one Base epoch takes 10–14 minutes on an RTX 4050 Laptop GPU. It recommends
training a cap16-style partner if the cleaned run wins.

### 29. Cell 54, lines 1–13 — The table of runs

```python
convnext_runs = {
    "convnext_tiny_v2": dict(architecture="convnext_tiny", batch=32),
    "convnext_tiny_v2_seed7": dict(architecture="convnext_tiny", batch=32, training_seed=7),
    "convnext_tiny_288_v1": dict(architecture="convnext_tiny", batch=32, image_size=288),
    "convnext_small_22k_v1": dict(architecture="convnext_small.fb_in22k_ft_in1k", batch=32),
    "convnext_base_22k_v1": dict(architecture="convnext_base.fb_in22k_ft_in1k", batch=16, accumulate=2),
    "convnext_base_22k_cap16_v1": dict(architecture="convnext_base.fb_in22k_ft_in1k", batch=16, accumulate=2, data="cap16"),
    "convnextv2_base_22k_v1": dict(architecture="convnextv2_base.fcmae_ft_in22k_in1k", batch=16, accumulate=2),
    "convnext_tiny_noyt_v1": dict(architecture="convnext_tiny", batch=32, data="no_youtube"),
    "convnext_small_22k_noyt_v1": dict(architecture="convnext_small.fb_in22k_ft_in1k", batch=32, data="no_youtube"),
    "convnext_small_22k_full_v1": dict(architecture="convnext_small.fb_in22k_ft_in1k", batch=32),
    "convnext_base_22k_cleandata_v1": dict(architecture="convnext_base.fb_in22k_ft_in1k", batch=16, accumulate=2, data="cleaned"),
}
```


- **Explanation:** Every run's settings in one dictionary. ConvNeXt-Base uses batch 16 with 2-step accumulation.
  `data` selects the training rows; `image_size=288` uses the second cache.

### 30. Cell 54, lines 14–23 — Training the queue

```python
runs_to_train = ["convnext_base_22k_cleandata_v1"]

for name in runs_to_train:
    try:
        train_convnext_run(name, **convnext_runs[name])
    except Exception:
        print("FAILED:", name)
        traceback.print_exc()
        if device.type == "cuda":
            torch.cuda.empty_cache()
```


- **How it works:** Trains each named run with `**settings` (dictionary entries become keyword arguments). A failure
  prints its traceback and the queue continues.
- **Note:** As saved, the queue holds only `convnext_base_22k_cleandata_v1`, which the markdown lists as "not run
  yet".

## Section 23. Evaluate one ConvNeXt run (cells 55–56)

### 31. Cell 56, lines 1–13 — Reports for one run

```python
evaluate_run = "convnext_base_22k_v1"

predictions = as_predictions(convnext_validation_probabilities(evaluate_run))
print(score_views(predictions).to_string(index=False))
report = classification_report(predictions["label"], predictions["predicted_label"], labels=class_names,
                               output_dict=True, zero_division=0)
report_table = pd.DataFrame(report).T.drop(index="accuracy", errors="ignore")
report_table.to_csv(evaluate_run + "_report.csv")
print(report_table.round(3).to_string())
predictions.to_csv(evaluate_run + "_validation_predictions.csv", index=False)
predictions[~predictions["correct"]].to_csv(evaluate_run + "_mistakes.csv", index=False)
predictions.groupby(["source", "label"])["correct"].agg(["count", "mean"]).to_csv(evaluate_run + "_source_scores.csv")
print(predictions.groupby("source")["correct"].agg(["count", "mean"]).round(3).to_string())
```


- **Explanation:** Works after a kernel restart: loads saved probabilities (or the model), prints `score_views` and
  the per-class report, and saves predictions, mistakes and per-source scores.

### 32. Cell 56, lines 15–21 — Confusion matrix

```python
matrix = confusion_matrix(predictions["label"], predictions["predicted_label"], labels=class_names)
plt.figure(figsize=(14, 11))
sns.heatmap(matrix, annot=True, fmt="d", cmap="Blues", xticklabels=class_names, yticklabels=class_names, annot_kws={"fontsize": 7})
plt.xlabel("Predicted diagnosis")
plt.ylabel("Dataset diagnosis")
plt.tight_layout()
plt.show()
```


- **Explanation:** As in section 17, for the ConvNeXt run.

## Section 24. Compare runs and ensembles (cells 57–58)

**Cell 57 (markdown):** probabilities are averaged; gains under about 0.01 macro F1 are noise because the same
validation set picked each run's epoch; the backend ensemble scores 0.6152 accuracy and 0.5671 macro F1; adding a
flip gave +0.001 F1 for twice the time.

### 33. Cell 58, lines 1–11 — Loading each run's probabilities

```python
ensemble_runs = ["convnext_base_22k_v1", "convnext_base_22k_cap16_v1"]
ensemble_combinations = [ensemble_runs]  # add more lists, e.g. ["convnext_tiny_v2", "convnext_tiny_v2_seed7"]
use_flip = False

available = [name for name in dict.fromkeys(ensemble_runs + sum(ensemble_combinations, []))
             if Path(name + "_model.pth").exists() or Path(name + "_validation_probabilities.npy").exists()]
run_probabilities = {}
for name in available:
    run_probabilities[name] = convnext_validation_probabilities(name)
    if use_flip:
        run_probabilities[name] = (run_probabilities[name] + convnext_validation_probabilities(name, flip=True)) / 2
```


- **How it works:**
  - `dict.fromkeys(...)` removes repeated names while keeping order; `sum(lists, [])` flattens a list of lists.
  - Runs without a model or saved probabilities are skipped.
  - With `use_flip`, each run's probabilities are the mean of the normal and flipped passes.

### 34. Cell 58, lines 13–23 — Scoring single runs and ensembles

```python
comparison = []
for names in [[name] for name in available] + ensemble_combinations:
    if all(name in run_probabilities for name in names):
        averaged = sum(run_probabilities[name] for name in names) / len(names)
        comparison.append(score_views(as_predictions(averaged)).assign(models=" + ".join(names)))
    else:
        print("Skipped (missing run):", names)
if comparison:
    comparison = pd.concat(comparison)
    comparison.to_csv("convnext_comparison.csv", index=False)
    print(comparison.pivot(index="models", columns="view", values="macro_f1").to_string())
```


- **Explanation:** Scores every single run and every listed combination (the mean of their probability matrices) on
  all views, saves `convnext_comparison.csv` and prints macro F1 per model set and view.

## Section 25. Optional: weight soup and knowledge distillation (cells 59–60)

**Cell 59 (markdown):** both were tried and not kept: weight soup 0.512 macro F1, distillation 0.5065.

### 35. Cell 60, lines 1–4 — Switches

```python
run_weight_soup = False
soup_runs = ["convnext_tiny_v2", "convnext_tiny_v2_seed7"]
run_distillation = False
teacher_runs = ["convnext_tiny_v2", "convnext_tiny_v2_seed7"]
```


- **Explanation:** Both experiments are off.

### 36. Cell 60, lines 6–16 — Weight soup

```python
if run_weight_soup:
    states = [torch.load(name + "_model.pth", map_location="cpu", weights_only=True) for name in soup_runs]
    soup_weights = {key: (sum(state["weights"][key] for state in states) / len(states)
                          if states[0]["weights"][key].is_floating_point() else states[0]["weights"][key])
                    for key in states[0]["weights"]}
    soup = make_convnext(states[0].get("architecture", "convnext_tiny"), pretrained=False)
    soup.load_state_dict(soup_weights)
    location = load_convnext_cache(states[0].get("image_size", 224))
    loader = DataLoader(CachedSkinDataset(full_validation_data, convnext_validation_transform, location), batch_size=32)
    print("Weight soup:")
    print(score_views(as_predictions(predict_probabilities(soup, loader)[0])).to_string(index=False))
```


- **How it works:**
  - A *weight soup* averages the weights of several fine-tuned models of the same architecture into one model.
  - Floating-point tensors are averaged; integer tensors (counters) are copied from the first.
  - The soup is scored on full validation.
- **Why:** One model at the cost of one, if the runs are similar enough to average.

### 37. Cell 60, lines 18–28 — Distillation

```python
if run_distillation:
    location = load_convnext_cache(224)
    plain_loader = DataLoader(CachedSkinDataset(training_pool, convnext_validation_transform, location), batch_size=32)
    teacher_probabilities = 0
    for name in teacher_runs:
        network, _ = load_convnext_run(name)
        teacher_probabilities = teacher_probabilities + predict_probabilities(network, plain_loader)[0] / len(teacher_runs)
        del network
    np.save("teacher_train_probabilities.npy", teacher_probabilities.astype(np.float32))
    train_convnext_run("convnext_tiny_kd_v1", architecture="convnext_tiny", batch=32, training_seed=11,
                       teacher=teacher_probabilities, kd_temperature=2.0, kd_alpha=0.5)
```


- **How it works:** Computes the teacher runs' averaged probabilities on every training image (without
  augmentation), saves them, and trains a ConvNeXt-Tiny student with those soft targets (`teacher=`).

## Section 26. Optional: predict official images or one image (cells 61–62)

**Cell 61 (markdown):** the backend uses the same preprocessing; probabilities are not calibrated medical
confidence.

### 38. Cell 62, lines 1–3 — Switches and the ensemble

```python
predict_official_with_convnext = False
new_image_filename = ""
prediction_runs = ["convnext_base_22k_v1", "convnext_base_22k_cap16_v1"]
```


- **Explanation:** The prediction ensemble is the same two runs the backend loads.

### 39. Cell 62, lines 6–15 — `ensemble_probabilities`

```python
def ensemble_probabilities(images_pil):
    total = 0
    for name in prediction_runs:
        network, checkpoint = load_convnext_run(name)
        transform = convnext_file_transform(checkpoint.get("image_size", 224))
        batch = torch.stack([transform(image) for image in images_pil]).to(device).to(memory_format=torch.channels_last)
        with torch.no_grad():
            total = total + network(batch).float().softmax(dim=1).cpu().numpy()
        del network
    return total / len(prediction_runs)
```


- **Explanation:** For a list of PIL images, loads each run, pads and normalises the images at its size, and averages
  the softmax outputs. Loading the networks inside the function keeps only one in memory at a time.
- **Interaction:** This is the notebook's equivalent of `DermaXRAIPredictor.predict_probabilities` (Part 3).

### 40. Cell 62, lines 18–41 — Predicting the official set

```python
if predict_official_with_convnext:
    official_results = official_data.copy()
    official_results["image_status"] = official_checks["status"].to_numpy()
    official_results["predicted_label"] = pd.Series([None] * len(official_results), dtype="object")
    official_results["probability"] = np.nan
    networks = [load_convnext_run(name) for name in prediction_runs]
    with torch.no_grad():
        for start in tqdm(range(0, len(official_results), 32), desc="Official predictions"):
            batch = official_results.iloc[start:start + 32]
            batch = batch[batch["image_status"] == "ok"]
            if len(batch) == 0:
                continue
            images = [load_image(name) for name in batch["filename"]]
            total = 0
            for network, checkpoint in networks:
                transform = convnext_file_transform(checkpoint.get("image_size", 224))
                tensor = torch.stack([transform(image) for image in images]).to(device).to(memory_format=torch.channels_last)
                total = total + network(tensor).float().softmax(dim=1).cpu().numpy()
            total /= len(networks)
            official_results.loc[batch.index, "predicted_label"] = [class_names[number] for number in total.argmax(1)]
            official_results.loc[batch.index, "probability"] = total.max(1)
    official_results.to_csv("convnext_ensemble_official_predictions.csv", index=False)
    print("Official rows saved:", len(official_results))
    del networks
```


- **Explanation:** Like section 18, but with both networks loaded once and their probabilities averaged per batch.
  Saved as `convnext_ensemble_official_predictions.csv`.

### 41. Cell 62, lines 43–47 — Predicting one file

```python
if new_image_filename:
    image_path = Path(new_image_filename).expanduser().resolve()
    probabilities = ensemble_probabilities([load_image(image_path)])[0]
    top = probabilities.argsort()[::-1][:5]
    print(pd.DataFrame({"diagnosis": [class_names[number] for number in top], "probability": probabilities[top].round(4)}))
```


- **Explanation:** Prints the five most likely diagnoses for `new_image_filename`. `argsort()[::-1]` reverses the
  ascending order.

## Section 27. Cross-validation (5 folds) (cells 63–64)

**Cell 63 (markdown)** explains why: in sections 22–24 one validation set both picks the epoch and gives the score.
Here a recipe is trained 5 times, each image is held out exactly once, and the model never sees its held-out images.
Folds keep groups and near-duplicate clusters together. `cv_keep_epoch = "last"` stops the held-out fold from
choosing the model. Quote the mean and spread of "clean, max 5 per group". Cost: about 1–1.5 hours per Base fold on
an RTX 4050 Laptop, 5–7 hours in all.

### 42. Cell 64, lines 1–8 — Settings

```python
cv_recipe = "convnext_base_22k_v1"   # a run from section 22; its architecture, batch size and image size are reused
cv_name = "cv5_convnext_base_22k_v1"
cv_data = "cleaned"                  # None uses the recipe's data; or "original", "cap16", "no_youtube", "cleaned"
cv_folds = 5
cv_seed = 42
cv_folds_to_train = list(range(cv_folds))  # e.g. [0, 1] to train two folds in this session
cv_keep_epoch = "last"               # "last" never lets the held-out fold choose the model; "best" does (optimistic)
cv_epochs = None                     # None uses the recipe's number of epochs
```


- **Explanation:** The recipe to reuse, the name of the experiment, its data choice (cleaned by default), 5 folds,
  seed 42, which folds to train in this session, which epoch to keep and an optional epoch override.

### 43. Cell 64, lines 11–13 — `cv_flag`

```python
def cv_flag(rows, column):
    """Section 10 flags that do not depend on the split (the copy flags do, so they are not used here)."""
    return flagged(rows, column) if len(rows) else np.zeros(0, dtype=bool)
```


- **Explanation:** Looks up a section 10 flag, handling empty tables.
- **Why:** Only flags that do not depend on the fixed split are used; "copy of validation" has no meaning when every
  image is held out once.

### 44. Cell 64, lines 16–24 — `make_cv_folds`: nodes of a graph

```python
def make_cv_folds():
    """Assign every image to a fold. Groups joined by a near-duplicate cluster count as one unit."""
    rows = pd.concat([training_pool, full_validation_data], ignore_index=True)
    assert not rows["filename"].duplicated().any() and not rows["pixel_hash"].duplicated().any()
    extra = extra_training_rows
    everything = pd.concat([rows[["filename", "group"]], extra[["filename", "group"]]], ignore_index=True)
    cluster = pd.to_numeric(everything["filename"].map(flags["dup_cluster"]), errors="coerce").fillna(-1).astype(int)
    group_nodes = {name: number for number, name in enumerate(everything["group"].unique())}
    cluster_nodes = {name: number + len(group_nodes) for number, name in enumerate(cluster[cluster >= 0].unique())}
```


- **How it works:**
  - Puts training and validation together, asserting no repeated file or pixel hash.
  - Adds the subtype rows.
  - Reads each image's near-duplicate cluster from the flags (−1 when none).
  - Every group and every cluster becomes a node number.

### 45. Cell 64, lines 25–33 — `make_cv_folds`: joining groups through clusters

```python
    linked = (cluster >= 0).to_numpy()
    edges_from = everything["group"].map(group_nodes).to_numpy()[linked]
    edges_to = cluster[linked].map(cluster_nodes).to_numpy()
    node_count = len(group_nodes) + len(cluster_nodes)
    graph = coo_matrix((np.ones(len(edges_from)), (edges_from, edges_to)), shape=(node_count, node_count))
    component = connected_components(graph, directed=False)[1]
    unit = component[everything["group"].map(group_nodes).to_numpy()]
    rows["cv_unit"] = unit[:len(rows)]
    extra = extra.assign(cv_unit=unit[len(rows):])
```


- **How it works:** Each image in a cluster links its group's node to its cluster's node. Connected components of
  that graph are *CV units*: groups that share a near-duplicate end up in one unit.
- **Example:** If a DermNet image and an ISIC image show the same lesion, their two groups become one unit and are
  always in the same fold.

### 46. Cell 64, lines 35–39 — `make_cv_folds`: assigning folds

```python
    splitter = StratifiedGroupKFold(n_splits=cv_folds, shuffle=True, random_state=cv_seed)
    rows["fold"] = -1
    for fold, (_, held_out) in enumerate(splitter.split(rows, rows["label"], rows["cv_unit"])):
        rows.loc[held_out, "fold"] = fold
    return rows, extra
```


- **How it works:** `StratifiedGroupKFold` with the CV units as groups; each image's fold is the one in which it is
  held out.

### 47. Cell 64, lines 42–64 — `cv_fold_rows`

```python
def cv_fold_rows(fold, data):
    """Training rows and held-out rows of one fold."""
    held_out = cv_rows[cv_rows["fold"] == fold].reset_index(drop=True)
    pool = cv_rows[cv_rows["fold"] != fold].reset_index(drop=True)
    if data == "original":
        training = pool
    elif data == "cap16":
        training = capped_training_rows(pool, 16)
    elif data == "no_youtube":
        training = pool[pool["source"] != "youtube"]
    elif data == "cleaned":
        noisy = np.zeros(len(pool), dtype=bool)
        for column in ["generic_caption_frame", "dup_label_conflict", "likely_wrong_label"]:
            noisy |= cv_flag(pool, column)
        extra = cv_extra_rows[~cv_extra_rows["cv_unit"].isin(held_out["cv_unit"])]
        training = pd.concat([pool[~noisy], extra], ignore_index=True)
    else:
        raise ValueError("Unknown data choice: " + data)
    training = training.drop(columns=["cv_unit", "fold"], errors="ignore").reset_index(drop=True)
    assert not set(training["group"]) & set(held_out["group"])
    assert not set(training["pixel_hash"]) & set(held_out["pixel_hash"])
    assert set(training["label"]) == set(class_names)
    return training, held_out
```


- **Explanation:** returns one fold's training rows and held-out rows.
  - With `"cleaned"`, training drops generic frames, label conflicts and likely wrong labels, and adds subtype rows
    whose unit is not held out.
  - Asserts no shared group or pixel hash, and that all 20 classes are present.

### 48. Cell 64, lines 67–87 — `cv_score_views`

```python
def cv_score_views(predictions):
    """Accuracy and macro F1 on the views of section 10, using only flags that do not depend on the split."""
    clean = np.ones(len(predictions), dtype=bool)
    for column in ["generic_caption_frame", "dup_label_conflict", "duplicate_extra"]:
        clean &= ~cv_flag(predictions, column)
    order = pd.Series(np.random.default_rng(0).random(len(predictions)))
    rank = order[clean].groupby(predictions.loc[clean, "group"].to_numpy()).rank(method="first")
    capped = clean & np.isin(np.arange(len(predictions)), rank[rank <= 5].index)
    views = [("original validation", np.ones(len(predictions), dtype=bool)),
             ("without youtube", (predictions["source"] != "youtube").to_numpy()),
             ("youtube only", (predictions["source"] == "youtube").to_numpy()),
             ("clean validation", clean),
             ("clean, max 5 per group", capped)]
    table = []
    for view, mask in views:
        part = predictions[mask]
        table.append({"view": view, "images": len(part),
                      "accuracy": round(accuracy_score(part["label"], part["predicted_label"]), 4),
                      "macro_f1": round(f1_score(part["label"], part["predicted_label"], labels=class_names,
                                                 average="macro", zero_division=0), 4)})
    return pd.DataFrame(table)
```


- **Explanation:** Like `score_views` (section 10), but the clean view is recomputed from split-independent flags,
  and the max-5-per-group sample is drawn inside the given predictions.

### 49. Cell 64, lines 90–104 — `cv_fold_probabilities`

```python
def cv_fold_probabilities(fold, held_out, location):
    run = f"{cv_name}_fold{fold}"
    saved = Path(run + "_validation_probabilities.npy")
    if saved.exists():
        probabilities = np.load(saved)
        if probabilities.shape == (len(held_out), len(class_names)):
            return probabilities
    network, checkpoint = load_convnext_run(run)
    loader = DataLoader(CachedSkinDataset(held_out, convnext_validation_transform, location), batch_size=32)
    probabilities = predict_probabilities(network, loader)[0]
    np.save(saved, probabilities)
    del network
    if device.type == "cuda":
        torch.cuda.empty_cache()
    return probabilities
```


- **Explanation:** Held-out probabilities of one fold model, cached in `<cv_name>_fold<k>_validation_probabilities.npy`.

### 50. Cell 64, lines 107–111 — Recipe settings

```python
cv_settings = dict(convnext_runs[cv_recipe])
cv_data_choice = cv_data or cv_settings.get("data", "original")
cv_settings.pop("data", None)
if cv_epochs is not None:
    cv_settings["epochs"] = cv_epochs
```


- **How it works:** Copies the recipe's settings, takes its data choice unless `cv_data` overrides it, and removes
  `data` (not a parameter of `fit_convnext`).

### 51. Cell 64, lines 112–116 — Making and showing the folds

```python
cv_rows, cv_extra_rows = make_cv_folds()
cv_fold_table = cv_rows.groupby("fold").agg(images=("filename", "size"), groups=("group", "nunique"),
                                         youtube=("source", lambda s: int((s == "youtube").sum())))
print("Recipe:", cv_recipe, "|", cv_data_choice, "data | keep", cv_keep_epoch, "epoch")
print(cv_fold_table.to_string())
```


- **Explanation:** Builds the folds and prints images, groups and YouTube images per fold.

### 52. Cell 64, lines 117–123 — Freezing the fold assignment

```python
cv_assignment = pd.DataFrame({"filename": cv_rows["filename"], "fold": cv_rows["fold"]}).astype(str)
cv_assignment_path = Path(cv_name + "_folds.csv")
if cv_assignment_path.exists():
    if not pd.read_csv(cv_assignment_path, dtype=str, keep_default_na=False).equals(cv_assignment):
        raise ValueError(f"The folds of {cv_name} changed (data, cv_folds or cv_seed). Use a new cv_name.")
else:
    cv_assignment.to_csv(cv_assignment_path, index=False)
```


- **Explanation:** Saves the fold of every image the first time. Later, if the folds differ (data, fold count or seed
  changed), the cell stops rather than mixing incompatible folds.

### 53. Cell 64, line 124 — Opening the cache

```python
cv_location = load_convnext_cache(cv_settings.get("image_size", 224))
```


- **Explanation:** The same caches as the fixed split, because the CV rows are the same images.

### 54. Cell 64, lines 126–143 — Training the folds

```python
for fold in cv_folds_to_train:
    run = f"{cv_name}_fold{fold}"
    if Path(run + "_model.pth").exists():
        print("Skipping (model file already exists, not overwriting):", run)
        continue
    Path(run + "_validation_probabilities.npy").unlink(missing_ok=True)
    training, held_out = cv_fold_rows(fold, cv_data_choice)
    print(run, "|", len(training), "training images |", len(held_out), "held-out images")
    try:
        fit_convnext(run, training, held_out, cv_location, selected_on=f"fold {fold}", keep_epoch=cv_keep_epoch,
                     checkpoint_details={"data": cv_data_choice, "cv_name": cv_name, "cv_fold": fold, "cv_folds": cv_folds,
                                         "cv_seed": cv_seed, "keep_epoch": cv_keep_epoch}, **cv_settings)
    except Exception:
        print("FAILED:", run)
        traceback.print_exc()
        Path(run + "_model.pth").unlink(missing_ok=True)  # never leave a half-trained fold behind
        if device.type == "cuda":
            torch.cuda.empty_cache()
```


- **Explanation:** Trains each requested fold with `fit_convnext`, skipping finished ones. A crash deletes the
  partly written model file, so it is never mistaken for a finished fold.

### 55. Cell 64, lines 145–157 — Out-of-fold predictions

```python
# Out-of-fold predictions and scores of every finished fold.
cv_fold_scores, cv_out_of_fold = [], []
for fold in range(cv_folds):
    if not Path(f"{cv_name}_fold{fold}_model.pth").exists():
        continue
    held_out = cv_fold_rows(fold, cv_data_choice)[1]
    probabilities = cv_fold_probabilities(fold, held_out, cv_location)
    predictions = held_out.drop(columns=["cv_unit"]).copy()
    predictions["predicted_label"] = [class_names[number] for number in probabilities.argmax(1)]
    predictions["correct"] = predictions["label"] == predictions["predicted_label"]
    predictions["predicted_probability"] = probabilities.max(1).round(4)
    cv_out_of_fold.append(predictions)
    cv_fold_scores.append(cv_score_views(predictions).assign(fold=fold))
```


- **Explanation:** For every finished fold, predicts its held-out images and scores them on all views.
- **Why:** *Out-of-fold* predictions come from a model that never trained on those images, so together they score the
  recipe on every image once.

### 56. Cell 64, lines 159–176 — Summary across folds

```python
if not cv_fold_scores:
    print("No finished folds yet.")
else:
    cv_fold_scores = pd.concat(cv_fold_scores, ignore_index=True)
    cv_out_of_fold = pd.concat(cv_out_of_fold, ignore_index=True)
    cv_fold_scores.to_csv(cv_name + "_fold_scores.csv", index=False)
    cv_out_of_fold.to_csv(cv_name + "_out_of_fold_predictions.csv", index=False)
    cv_summary = cv_fold_scores.groupby("view", sort=False).agg(
        folds=("fold", "size"), accuracy_mean=("accuracy", "mean"), accuracy_std=("accuracy", "std"),
        macro_f1_mean=("macro_f1", "mean"), macro_f1_std=("macro_f1", "std")).round(4)
    cv_pooled = cv_score_views(cv_out_of_fold.reset_index(drop=True)).set_index("view")
    cv_summary["pooled_images"] = cv_pooled["images"]
    cv_summary["pooled_accuracy"] = cv_pooled["accuracy"]
    cv_summary["pooled_macro_f1"] = cv_pooled["macro_f1"]
    cv_summary.to_csv(cv_name + "_summary.csv")
    print("Finished folds:", sorted(cv_fold_scores["fold"].unique().tolist()), "of", cv_folds)
    print(cv_fold_scores.pivot(index="fold", columns="view", values="macro_f1").to_string())
    print(cv_summary.to_string())
```


- **Explanation:** Saves per-fold scores and all out-of-fold predictions; computes the mean and standard deviation of
  accuracy and macro F1 per view, plus one *pooled* score over all out-of-fold predictions together.
- **Note:** No cross-validation results are recorded in the repository yet; the folds take 5–7 GPU hours to train.
