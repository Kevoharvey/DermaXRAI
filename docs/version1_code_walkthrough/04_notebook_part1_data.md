# Part 4. Notebook `model/mainmodel.ipynb`, Part 1: data (sections 1–11)

## Purpose

- **Role:** turns the raw Derm1M tables and images into clean training and validation sets for 20 diagnoses.
- **Used by:** both model families (Part 2: Swin-T / ResNet18, Part 3: ConvNeXt) start from its output.
- **Run order:** it must run first, from top to bottom.

| | |
|---|---|
| Cells | 0–30 (17 code cells, 14 markdown cells) |
| Inputs | `Derm1M_v2_pretrain.csv` (training manifest), `Derm1M_v2_validation.csv` (the dataset's own "official" set, which has no labels), the image folders, `image_color_audit.csv`, the saved split `dropout_040_run_training.csv` / `_validation.csv`, `data_audit/image_flags.csv` |
| Main outputs (Python variables) | `class_names`, `label_numbers`, `training_pool` and `full_validation_data` (the fixed split), `clean_training_pool`, `extra_training_rows`, `training_rows`, `clean_validation_data`, `clean_validation_scored`, `score_views()`, `training_rows_for_epoch()` |
| Files written | `data_audit/image_flags.csv` (only when the audit is recomputed), `image_color_audit.csv` or `<run_name>_image_checks.csv` (only when image checks are recomputed) |

- **Cell numbers:** count every cell from 0, markdown included, as Jupyter stores them.
- **Line numbers:** inside the cell.
- **Markdown cells:** summarised at the start of each section rather than copied.

**Cell 0 (markdown)** is the notebook's title and map: Part 1 data (sections 1–11, always run), Part 2 Swin-Tiny /
ResNet18 (12–19), Part 3 ConvNeXt (20–27, the model the backend uses), Part 4 medicines (28, independent). It notes
that the official CSV has no labels, that validation scores are internal, and that the same validation set also
picks the best epoch, which is why section 27 adds cross-validation.

---

## Section 1. Import the libraries (cells 1–2)

### 1. Cell 2, lines 1–9 — Standard-library imports

```python
import io
import re
import math
import time
import random
import hashlib
import traceback
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
```


- **Explanation:**
  - `io` (bytes as files), `re` (regular expressions), `math`, `time`, `random` (seeding);
  - `hashlib` (pixel fingerprints), `traceback` (printing errors during training);
  - `Path` (file paths), `ThreadPoolExecutor` (reading images in parallel threads).

### 2. Cell 2, lines 11–17 — Data and image libraries

```python
import cv2
import numpy as np
import pandas as pd
import matplotlib.pyplot as plt
import seaborn as sns
from PIL import Image, ImageOps, ImageCms
from tqdm.auto import tqdm
```


- **Explanation:** OpenCV (`cv2`, used for denoising in Part 2), NumPy, pandas, Matplotlib and seaborn (plots),
  three Pillow modules, and `tqdm` progress bars (`tqdm.auto` picks a notebook widget or plain text automatically).

### 3. Cell 2, lines 19–24 — SciPy and scikit-learn

```python
from scipy.sparse import coo_matrix
from scipy.sparse.csgraph import connected_components
from sklearn.model_selection import StratifiedGroupKFold
from sklearn.preprocessing import StandardScaler
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import accuracy_score, balanced_accuracy_score, f1_score, classification_report, confusion_matrix
```


- **Explanation:**
  - `coo_matrix` and `connected_components` group near-duplicate images into clusters (section 10).
  - `StratifiedGroupKFold` splits data so that each fold keeps the class mix (*stratified*) and never splits a group
    (*group*).
  - `StandardScaler` and `LogisticRegression` are for the optional feature baseline (section 14).
  - The metrics: accuracy, balanced accuracy, F1, a per-class report and the confusion matrix.

### 4. Cell 2, lines 26–30 — PyTorch and torchvision

```python
import torch
from torch import nn
from torch.utils.data import Dataset, DataLoader, WeightedRandomSampler
from torchvision import transforms
from torchvision.models import resnet18, ResNet18_Weights, swin_t, Swin_T_Weights, convnext_tiny, ConvNeXt_Tiny_Weights
```


- **Explanation:**
  - `torch` and `nn`: layers and losses.
  - `Dataset`, `DataLoader`, `WeightedRandomSampler`: batching and balanced sampling.
  - `transforms`: image augmentation.
  - Three torchvision architectures with their ImageNet weights. `convnext_tiny` is imported, but the ConvNeXt models
    in Part 3 come from `timm` instead.

## Optional: log in to Hugging Face (cells 3–4)

> **Updated after commit `798a966`.** The login no longer asks for a pasted access token: it signs in through the
> browser, the same way as `EDANotebook.ipynb`. The excerpts below are the current code (notebook section 2a, with
> its switches in section 2), not the code at `798a966`, so their names are camelCase and their cell numbers differ.

**The section 2a markdown** explains the browser sign-in (a link and a short code, no token to create or paste), that
the login is cached on this machine and renewed automatically, and that Derm1M's access conditions must be accepted on
its dataset page first.

### 5. Section 2, settings cell — Login switches

```python
loginToHuggingFace = False                # Sign in to Hugging Face in the browser (section 2a).
forceNewLogin = False                     # Sign in again even if already logged in (section 2a).
```


- **Explanation:** Both are off by default; the login cell does nothing unless `loginToHuggingFace` is `True`.
  `forceNewLogin = True` signs in again even when this machine is already logged in (for example with another account).

### 6. Section 2a.1 — Browser sign-in and account check

```python
# Only when switched on: sign in through the browser, then check which account is signed in.
if loginToHuggingFace:
    from huggingface_hub import notebook_login, whoami

    # Show a link and a short code; open the link in the browser, sign in and
    # enter the code. The login is saved in the Hugging Face cache on this machine.
    notebook_login(skip_if_logged_in=not forceNewLogin)

    # Check the login worked by asking Hugging Face which account is signed in.
    try:
        print("Logged in to Hugging Face as:", whoami()["name"])
    except Exception as error:
        print("Hugging Face login did not complete:", error)
```


- **How it works:**
  - `notebook_login` shows a link and a short code; the user opens the link, signs in and enters the code.
  - The login is stored in the Hugging Face cache on this machine (not in the notebook, not in Git's credential store).
  - `skip_if_logged_in=not forceNewLogin` keeps an existing login unless a new one is asked for.
  - `whoami()` then asks Hugging Face which account is signed in, so a failed or cancelled login is printed instead of
    surfacing later as a download error.
- **Version:** the link-and-code sign-in needs `huggingface_hub` 2.5 or newer (`pip install -U "huggingface_hub>=2.5"`);
  older versions show a token box instead.
- **Why:** Derm1M is a *gated* dataset: downloads need an account that accepted its terms.

## Section 2. Choose the experiment (cells 5–6)

**Cell 5 (markdown)** explains each setting. Key points: Swin-T is the Part 2 default; `images_per_group` caps how
many images one source group gives per diagnosis per epoch; `balanced_sampling` draws every diagnosis equally often;
`adjust_for_class_frequency` corrects the predictions back to real class frequencies; `split_reference_run` reuses
the saved split; and a small pilot comparing denoising with resize-only was too small to decide.

### 7. Cell 6, lines 1–8 — Experiment switches

```python
model_name = "swin_t"  # Choose "swin_t" or "resnet18".
balanced_sampling = True
adjust_for_class_frequency = True  # Score with real class frequencies (balanced sampling only).
denoise_images = True
run_name = "swin_t_cleandata_v1"  # Use a new name for each fresh experiment.
use_cleaned_data = True  # Part 2: train on the audited data (section 10). False reproduces earlier runs.
split_reference_run = "dropout_040_run"  # Reuse this experiment's saved split.
resume_training = False  # Set True to continue from this run's best saved checkpoint.
```


- **Explanation:**
  - `model_name`: the Part 2 architecture.
  - `balanced_sampling`, `adjust_for_class_frequency`: class balance (section 15).
  - `denoise_images`: bilateral filtering (section 12).
  - `run_name`: names every file a Part 2 run writes.
  - `use_cleaned_data`: use the audited data from section 10.
  - `split_reference_run`: the saved split; `resume_training`: continue a saved run.

### 8. Cell 6, lines 9–20 — Data source and run-size switches

```python
download_dataset_from_hugging_face = False  # Download both CSVs and all image archives.
download_csvs_from_hugging_face = False  # Fetch just the CSVs when images are already local.
hf_dataset_directory = "../dataset/Derm1M"  # Where downloaded images are extracted.
hf_dataset_repo_id = "redlessone/Derm1M"
hf_dataset_revision = "main"  # Use a commit ID to pin the dataset version.
fast_mode = True
images_per_class = 300
validation_images_per_class = 50
reuse_image_checks = True
images_per_group = 8  # Per diagnosis and source group per epoch. None disables the cap.
run_feature_baseline = False
predict_official_images = True
```


- **Explanation:** Where the data comes from (local files, CSVs only, or a full download from the Hugging Face repo
  `redlessone/Derm1M` at `hf_dataset_revision`), and how much of it a run uses.
- **How it works:** With `fast_mode` on, each epoch uses at most `images_per_class` training images per diagnosis
  and the best epoch is chosen on `validation_images_per_class` images per diagnosis (section 11).
- **Note:** `fast_mode = True` is the value saved in the notebook, while the markdown above it says "Keep
  `fast_mode = False` for a full comparison". The setting must be changed before a full Part 2 run.

### 9. Cell 6, lines 22–35 — Training hyperparameters (Part 2)

```python
batch_size = 32
number_of_epochs = 50
warmup_epochs = 2
warmup_learning_rate = 0.001
backbone_learning_rate = 0.00005
head_learning_rate = 0.0003
early_stopping_patience = 4
learning_rate_patience = 1
learning_rate_factor = 0.5
minimum_improvement = 0.0001
dropout_rate = 0.40
label_smoothing = 0.1
weight_decay = 0.05
seed = 42
```


- **Explanation:**
  - Batch size 32; up to 50 epochs; random seed 42.
  - 2 warm-up epochs that train only the new head, at learning rate 0.001.
  - Afterwards: 5e-5 for the pretrained backbone, 3e-4 for the head.
  - Stop after 4 epochs without improvement; halve the learning rate after 1 epoch without improvement.
  - Dropout 0.40; label smoothing 0.1; weight decay 0.05.
- **Why:** A pretrained backbone needs a much smaller learning rate than a new head, or fine-tuning destroys what it
  learned on ImageNet.
- **Interaction:** Used by the Part 2 training loop (cell 41). Part 3 has its own settings (cell 54).

### 10. Cell 6, lines 37–43 — The 20 diagnoses

```python
selected_diseases = [
    "acne", "basal cell carcinoma", "bullous pemphigoid", "cellulitis",
    "eczema", "folliculitis", "herpes zoster", "impetigo", "lichen planus",
    "melanoma", "molluscum contagiosum", "nevus", "pityriasis rosea",
    "psoriasis", "rosacea", "scabies", "seborrheic keratoses",
    "squamous cell carcinoma", "urticaria", "vitiligo"
]
```


- **Explanation:** The classes the models learn. Section 8 sorts them alphabetically to fix each class's number.
- **Interaction:** The same 20 labels are the backend's `/health` classes and the rows of the medicine tables
  (Part 7).

### 11. Cell 6, lines 45–47 — Seeding the random generators

```python
random.seed(seed)
np.random.seed(seed)
torch.manual_seed(seed)
```


- **Why:** Python, NumPy and PyTorch each have their own generator. Seeding all three makes shuffles, splits and
  weight initialisation repeatable (GPU kernels can still add tiny differences).

### 12. Cell 6, lines 49–55 — Choosing the device

```python
if torch.cuda.is_available():
    device = torch.device("cuda")
elif torch.backends.mps.is_available():
    device = torch.device("mps")
else:
    device = torch.device("cpu")
print("Using:", device)
```


- **How it works:** Prefers an NVIDIA GPU (`cuda`), then Apple Silicon's GPU (`mps`), then the CPU.
- **Interaction:** Unlike the backend (Part 3), the notebook does use `mps` automatically.

## Section 3. Get the Derm1M dataset (cells 7–8)

**Cell 7 (markdown)** describes the three ways to get the data (full download of about 35 GB, CSVs only, or local
files), notes that Derm1M is gated, and that a revision can be pinned.

### 13. Cell 8, lines 1–9 — Imports and default local paths

```python
from pathlib import Path
from shutil import copyfileobj
from tempfile import TemporaryDirectory
from zipfile import ZipFile

training_csv_path = Path("Derm1M_v2_pretrain.csv")
official_csv_path = Path("Derm1M_v2_validation.csv")
image_root = Path(".")
csv_source = "local files"
```


- **Explanation:** By default both CSVs and the image folders are expected beside the notebook (`image_root = "."`).

### 14. Cell 8, lines 12–17 — `extract_image_archive`: skip when complete

```python
def extract_image_archive(archive_path, destination, filenames):
    if destination.is_dir():
        missing = next((name for name in filenames if not (destination / name).is_file()), None)
        if missing is None:
            return
        raise ValueError(f"{destination} is incomplete (missing {missing}). Move it aside and rerun.")
```


- **Explanation:** If the destination folder already exists, checks that every image the manifest needs is there.
- **How it works:**
  - `next((… for …), None)` returns the first missing name, or `None` if nothing is missing.
  - A complete folder returns at once.
  - An incomplete one stops with a clear error instead of silently training on less data.

### 15. Cell 8, lines 19–32 — `extract_image_archive`: extract into a staging folder, then rename

```python
    # Publish the directory only after every manifest image is extracted.
    with ZipFile(archive_path) as archive, TemporaryDirectory(dir=destination.parent) as temporary:
        members = {entry.filename.replace("\\", "/"): entry
                   for entry in archive.infolist() if not entry.is_dir()}
        staged = Path(temporary) / destination.name
        for name in tqdm(filenames, desc=f"Extracting {archive_path.name}", unit="image"):
            member = members.get(f"{destination.name}/{name}") or members.get(name)
            if member is None:
                raise ValueError(f"{archive_path.name} is missing the manifest image {name}.")
            target = staged / name
            target.parent.mkdir(parents=True, exist_ok=True)
            with archive.open(member) as incoming, target.open("wb") as outgoing:
                copyfileobj(incoming, outgoing)
        staged.rename(destination)
```


- **How it works:**
  - `TemporaryDirectory(dir=destination.parent)` creates a scratch folder next to the destination and deletes it at
    the end of the `with` block.
  - `members` maps each path in the ZIP (Windows `\` turned into `/`) to its entry.
  - Each manifest image is found either under `<folder>/<name>` or `<name>` in the ZIP, and streamed to disk with
    `copyfileobj` (no full file in memory).
  - `staged.rename(destination)` moves the finished folder into place in one step.
- **Why:** If extraction stops halfway, the real folder never exists half-filled, so the check on line 13 can be
  trusted on the next run. Only images the manifest lists are extracted.

### 16. Cell 8, lines 35–49 — Full download from Hugging Face

```python
if download_dataset_from_hugging_face:
    from huggingface_hub import snapshot_download

    image_folders = ("IIYI", "edu", "note", "public", "pubmed", "reddit",
                     "twitter", "validation_data", "youtube")
    archive_names = [f"{folder}.zip" for folder in image_folders]
    snapshot = Path(snapshot_download(
        repo_id=hf_dataset_repo_id, repo_type="dataset", revision=hf_dataset_revision,
        allow_patterns=[training_csv_path.name, official_csv_path.name, *archive_names],
        max_workers=2,
    ))
    training_csv_path = snapshot / training_csv_path
    official_csv_path = snapshot / official_csv_path
    image_root = Path(hf_dataset_directory).expanduser().resolve() / snapshot.name
    csv_source = f"Hugging Face ({snapshot.name})"
```


- **How it works:**
  - `snapshot_download` fetches only the files matching `allow_patterns`: the two CSVs and nine ZIP archives (one per
    source folder).
  - It returns the local cache folder, named after the revision's commit hash.
  - The images are extracted under `hf_dataset_directory/<commit>`.
- **Why:** Naming the folder after the commit keeps two dataset versions from mixing.

### 17. Cell 8, lines 50–58 — CSV-only download

```python
elif download_csvs_from_hugging_face:
    from huggingface_hub import hf_hub_download

    training_csv_path, official_csv_path = [
        hf_hub_download(repo_id=hf_dataset_repo_id, repo_type="dataset",
                        filename=path.name, revision=hf_dataset_revision)
        for path in (training_csv_path, official_csv_path)
    ]
    csv_source = "Hugging Face (CSVs only)"
```


- **Explanation:** `hf_hub_download` fetches single files and returns their cached paths; the images must already be
  local.

### 18. Cell 8, lines 60–61 — Reading the two manifests

```python
raw_data = pd.read_csv(training_csv_path, low_memory=False)
official_data = pd.read_csv(official_csv_path, low_memory=False)
```


- **Explanation:** `raw_data` holds one row per training image entry (filename, `disease_label`, `source`,
  `caption`, …); `official_data` is Derm1M's own validation set.
- **How it works:** `low_memory=False` reads the whole file before choosing column types, avoiding mixed-type
  warnings.

### 19. Cell 8, lines 63–76 — Checking manifest paths and extracting images

```python
if download_dataset_from_hugging_face:
    images_by_folder = {folder: [] for folder in image_folders}
    manifest_images = pd.concat([raw_data["filename"], official_data["filename"]])
    manifest_images = manifest_images.str.strip().str.replace("\\", "/", regex=False)
    for filename in manifest_images.dropna().unique():
        folder, _, name = filename.partition("/")
        if folder not in images_by_folder or ":" in name or any(
                part in {"", ".", ".."} for part in name.split("/")):
            raise ValueError(f"Unexpected Derm1M manifest path: {filename!r}")
        images_by_folder[folder].append(name)
    image_root.mkdir(parents=True, exist_ok=True)
    for folder, filenames in images_by_folder.items():
        if filenames:
            extract_image_archive(snapshot / f"{folder}.zip", image_root / folder, filenames)
```


- **How it works:** Each filename is split at the first `/` into a source folder and a name. A folder that is not one
  of the nine, a name containing `:` (a Windows drive), or a path part that is empty, `.` or `..` stops the run.
- **Why:** This blocks *path traversal*: a manifest entry such as `public/../../x` cannot write outside the image
  folder during extraction.

### 20. Cell 8, lines 78–83 — Printing a summary

```python
print("CSV source:", csv_source)
print("Image directory:", image_root)
print("Training rows:", len(raw_data))
print("Official rows:", len(official_data))
print(raw_data.columns.tolist())
raw_data.head()
```


- **Explanation:** Shows where the data came from and the row counts; `raw_data.head()` displays the first five rows
  as the cell's output.

## Section 4. Clean the labels (cells 9–10)

**Cell 9 (markdown)** sets the rule: one clear diagnosis per image; similar names are not merged automatically;
conflicting labels and captions that describe an uncertain diagnosis are removed. Captions are never model inputs.

### 21. Cell 10, lines 1–7 — `clean_label`

```python
def clean_label(value):
    labels = [word.strip() for word in value.split(",")]
    if len(set(labels)) != 1:
        return None
    if labels[0] in ["", "nan", "none", "unknown", "no definitive diagnosis"]:
        return None
    return labels[0]
```


- **Explanation:** Returns the single diagnosis of a label string, or `None` if it is not one clear diagnosis.
- **How it works:** Splits on commas and strips spaces. A set of more than one distinct name means several
  diagnoses. Empty and placeholder values are rejected.
- **Example:** `"psoriasis, psoriasis"` → `"psoriasis"`; `"psoriasis, pustular psoriasis"` → `None` (section 10
  later recovers some of these as subtypes); `"unknown"` → `None`.

### 22. Cell 10, lines 10–13 — Normalising filenames and labels

```python
data = raw_data[["filename", "disease_label", "source", "caption"]].fillna("").copy()
data["filename"] = data["filename"].str.strip().str.replace("\\", "/", regex=False)
data["disease_label"] = data["disease_label"].str.lower().str.split().str.join(" ")
data["label"] = data["disease_label"].apply(clean_label)
```


- **How it works:** Missing values become `""`. Filenames lose surrounding spaces and use `/`. Labels are lower-cased
  and `str.split().str.join(" ")` collapses any run of spaces, tabs or newlines into one space.
- **Example:** `"  Basal  Cell Carcinoma"` → `"basal cell carcinoma"`.

### 23. Cell 10, lines 15–20 — Removing conflicts and duplicates

```python
label_counts = data.groupby("filename")["disease_label"].nunique()
conflicting_files = label_counts[label_counts > 1].index
data = data[~data["filename"].isin(conflicting_files)]
data = data.dropna(subset=["label"])
data = data[data["filename"] != ""]
data = data.drop_duplicates(subset="filename")
```


- **How it works:**
  1. `groupby("filename")["disease_label"].nunique()` counts different labels per file; files with more than one are
     removed entirely.
  2. Rows without a clean label or filename are removed.
  3. Repeated rows for the same file keep the first.
- **Why:** If the same image is listed as both melanoma and nevus, neither label can be trusted.

### 24. Cell 10, lines 22–26 — Removing uncertain captions

```python
uncertain_words = r"differential diagnos(?:is|es)|differential includes|suspected|possible diagnosis|uncertain diagnosis|rule out"
uncertain = data["caption"].str.contains(r"\b(?:" + uncertain_words + r")\b", case=False, regex=True)
data = data[~uncertain]
data = data[["filename", "label", "source"]].reset_index(drop=True)
print("Single-label images after cleaning:", len(data))
```


- **How it works:** A regular expression looks for phrases such as "differential diagnosis", "suspected" or "rule
  out". `\b` marks word boundaries; `(?:…)` groups without capturing; `case=False` ignores case.
- **Why:** A caption that says the diagnosis is only suspected means the label may be a guess.

## Section 5. Keep related images together (cells 11–12)

**Cell 11 (markdown):** images from the same video, article, post or textbook page must stay in the same split. Groups
are clues, not proof of different patients. Training groups that also occur in the official data are removed.

### 25. Cell 12, lines 1–4 — `add_groups`: default group per image

```python
def add_groups(table):
    names = table["filename"].str.split("/").str[-1]
    stems = names.str.rsplit(".", n=1).str[0]
    table["group"] = "image:" + names
```


- **How it works:** `names` is the last path part; `stems` is the name without its extension (`rsplit(".", n=1)`
  splits once from the right). By default every image is its own group.

### 26. Cell 12, lines 6–7 — YouTube: one group per video

```python
    youtube_rows = table["source"].eq("youtube")
    table.loc[youtube_rows, "group"] = "youtube:" + stems[youtube_rows].str.split("_frame_").str[0]
```


- **Example:** `youtube/abc123_frame_15.jpg` → `youtube:abc123`. All frames of a video share a group.

### 27. Cell 12, lines 9–10 — PubMed: one group per article

```python
    article_ids = stems.str.extract(r"(PMC\d+)", flags=re.IGNORECASE, expand=False)
    table.loc[article_ids.notna(), "group"] = "pubmed:" + article_ids.dropna().str.lower()
```


- **How it works:** `str.extract(r"(PMC\d+)")` finds a PubMed Central ID anywhere in the stem.
- **Example:** `PMC5349249_fig2.jpg` → `pubmed:pmc5349249`.

### 28. Cell 12, lines 12–14 — Websites: one group per post

```python
    for website in ["iiyi", "reddit", "twitter"]:
        website_rows = table["source"].str.lower().str.startswith(website)
        table.loc[website_rows, "group"] = website + ":" + stems[website_rows].str.split("_").str[0]
```


- **Explanation:** For IIYI, Reddit and Twitter sources, the part of the stem before the first `_` is the post ID.

### 29. Cell 12, lines 16–19 — Textbooks: one group per page

```python
    pages = stems.str.extract(r"^(.+?_\d{5})(?:_.*)?$", expand=False)
    textbook_rows = table["source"].str.startswith("textbook") & pages.notna()
    table.loc[textbook_rows, "group"] = "book:" + pages[textbook_rows]
    return table
```


- **How it works:** `^(.+?_\d{5})(?:_.*)?$` keeps everything up to the first underscore followed by five digits.
- **Example:** `atlas_00123_2.jpg` → `book:atlas_00123`.
- **Note:** The assignments run in order, so a later rule overrides an earlier one for the same row.

### 30. Cell 12, lines 22–26 — Removing groups shared with the official set

```python
official_groups = add_groups(official_data[["filename", "source"]].copy())
data = add_groups(data)

data = data[~data["group"].isin(official_groups["group"])].reset_index(drop=True)
print("Images after separating official groups:", len(data))
```


- **Why:** If a video has frames in both the training data and the official set, training on it would leak those
  frames into any later official scoring.

## Section 6. Read images in a consistent colour space (cells 13–14)

**Cell 13 (markdown):** one image-reading function is used everywhere so that colours are handled the same way.

### 31. Cell 14, lines 1–7 — `load_image`: open, frame check, EXIF rotation, mode check

```python
def load_image(filename):
    with Image.open(image_root / filename) as original:
        if getattr(original, "n_frames", 1) != 1:
            raise ValueError("This image has multiple frames.")
        image = ImageOps.exif_transpose(original)
        if image.mode not in ["1", "L", "LA", "P", "RGB", "RGBA", "CMYK", "LAB", "YCbCr"]:
            raise ValueError("This image mode needs review: " + image.mode)
```


- **Explanation:**
  - The training version of the backend's `_training_color_handling` (Part 3, items 8–12).
  - Same code, except it opens a file under `image_root` itself and has no fallback.
  - A `ValueError` here marks the image `needs_review` and leaves it out (section 7).
- **How it works:** `with Image.open(...) as original` closes the file when the block ends.

### 32. Cell 14, lines 9–14 — Separating transparency and reading the ICC profile

```python
        alpha = None
        if "A" in image.getbands() or "transparency" in image.info:
            rgba_image = image.convert("RGBA")
            alpha = rgba_image.getchannel("A")
        color_image = rgba_image if alpha is not None else image
        profile_bytes = image.info.get("icc_profile")
```


- **Explanation:** See Part 3, item 9.

### 33. Cell 14, lines 16–27 — Converting through the ICC profile to sRGB

```python
        if profile_bytes:
            profile = ImageCms.ImageCmsProfile(io.BytesIO(profile_bytes))
            profile_space = profile.profile.xcolor_space.strip()
            if profile_space == "RGB" and image.mode not in ["CMYK", "LAB"]:
                color_image = color_image.convert("RGB")
            elif profile_space == "GRAY" and image.mode in ["1", "L", "LA"]:
                color_image = image.convert("L")
            elif not ((profile_space == "CMYK" and image.mode == "CMYK") or
                      (profile_space == "Lab" and image.mode == "LAB")):
                raise ValueError("The image mode and color profile do not match.")
            color_image = ImageCms.profileToProfile(
                color_image, profile, ImageCms.createProfile("sRGB"), outputMode="RGB")
```


- **Explanation:** See Part 3, item 10.

### 34. Cell 14, lines 28–33 — No profile: assume sRGB unless clearly wrong

```python
        else:
            exif = image.getexif()
            color_tag = exif.get_ifd(34665).get(40961, exif.get(40961))
            if image.mode in ["CMYK", "LAB"] or color_tag == 2:
                raise ValueError("This image needs a color profile.")
            color_image = color_image.convert("RGB")
```


- **Explanation:** See Part 3, item 11.

### 35. Cell 14, lines 35–37 — Transparency on white

```python
        if alpha is not None:
            color_image = Image.composite(color_image, Image.new("RGB", image.size, "white"), alpha)
        return color_image
```


- **Explanation:** See Part 3, item 12.

## Section 7. Check image quality and remove exact copies (cells 15–16)

**Cell 15 (markdown):** reuse the existing audit CSV of sizes, modes and pixel fingerprints when possible; remove
tiny or unreadable images, conflicting copies and copies of official images; fingerprints only catch exact copies.

### 36. Cell 16, lines 1–3 — Reusing the saved image audit

```python
audit_path = image_root / "image_color_audit.csv"
if reuse_image_checks and (not download_dataset_from_hugging_face or audit_path.is_file()):
    image_checks = pd.read_csv(audit_path, keep_default_na=False)
```


- **How it works:** The audit is read from `image_color_audit.csv` in `image_root` unless reuse is off, or a fresh
  download has no audit yet. `keep_default_na=False` keeps empty strings as `""` instead of `NaN`.

### 37. Cell 16, lines 4–19 — Checking every image

```python
else:
    filenames = pd.concat([data["filename"], official_data["filename"]]).drop_duplicates()
    checked_images = []
    for filename in tqdm(filenames, desc="Checking images"):
        result = {"filename": filename, "status": "ok", "error": "", "width": 0,
                  "height": 0, "original_mode": "", "pixel_hash": ""}
        try:
            with Image.open(image_root / filename) as original:
                result["original_mode"] = original.mode
            image = load_image(filename)
            result["width"], result["height"] = image.size
            result["pixel_hash"] = hashlib.sha256(str(image.size).encode() + image.tobytes()).hexdigest()
        except (OSError, ValueError, TypeError, SyntaxError, ImageCms.PyCMSError, Image.DecompressionBombError) as error:
            result["status"] = "needs_review"
            result["error"] = str(error)
        checked_images.append(result)
```


- **How it works:** for each training and official file:
  - open the image to record its original mode, then run `load_image`;
  - store the size and a *pixel hash*: SHA-256 of the size plus the raw RGB bytes after colour handling;
  - any of six error types marks the image `needs_review` with the error text.
- **Why:** Hashing the decoded pixels rather than the file finds the same picture saved twice under different names
  or with different metadata.

### 38. Cell 16, lines 20–27 — Saving the new audit

```python
    image_checks = pd.DataFrame(checked_images)
    if download_dataset_from_hugging_face:
        with TemporaryDirectory(dir=image_root) as temporary:
            staged_audit = Path(temporary) / audit_path.name
            image_checks.to_csv(staged_audit, index=False)
            staged_audit.replace(audit_path)
    else:
        image_checks.to_csv(run_name + "_image_checks.csv", index=False)
```


- **How it works:**
  - After a full download, the audit is written to a temporary file, then moved over the real path with `replace`.
    This is one atomic step, so a crash never leaves half a CSV.
  - Otherwise it is saved as `<run_name>_image_checks.csv`.

### 39. Cell 16, lines 29–35 — Joining the audit to the data

```python
print("Original image modes:")
print(image_checks["original_mode"].value_counts())
image_checks = image_checks[["filename", "status", "width", "height", "pixel_hash"]]
data = data.merge(image_checks, on="filename", how="left", validate="one_to_one")
official_checks = official_data[["filename"]].merge(image_checks, on="filename", how="left", validate="one_to_one")
if data["status"].isna().any() or official_checks["status"].isna().any():
    raise ValueError("The audit is incomplete. Set reuse_image_checks=False and rerun from the CSV cell.")
```


- **How it works:** `validate="one_to_one"` makes pandas raise an error if a filename appears twice on either side.
  Any training or official file missing from the audit stops the run.

### 40. Cell 16, lines 37–45 — Filtering images and removing exact copies

```python
data = data[(data["status"] == "ok") & (data["width"] >= 64) & (data["height"] >= 64)]
labels_per_image = data.groupby("pixel_hash")["label"].nunique()
conflicting_hashes = labels_per_image[labels_per_image > 1].index
official_hashes = official_checks.loc[official_checks["status"] == "ok", "pixel_hash"]
data = data[~data["pixel_hash"].isin(conflicting_hashes)]
data = data[~data["pixel_hash"].isin(official_hashes)]
data = data.sort_values("filename").drop_duplicates("pixel_hash").sort_index().reset_index(drop=True)
print("Cleaned single-label images:", len(data))
print("Official images needing review:", (official_checks["status"] != "ok").sum())
```


- **How it works:**
  1. Keep images that loaded and are at least 64 × 64 pixels.
  2. Remove every copy of a pixel hash that carries more than one label.
  3. Remove training images whose pixels equal an official image.
  4. For the remaining duplicates: sort by filename, keep the first per hash, then restore the original order with
     `sort_index()`.
- **Why:** Sorting by filename makes the kept copy the same on every run.

## Section 8. Select the 20 diagnoses (cells 17–18)

### 41. Cell 18, lines 1–4 — Keeping the 20 classes and numbering them

```python
cleaned_all_labels = data  # every cleaned label; section 10 uses it to reject copies
data = data[data["label"].isin(selected_diseases)].reset_index(drop=True)
class_names = sorted(selected_diseases)
label_numbers = {name: number for number, name in enumerate(class_names)}
```


- **How it works:** `cleaned_all_labels` keeps the data with all labels for section 10. `class_names` is sorted, and
  `label_numbers` maps each name to its index (`acne` → 0, …, `vitiligo` → 19).
- **Why:** Sorting makes the numbering independent of the order in the settings, so checkpoints from different runs
  agree on what output 7 means.

### 42. Cell 18, lines 6–13 — Per-class counts and a minimum-data check

```python
class_counts = pd.DataFrame({
    "images": data.groupby("label").size(),
    "groups": data.groupby("label")["group"].nunique(),
    "sources": data.groupby("label")["source"].nunique()
}).reindex(class_names).fillna(0)
if (class_counts["images"] < 150).any() or (class_counts["groups"] < 50).any() or (class_counts["sources"] < 2).any():
    raise ValueError("Some diagnoses have too little usable data. Check class_counts before training.")
class_counts
```


- **How it works:** For each class, counts images, distinct groups and distinct sources. `reindex(class_names)`
  includes classes with no rows (as 0). The run stops if any class has fewer than 150 images, 50 groups or 2 sources.
- **Why:** A class from one source or a few groups would teach the model the source, not the disease. The table is
  the cell's output.

## Section 9. Reuse the comparison split or create a new one (cells 19–20)

**Cell 19 (markdown):** the saved split's filenames, labels, groups and pixel hashes must still match the cleaned
data; otherwise a fresh group-aware split is made.

### 43. Cell 20, lines 1–7 — Deciding whether to reuse the saved split

```python
from pathlib import Path

use_reference_split = bool(split_reference_run)
split_paths = [Path(split_reference_run + suffix) for suffix in ("_training.csv", "_validation.csv")]
if download_dataset_from_hugging_face and use_reference_split and not any(path.exists() for path in split_paths):
    print("No local comparison manifests found. Creating a new group-aware split.")
    use_reference_split = False
```


- **Explanation:** With `split_reference_run = "dropout_040_run"` the files `dropout_040_run_training.csv` and
  `dropout_040_run_validation.csv` are used. A fresh Hugging Face download without those files makes a new split.

### 44. Cell 20, lines 9–27 — Loading and verifying each saved manifest

```python
if use_reference_split:
    split_tables = []
    split_columns = ["filename", "label", "group", "pixel_hash"]
    current_by_filename = data.set_index("filename", verify_integrity=True)
    for manifest_path in split_paths:
        if not manifest_path.is_file():
            raise ValueError("Missing reference split: " + str(manifest_path) +
                             ". Copy it beside the notebook or explicitly clear split_reference_run.")
        saved_split = pd.read_csv(manifest_path)
        if saved_split["filename"].duplicated().any():
            raise ValueError("Reference split contains duplicate filenames: " + str(manifest_path))
        if not set(saved_split["filename"]).issubset(current_by_filename.index):
            raise ValueError("Reference split contains images absent from the cleaned data.")
        current_split = current_by_filename.loc[saved_split["filename"]].reset_index()
        saved_values = saved_split[split_columns].astype("string").reset_index(drop=True)
        current_values = current_split[split_columns].astype("string").reset_index(drop=True)
        if not saved_values.equals(current_values):
            raise ValueError("Reference labels, groups, or image hashes changed. Review the data first.")
        split_tables.append(current_split)
```


- **How it works:** for both manifests:
  - the file must exist and have no repeated filenames;
  - every filename must still be in the cleaned data;
  - the saved filename, label, group and pixel hash must equal the current ones (compared as strings, so `int`/`str`
    types cannot cause false mismatches);
  - `set_index(..., verify_integrity=True)` fails if the cleaned data has a repeated filename.
- **Why:** Comparing models is only fair on exactly the same validation images. Any change in the data is caught
  before training rather than discovered in the scores.

### 45. Cell 20, lines 28–33 — Final checks on the reused split

```python
    training_pool, full_validation_data = split_tables
    if set(training_pool["filename"]) & set(full_validation_data["filename"]):
        raise ValueError("Reference training and validation images overlap.")
    if set(training_pool["filename"]) | set(full_validation_data["filename"]) != set(data["filename"]):
        raise ValueError("The cleaned dataset changed. Review it before reusing the reference split.")
    print("Using saved split from:", split_reference_run)
```


- **Explanation:** The two halves must not overlap and must together equal the cleaned data. On the saved split this
  gives 36,777 training and 9,195 validation images.

### 46. Cell 20, lines 34–38 — Making a new split

```python
else:
    splitter = StratifiedGroupKFold(n_splits=5, shuffle=True, random_state=seed)
    train_indices, validation_indices = next(splitter.split(data, data["label"], data["group"]))
    training_pool = data.iloc[train_indices].reset_index(drop=True)
    full_validation_data = data.iloc[validation_indices].reset_index(drop=True)
```


- **How it works:** `StratifiedGroupKFold(n_splits=5)` divides the groups into five folds with similar class mixes;
  the first fold becomes validation (about 20%) and the rest training.

### 47. Cell 20, lines 40–44 — Leak checks

```python
assert not set(training_pool["group"]) & set(full_validation_data["group"])
assert not set(training_pool["pixel_hash"]) & set(full_validation_data["pixel_hash"])
assert set(training_pool["label"]) == set(class_names)
assert set(full_validation_data["label"]) == set(class_names)
print("Training images:", len(training_pool), "| Validation images:", len(full_validation_data))
```


- **Explanation:** No group and no pixel hash may be on both sides, and both sides must contain all 20 classes.
  `assert` stops the notebook if a condition is false.

## Section 10. Audit the data and fix it (cells 21–28)

**Cell 21 (markdown)** summarises `data_audit/data_audit_report.md`. Problems found and what this section does:

| Problem | About | Action |
|---|---|---|
| YouTube psoriasis frames whose generic caption never names psoriasis | 4,000 train + 1,100 val | Drop from training and clean validation |
| Validation images that are the same image or lesion as a training image | 500 | Drop the training copy; leave out of clean validation |
| Same image or lesion with two labels | 1,000 | Drop everywhere |
| Labels rejected by both a probe and neighbours from other groups | 950 | Drop from training only |
| Images dropped only because the label is a subtype | 2,000 | Add to training (eczema, psoriasis, acne, rosacea) |
| A few groups dominate some validation classes | — | Score at most 5 images per group |

- **Also states:** the flags come from ImageNet features and a non-clinician's checks, not a medical review.
- **Score to quote:** "clean, max 5 per group".

### 48. Cell 22, lines 1–11 — Audit settings

```python
audit_folder = Path("data_audit")
flags_path = audit_folder / "image_flags.csv"
reuse_audit_flags = True             # Reuse image_flags.csv when it exists; False recomputes every flag.
duplicate_similarity = 0.93          # Cosine similarity from which two images count as the same image or lesion.

drop_generic_caption_frames = True   # YouTube frames with a generic template caption that does not name the label
drop_train_copies_of_val = True      # training images that are the same image or lesion as a validation image
drop_conflicting_duplicates = True   # the same image or lesion with two different labels
drop_likely_wrong_labels = True      # strict probe + neighbour disagreement (training only)
collapse_duplicates = False          # keep one image per near-duplicate cluster (no gain on the probe; test separately)
add_synonym_labels = True            # add rows whose label is a subtype of a class (narrow list below)
```


- **Explanation:**
  - Where flags are saved, and whether to reuse them.
  - The near-duplicate threshold: cosine similarity 0.93, which on inspection meant the same image or lesion.
  - One switch per fix. `collapse_duplicates` is off because it gave no gain.

### 49. Cell 22, lines 13–23 — Words that show a caption names a class

```python
# Words that show a caption names the class.
label_words = {
    "acne": r"acne|comedo|pimple|zit", "basal cell carcinoma": r"basal cell|\bbcc\b|rodent ulcer",
    "bullous pemphigoid": r"pemphigoid", "cellulitis": r"cellulitis|erysipelas",
    "eczema": r"eczema|atopic|dermatitis", "folliculitis": r"folliculitis", "herpes zoster": r"zoster|shingles",
    "impetigo": r"impetigo", "lichen planus": r"lichen planus", "melanoma": r"melanoma",
    "molluscum contagiosum": r"molluscum", "nevus": r"nev|naev|mole", "pityriasis rosea": r"pityriasis rosea|herald patch",
    "psoriasis": r"psoria", "rosacea": r"rosacea|rhinophyma", "scabies": r"scabi|sarcoptes|mite",
    "seborrheic keratoses": r"seborrh?eic kerato|\bsk\b|keratos", "squamous cell carcinoma": r"squamous cell|\bscc\b|bowen",
    "urticaria": r"urticari|hives|wheal", "vitiligo": r"vitiligo|depigment",
}
```


- **Explanation:** One regular expression per class, used to test whether a caption mentions the label.
- **Example:** `"nevus": r"nev|naev|mole"` matches "nevus", "naevi" and "mole".

### 50. Cell 22, lines 24–38 — Subtype labels that may be added

```python
# Subtype labels that helped on the probe test. Nevus, folliculitis, SCC and melanoma subtypes made scores worse.
synonym_singles = {
    "atopic dermatitis": "eczema", "atopic eczema": "eczema", "hand eczema": "eczema", "nummular eczema": "eczema",
    "dyshidrotic eczema": "eczema", "acne vulgaris": "acne", "rhinophyma": "rosacea",
    "pustular psoriasis": "psoriasis", "scalp psoriasis": "psoriasis", "guttate psoriasis": "psoriasis",
    "plaque psoriasis": "psoriasis", "nail psoriasis": "psoriasis",
}
synonym_extras = {  # extra words allowed next to the class name itself, e.g. "psoriasis, pustular psoriasis"
    "acne": {"acne vulgaris", "cystic acne", "comedonal acne", "acne conglobata", "cyst"},
    "eczema": {"dermatitis", "hand eczema", "atopic dermatitis", "atopic eczema", "nummular eczema",
               "dyshidrotic eczema", "contact dermatitis", "irritant contact dermatitis"},
    "psoriasis": {"pustular psoriasis", "guttate psoriasis", "nail psoriasis", "scalp psoriasis", "plaque psoriasis",
                  "inverse psoriasis", "erythrodermic psoriasis", "nail disease"},
    "rosacea": {"rhinophyma", "ocular rosacea", "papulopustular rosacea"},
}
```


- **Explanation:** `synonym_singles` maps a single subtype label to its class; `synonym_extras` lists the extra
  names allowed beside the class name in a multi-name label.
- **Why:** The comment records that subtypes of nevus, folliculitis, SCC and melanoma made probe scores worse, so
  only four classes get them.

### 51. Cell 22, lines 40–48 — Caption signatures

```python
# Generic captions: the same opening text used in at least 20 different videos.
captions = raw_data[["filename", "caption"]].fillna("").copy()
captions["filename"] = captions["filename"].str.strip().str.replace("\\", "/", regex=False)
captions = captions.drop_duplicates("filename")
caption_signature = captions["caption"].str.lower().str.replace(r"[^a-z ]", "", regex=True).str[:90]
caption_video = captions["filename"].str.split("/").str[-1].str.split("_frame_").str[0]
videos_per_signature = caption_video.groupby(caption_signature.to_numpy()).nunique()
signature_by_file = pd.Series(caption_signature.to_numpy(), index=captions["filename"].to_numpy())
caption_by_file = pd.Series(captions["caption"].str.lower().to_numpy(), index=captions["filename"].to_numpy())
```


- **How it works:**
  - A caption's *signature* is its first 90 lower-case letters and spaces.
  - The video ID is the part of the filename before `_frame_`.
  - `videos_per_signature` counts how many different videos share each signature.
  - Two lookup Series map a filename to its signature and to its lower-case caption.
- **Why:** A caption that opens the same way in 20 or more different videos is a channel template, not a
  description of the image.

### 52. Cell 22, lines 51–55 — `generic_caption_frame`

```python
def generic_caption_frame(rows):
    videos = rows["filename"].map(signature_by_file).map(videos_per_signature).fillna(0).to_numpy()
    text = rows["filename"].map(caption_by_file).fillna("")
    names_label = np.array([bool(re.search(label_words[label], words)) for label, words in zip(rows["label"], text)])
    return rows["source"].eq("youtube").to_numpy() & (videos >= 20) & ~names_label
```


- **Explanation:** True for a YouTube frame whose caption is a template (20 or more videos) and does not name the
  frame's label.
- **Example:** A frame labelled psoriasis whose caption is a channel's standard introduction is flagged.

### 53. Cell 22, lines 58–66 — `synonym_label`

```python
# Rows whose label is a subtype of a class, cleaned the same way as sections 4 to 7.
def synonym_label(value):
    parts = {word.strip() for word in value.split(",")} - {""}
    if len(parts) == 1:
        return synonym_singles.get(next(iter(parts)))
    for name, extra in synonym_extras.items():
        if name in parts and parts - {name} <= extra:
            return name
    return None
```


- **How it works:**
  - Builds the set of comma-separated names.
  - **One name:** looked up in `synonym_singles`.
  - **Several names:** returns the class if the class name is present and every other name is in its allowed extras
    (`<=` is the subset test for sets).
- **Example:** `"psoriasis, pustular psoriasis"` → `"psoriasis"`; `"psoriasis, eczema"` → `None`.

### 54. Cell 22, lines 69–81 — Candidate subtype rows: same cleaning as sections 4–5

```python
extra_candidates = training_pool.iloc[:0].copy()
if add_synonym_labels:
    extra = raw_data[["filename", "disease_label", "source", "caption"]].fillna("").copy()
    extra["filename"] = extra["filename"].str.strip().str.replace("\\", "/", regex=False)
    extra["disease_label"] = extra["disease_label"].str.lower().str.split().str.join(" ")
    extra["label"] = extra["disease_label"].apply(synonym_label)
    per_file = extra.groupby("filename")["disease_label"].nunique()
    extra = extra[~extra["filename"].isin(per_file[per_file > 1].index)].dropna(subset=["label"])
    extra = extra[extra["filename"] != ""].drop_duplicates(subset="filename")
    extra = extra[~extra["caption"].str.contains(r"\b(?:" + uncertain_words + r")\b", case=False, regex=True)]
    extra = add_groups(extra[["filename", "label", "source"]].reset_index(drop=True))
    extra = extra[~extra["group"].isin(official_groups["group"])]
    extra = extra[~extra["group"].isin(full_validation_data["group"])]      # never touch validation groups
```


- **How it works:**
  - **Option off:** `training_pool.iloc[:0].copy()`, an empty table with the right columns.
  - **Option on:** the raw rows are relabelled with `synonym_label` and go through the same conflict, uncertainty and
    grouping steps.
  - Rows in official or validation groups are removed.

### 55. Cell 22, lines 82–88 — Candidate subtype rows: same image checks as section 7

```python
    extra = extra.merge(image_checks, on="filename", how="left", validate="one_to_one")
    extra = extra[(extra["status"] == "ok") & (extra["width"] >= 64) & (extra["height"] >= 64)]
    extra = extra[~extra["pixel_hash"].isin(official_hashes)]
    # Reject copies of another cleaned image (a single-label subtype row is in cleaned_all_labels itself, so compare other files).
    other_images = cleaned_all_labels[~cleaned_all_labels["filename"].isin(extra["filename"])]
    extra = extra[~extra["pixel_hash"].isin(other_images["pixel_hash"]) & ~extra["filename"].isin(data["filename"])]
    extra_candidates = extra.sort_values("filename").drop_duplicates("pixel_hash")[training_pool.columns].reset_index(drop=True)
```


- **How it works:** Same quality and official-copy filters, then rows whose pixels match another cleaned image or
  whose file is already in the data are removed. One row per pixel hash is kept.

### 56. Cell 22, lines 90–96 — One table for the audit

```python
audit_rows = pd.concat([training_pool.assign(split="train"), full_validation_data.assign(split="val"),
                        extra_candidates.assign(split="extra")], ignore_index=True)
audit_rows["generic_caption_frame"] = generic_caption_frame(audit_rows)
compute_audit = not (reuse_audit_flags and flags_path.is_file())
print("Images in the audit:", len(audit_rows), dict(audit_rows["split"].value_counts()))
print("Generic-caption frames:", dict(audit_rows.loc[audit_rows["generic_caption_frame"], "split"].value_counts()))
print("Recomputing the flags" if compute_audit else "Reusing " + str(flags_path))
```


- **Explanation:** `audit_rows` stacks training, validation and candidate rows with a `split` column (`train`,
  `val`, `extra`) and adds the generic-caption flag. `compute_audit` is True unless saved flags are reused.

### 57. Cell 23, lines 1–7 — Frozen Swin-T feature extractor

```python
# Frozen ImageNet Swin-T features (768 numbers per image), only when the flags are recomputed.
if compute_audit:
    feature_network = swin_t(weights=Swin_T_Weights.IMAGENET1K_V1)
    feature_network.head = nn.Identity()
    feature_network = feature_network.to(device).eval()
    feature_mean = torch.tensor([0.485, 0.456, 0.406], device=device).view(1, 3, 1, 1)
    feature_std = torch.tensor([0.229, 0.224, 0.225], device=device).view(1, 3, 1, 1)
```


- **How it works:**
  - Loads ImageNet-pretrained Swin-T and replaces its classification head with `nn.Identity()`, so the network outputs
    its 768-number *embedding* of the image.
  - `eval()` turns dropout off.
  - The mean and std tensors are shaped `(1, 3, 1, 1)` to broadcast over a batch.
- **Why:** A general-purpose embedding places visually similar images close together, which is all the audit needs.

### 58. Cell 23, lines 9–11 — `audit_pixels`

```python
    def audit_pixels(filename):
        image = ImageOps.pad(load_image(filename), (224, 224), method=Image.Resampling.BILINEAR, color=(124, 116, 104))
        return np.asarray(image, dtype=np.uint8)
```


- **Explanation:** Loads an image and pads it to 224 × 224 exactly as Part 3 does.

### 59. Cell 23, lines 13–21 — Computing all embeddings

```python
    audit_features = np.zeros((len(audit_rows), 768), dtype=np.float32)
    with ThreadPoolExecutor(max_workers=8) as pool, torch.no_grad():
        for start in tqdm(range(0, len(audit_rows), 64), desc="Audit features"):
            names = audit_rows["filename"].iloc[start:start + 64]
            pixels = torch.from_numpy(np.stack(list(pool.map(audit_pixels, names)))).to(device)
            pixels = (pixels.permute(0, 3, 1, 2).float() / 255 - feature_mean) / feature_std
            audit_features[start:start + len(names)] = feature_network(pixels).float().cpu().numpy()
    audit_features /= np.linalg.norm(audit_features, axis=1, keepdims=True)
    del feature_network
```


- **How it works:**
  - Batches of 64; eight threads read and decode images while the GPU works.
  - Pixels are reordered to channels-first and normalised.
  - Each embedding is divided by its length (L2 norm), so the dot product of two embeddings is their *cosine
    similarity* (1 = same direction).

### 60. Cell 23, lines 23–34 — 30 nearest neighbours of every image

```python
    # 30 nearest neighbours of every image by cosine similarity.
    feature_tensor = torch.from_numpy(audit_features).to(device)
    neighbor_similarity, neighbor_index = [], []
    for start in range(0, len(audit_rows), 2048):
        similarity = feature_tensor[start:start + 2048] @ feature_tensor.T
        similarity[torch.arange(len(similarity)), torch.arange(start, start + len(similarity))] = -1
        values, positions = similarity.topk(30, dim=1)
        neighbor_similarity.append(values.cpu().numpy())
        neighbor_index.append(positions.cpu().numpy())
    neighbor_similarity, neighbor_index = np.concatenate(neighbor_similarity), np.concatenate(neighbor_index)
    del feature_tensor
    print("Features:", audit_features.shape)
```


- **How it works:** In chunks of 2,048 rows, multiplies the chunk by all embeddings to get similarities, sets each
  image's similarity to itself to −1, and keeps the 30 highest (`topk`).
- **Why:** The full similarity matrix (about 50,000 × 50,000) would not fit in memory at once.

### 61. Cell 24, lines 1–11 — Near-duplicate clusters

```python
# Near-duplicate clusters and the flags that come from them.
if compute_audit:
    count = len(audit_rows)
    is_pair = neighbor_similarity.ravel() >= duplicate_similarity
    pair_from = np.repeat(np.arange(count), neighbor_index.shape[1])[is_pair]
    pair_to = neighbor_index.ravel()[is_pair]
    graph = coo_matrix((np.ones(len(pair_from)), (pair_from, pair_to)), shape=(count, count))
    audit_rows["dup_cluster"] = connected_components(graph, directed=False)[1]
    cluster = audit_rows.groupby("dup_cluster")
    in_cluster = cluster["filename"].transform("size").to_numpy() > 1
    audit_rows["dup_label_conflict"] = cluster["label"].transform("nunique").to_numpy() > 1
```


- **How it works:**
  - Every neighbour pair with similarity ≥ 0.93 becomes an edge of a sparse graph (`coo_matrix`).
  - `connected_components` gives each connected set of images one cluster number: if A≈B and B≈C, all three share a
    cluster.
  - A cluster with more than one label raises `dup_label_conflict`.

### 62. Cell 24, lines 13–16 — One representative per cluster

```python
    # One representative per cluster: prefer images that are not video frames, then the larger image.
    preference = audit_rows.assign(video=audit_rows["source"].eq("youtube"), area=-audit_rows["width"] * audit_rows["height"])
    representatives = preference.sort_values(["dup_cluster", "video", "area"]).drop_duplicates("dup_cluster").index
    audit_rows["duplicate_extra"] = in_cluster & ~audit_rows.index.isin(representatives) & ~audit_rows["dup_label_conflict"]
```


- **How it works:**
  - Sort by cluster, then non-video first, then larger area first (area is negated).
  - The first row of each cluster is the representative.
  - The others are `duplicate_extra`, unless the cluster has a label conflict.

### 63. Cell 24, lines 17–21 — Cross-split copies

```python
    splits_in_cluster = cluster["split"].agg(lambda splits: set(splits))
    cluster_splits = audit_rows["dup_cluster"].map(splits_in_cluster)
    audit_rows["train_copy_of_val"] = audit_rows["split"].isin(["train", "extra"]) & cluster_splits.map(lambda s: "val" in s)
    audit_rows["val_copy_of_train"] = audit_rows["split"].eq("val") & cluster_splits.map(lambda s: bool(s & {"train", "extra"}))
    audit_rows["dup_cluster"] = audit_rows["dup_cluster"].where(in_cluster, -1)
```


- **How it works:**
  - For each cluster, the set of splits it touches.
  - A training or extra image in a cluster that also holds a validation image is `train_copy_of_val`; the validation
    image is `val_copy_of_train`.
  - Clusters of one image get number −1.

### 64. Cell 24, lines 22–24 — Printing cluster counts

```python
    print("Images in near-duplicate clusters:", int(in_cluster.sum()))
    print("Conflicting labels:", int(audit_rows["dup_label_conflict"].sum()),
          "| validation copies of training images:", int(audit_rows["val_copy_of_train"].sum()))
```


- **Explanation:** Reports how many images are in clusters, how many have conflicting labels and how many validation
  images copy training ones.

### 65. Cell 25, lines 1–14 — `fit_probe`: setup

```python
# Out-of-fold probe and neighbour vote -> likely wrong labels. Then save the flags.
def fit_probe(train_features, train_labels, test_features, sample_weights=None, epochs=150, probe_seed=0):
    torch.manual_seed(probe_seed)
    x = torch.tensor(train_features, device=device) * 10
    y = torch.tensor(train_labels, device=device)
    counts = np.maximum(np.bincount(train_labels, minlength=len(class_names)), 1).astype(np.float32)
    weights = 1 / np.sqrt(counts)
    weights = torch.tensor(weights / weights.mean(), device=device)
    row_weights = torch.ones(len(y), device=device) if sample_weights is None else \
        torch.tensor(sample_weights / sample_weights.mean(), dtype=torch.float32, device=device)
    probe = nn.Sequential(nn.Linear(x.shape[1], 1024), nn.GELU(), nn.Dropout(0.3),
                          nn.Linear(1024, len(class_names))).to(device)
    optimizer = torch.optim.AdamW(probe.parameters(), lr=3e-3, weight_decay=1e-4)
    scheduler = torch.optim.lr_scheduler.CosineAnnealingLR(optimizer, epochs)
```


- **Explanation:** A *probe* is a small classifier trained on frozen features. This one is a multilayer perceptron:
  768 → 1,024 (GELU activation, dropout 0.3) → 20.
- **How it works:**
  - Features are multiplied by 10, so the unit-length vectors give a useful range of logits.
  - Class weights are `1/√count`, scaled to average 1, so rare classes count more.
  - Optional row weights do the same per image.
  - AdamW with a cosine learning-rate schedule.

### 66. Cell 25, lines 15–29 — `fit_probe`: training and prediction

```python
    for _ in range(epochs):
        probe.train()
        order = torch.randperm(len(y), device=device)
        for start in range(0, len(order), 4096):
            batch = order[start:start + 4096]
            loss = nn.functional.cross_entropy(probe(x[batch]), y[batch], weight=weights,
                                               reduction="none", label_smoothing=0.1)
            loss = (loss * row_weights[batch]).mean()
            optimizer.zero_grad()
            loss.backward()
            optimizer.step()
        scheduler.step()
    probe.eval()
    with torch.no_grad():
        return torch.softmax(probe(torch.tensor(test_features, device=device) * 10), 1).cpu().numpy()
```


- **How it works:**
  - Each epoch shuffles the rows and trains in batches of 4,096.
  - Loss: class-weighted cross-entropy with label smoothing 0.1.
  - `reduction="none"` returns one loss per row, so the row weights can be applied before averaging.
  - Finally returns softmax probabilities for the test features.

### 67. Cell 25, lines 32–38 — Out-of-fold probabilities

```python
if compute_audit:
    audit_labels = audit_rows["label"].map(label_numbers).to_numpy()
    out_of_fold = np.zeros((len(audit_rows), len(class_names)), dtype=np.float32)
    folds = StratifiedGroupKFold(n_splits=5, shuffle=True, random_state=7)
    for fold, (fit_rows, held_out) in enumerate(folds.split(audit_features, audit_labels, audit_rows["group"])):
        out_of_fold[held_out] = fit_probe(audit_features[fit_rows], audit_labels[fit_rows], audit_features[held_out])
        print("Probe fold", fold + 1, "accuracy:", round((out_of_fold[held_out].argmax(1) == audit_labels[held_out]).mean(), 4))
```


- **How it works:** A group-aware 5-fold split of all audit rows. Each fold trains a probe on the other four and
  predicts its own rows, so every image is scored by a probe that never saw its group.
- **Why:** A model scoring its own training images would agree with their labels, wrong or not.

### 68. Cell 25, lines 40–47 — Neighbour vote from other groups

```python
    # Neighbour vote from other groups only (the same video or article would agree with itself).
    groups = audit_rows["group"].to_numpy()
    neighbor_vote = np.zeros_like(out_of_fold)
    for row in range(len(audit_rows)):
        other = groups[neighbor_index[row]] != groups[row]
        neighbors = neighbor_index[row][other][:15]
        np.add.at(neighbor_vote[row], audit_labels[neighbors], np.exp((neighbor_similarity[row][other][:15] - 1) * 20))
    neighbor_vote /= np.maximum(neighbor_vote.sum(1, keepdims=True), 1e-9)
```


- **How it works:**
  - For each image, takes up to 15 nearest neighbours from different groups.
  - Each neighbour votes for its own label with weight `exp((similarity − 1) × 20)`.
  - `np.add.at` adds correctly when two neighbours share a label.
  - Votes are normalised to sum to 1.
- **Example:** Similarity 1.0 gives weight 1, 0.9 gives 0.14 and 0.8 gives 0.02, so only close neighbours matter.

### 69. Cell 25, lines 49–53 — Likely wrong labels

```python
    rows_range = np.arange(len(audit_rows))
    audit_rows["probe_given_prob"] = out_of_fold[rows_range, audit_labels].round(4)
    audit_rows["probe_suggested_label"] = [class_names[number] for number in out_of_fold.argmax(1)]
    audit_rows["likely_wrong_label"] = ((out_of_fold[rows_range, audit_labels] < 0.03) &
                                       (neighbor_vote[rows_range, audit_labels] <= 0) & (out_of_fold.max(1) > 0.6))
```


- **Explanation:** An image is flagged when the probe gives its label less than 3% probability, no neighbour from
  another group shares its label, and the probe is over 60% sure of another class.
- **Why:** Requiring both independent signals to agree keeps the flag strict. The markdown says about half of the
  flagged images were clearly wrong when checked by eye.

### 70. Cell 25, lines 55–62 — Saving the flags

```python
    flag_columns = ["generic_caption_frame", "dup_label_conflict", "duplicate_extra", "train_copy_of_val",
                    "val_copy_of_train", "likely_wrong_label"]
    flagged_rows = audit_rows[audit_rows[flag_columns].any(axis=1) | audit_rows["dup_cluster"].ge(0)]
    audit_folder.mkdir(exist_ok=True)
    flagged_rows[["filename", "label", "source", "group", "split", "generic_caption_frame", "dup_cluster",
                  *flag_columns[1:], "probe_suggested_label", "probe_given_prob"]].to_csv(flags_path, index=False)
    print("Saved", len(flagged_rows), "flagged images to", flags_path)
    print(flagged_rows.groupby("split")[flag_columns].sum())
```


- **Explanation:** Writes every row with any flag, or in a cluster, to `data_audit/image_flags.csv`, with the probe's
  suggested label and its probability for the given label, then prints flag counts per split.

### 71. Cell 26, lines 1–6 — Reading the flags

```python
# Apply the fixes. training_pool and full_validation_data stay unchanged (they are the cache keys).
flags = pd.read_csv(flags_path, keep_default_na=False).set_index("filename")
flag_columns = ["generic_caption_frame", "dup_label_conflict", "duplicate_extra", "train_copy_of_val",
                "val_copy_of_train", "likely_wrong_label"]
for column in flag_columns:
    flags[column] = flags[column].astype(str).eq("True")
```


- **How it works:** Indexes the flags by filename. CSV booleans are read as text, so each flag is compared with
  `"True"`.
- **Why:** The comment notes that `training_pool` and `full_validation_data` are not modified: they identify the
  saved split and the Part 3 image cache.

### 72. Cell 26, lines 9–10 — `flagged(rows, column)`

```python
def flagged(rows, column):
    return rows["filename"].map(flags[column]).fillna(False).astype(bool).to_numpy()
```


- **Explanation:** For each row, looks its filename up in a flag column; images not in the file count as False.

### 73. Cell 26, lines 13–24 — Cleaning the training pool

```python
keep = np.ones(len(training_pool), dtype=bool)
removed = {}
for switch, column in [(drop_generic_caption_frames, "generic_caption_frame"),
                       (drop_train_copies_of_val, "train_copy_of_val"),
                       (drop_conflicting_duplicates, "dup_label_conflict"),
                       (drop_likely_wrong_labels, "likely_wrong_label"),
                       (collapse_duplicates, "duplicate_extra")]:
    if switch:
        hit = flagged(training_pool, column)
        removed[column] = int((hit & keep).sum())
        keep &= ~hit
clean_training_pool = training_pool[keep].reset_index(drop=True)
```


- **How it works:** Starts with every row kept and removes rows for each switched-on flag. `removed` counts only rows
  not already removed by an earlier flag.

### 74. Cell 26, lines 26–29 — Cleaning the subtype rows

```python
hit = np.zeros(len(extra_candidates), dtype=bool)
for column in ["generic_caption_frame", "train_copy_of_val", "dup_label_conflict", "likely_wrong_label"]:
    hit |= flagged(extra_candidates, column)
extra_training_rows = extra_candidates[~hit].reset_index(drop=True)
```


- **Explanation:** Candidate subtype rows are dropped if any of four flags applies.

### 75. Cell 26, lines 31–38 — Clean validation and the "max 5 per group" view

```python
drop_validation = (flagged(full_validation_data, "generic_caption_frame") |
                   flagged(full_validation_data, "val_copy_of_train") |
                   flagged(full_validation_data, "dup_label_conflict") |
                   flagged(full_validation_data, "duplicate_extra"))
clean_validation_data = full_validation_data[~drop_validation].reset_index(drop=True)
group_order_for_scoring = pd.Series(np.random.default_rng(0).random(len(clean_validation_data)))
group_rank = group_order_for_scoring.groupby(clean_validation_data["group"].to_numpy()).rank(method="first").to_numpy()
clean_validation_scored = clean_validation_data[group_rank <= 5].reset_index(drop=True)
```


- **How it works:**
  - **Clean validation** drops generic frames, copies of training images, label conflicts and extra cluster members,
    but never likely-wrong labels.
  - **For scoring:** each image gets a random number from a seeded generator, images are ranked within their group,
    and the first five per group are kept.
- **Why:** One near-duplicate video can hold most of a class's validation images; capping groups stops it from
  deciding the score alone.

### 76. Cell 26, lines 40–42 — Leak checks after cleaning

```python
assert not set(clean_training_pool["group"]) & set(clean_validation_data["group"])
assert not set(extra_training_rows["group"]) & set(full_validation_data["group"])
assert set(clean_training_pool["label"]) == set(class_names)
```


- **Explanation:** No clean training group may be in clean validation, no subtype row may come from a validation
  group, and training must still contain all 20 classes.

### 77. Cell 26, lines 44–49 — Choosing Part 2's data

```python
if use_cleaned_data:
    training_rows = pd.concat([clean_training_pool, extra_training_rows], ignore_index=True)
    selection_validation_data = clean_validation_data
else:
    training_rows = training_pool
    selection_validation_data = full_validation_data
```


- **Explanation:** With `use_cleaned_data`, Part 2 trains on cleaned rows plus subtype rows and picks epochs on the
  clean validation set; otherwise it uses the original split, so older runs can be reproduced.

### 78. Cell 26, lines 52–66 — `score_views`

```python
def score_views(predictions):
    """Accuracy and macro F1 on each validation view. predictions needs filename, label, source, predicted_label."""
    views = [("original validation", predictions["filename"].notna()),
             ("without youtube", predictions["source"] != "youtube"),
             ("youtube only", predictions["source"] == "youtube"),
             ("clean validation", predictions["filename"].isin(clean_validation_data["filename"])),
             ("clean, max 5 per group", predictions["filename"].isin(clean_validation_scored["filename"]))]
    table = []
    for view, mask in views:
        part = predictions[mask]
        table.append({"view": view, "images": len(part),
                      "accuracy": round(accuracy_score(part["label"], part["predicted_label"]), 4),
                      "macro_f1": round(f1_score(part["label"], part["predicted_label"], labels=class_names,
                                                 average="macro", zero_division=0), 4)})
    return pd.DataFrame(table)
```


- **Explanation:** Scores a predictions table on five views: original validation, without YouTube, YouTube only,
  clean validation, and clean with at most 5 per group.
- **How it works:**
  - *Macro F1* averages each class's F1 score (the harmonic mean of precision and recall) with equal weight, so rare
    classes count as much as common ones.
  - `zero_division=0` scores a never-predicted class as 0 instead of warning.
- **Interaction:** Used by sections 17, 23, 24 and 27.

### 79. Cell 26, lines 69–73 — Printing what changed

```python
print("Training rows:", len(training_pool), "-> cleaned", len(clean_training_pool), "| removed:", removed)
print("Recovered subtype rows:", len(extra_training_rows), dict(extra_training_rows["label"].value_counts()))
print("Validation rows:", len(full_validation_data), "-> clean", len(clean_validation_data),
      "-> scored (max 5 per group)", len(clean_validation_scored))
print("Part 2 trains on:", "cleaned data" if use_cleaned_data else "original data", f"({len(training_rows)} images)")
```


- **Explanation:** Row counts before and after cleaning, the rows removed per flag, the recovered subtypes per class
  and the validation sizes.

**Cell 27 (markdown):** the optional cell below re-scores saved runs and compares training variants with the probe,
whose gains are described as a lower bound for full fine-tuning.

### 80. Cell 28, lines 1–12 — Re-scoring saved runs

```python
rescore_runs = ["claude-run-swin_t"]
run_audit_ablation = False

for name in rescore_runs:
    path = Path(name + "_validation_predictions.csv")
    if path.is_file():
        saved = pd.read_csv(path, keep_default_na=False)[["filename", "predicted_label"]]
        saved = full_validation_data.merge(saved, on="filename", how="inner")
        print(name)
        print(score_views(saved).to_string(index=False))
    else:
        print("Missing:", path)
```


- **Explanation:** Reads `<run>_validation_predictions.csv` for each listed run, joins it to the validation set and
  prints `score_views`, without retraining.

### 81. Cell 28, lines 14–34 — Ablation variants and views

```python
if run_audit_ablation:
    if not compute_audit:
        raise ValueError("Set reuse_audit_flags = False and rerun this section to compute the features first.")
    is_train = audit_rows["split"].eq("train").to_numpy()
    is_extra = audit_rows["split"].eq("extra").to_numpy()
    generic = audit_rows["generic_caption_frame"].to_numpy()
    leak = audit_rows["train_copy_of_val"].to_numpy() | audit_rows["dup_label_conflict"].to_numpy()
    wrong = audit_rows["likely_wrong_label"].to_numpy()
    group_size = audit_rows.groupby("group")["filename"].transform("size").to_numpy()
    variants = {
        "A original": (is_train, None),
        "B - generic frames": (is_train & ~generic, None),
        "C B + subtypes": ((is_train | is_extra) & ~generic, None),
        "D C - leaks/conflicts": ((is_train | is_extra) & ~generic & ~leak, None),
        "E D - likely wrong labels": ((is_train | is_extra) & ~generic & ~leak & ~wrong, None),
        "F E + group weights": ((is_train | is_extra) & ~generic & ~leak & ~wrong, 1 / np.sqrt(group_size)),
    }
    is_val = audit_rows["split"].eq("val")
    views = {"original val": is_val.to_numpy(),
             "clean val": audit_rows["filename"].isin(clean_validation_data["filename"]).to_numpy(),
             "clean, max 5 per group": audit_rows["filename"].isin(clean_validation_scored["filename"]).to_numpy()}
```


- **Explanation:**
  - An *ablation* removes one change at a time to measure its effect.
  - Variants A–F add the fixes one after another: drop generic frames, add subtypes, drop leaks and conflicts, drop
    likely wrong labels, then weight rows by `1/√(group size)`.
  - It needs the features computed in this session.

### 82. Cell 28, lines 35–44 — Running the ablation

```python
    results = []
    for name, (mask, weights) in variants.items():
        for probe_seed in range(3):
            probabilities = fit_probe(audit_features[mask], audit_labels[mask], audit_features,
                                      None if weights is None else weights[mask], probe_seed=probe_seed)
            for view, view_mask in views.items():
                results.append({"variant": name, "view": view, "training_images": int(mask.sum()),
                                "macro_f1": f1_score(audit_labels[view_mask], probabilities[view_mask].argmax(1), average="macro")})
    results = pd.DataFrame(results)
    print(results.groupby(["variant", "view"])["macro_f1"].mean().unstack().round(4).to_string())
```


- **How it works:** Trains three probes (seeds 0–2) per variant on all images and records macro F1 on three
  validation views, then prints the mean per variant and view.

## Section 11. Choose the training images for each epoch (cells 29–30)

**Cell 29 (markdown):** within each diagnosis and group, a seeded order is used, and the per-epoch cap takes
consecutive images and wraps around, so large groups contribute different images over epochs.

### 83. Cell 30, lines 1–7 — Preparing the per-group cap

```python
if images_per_group is not None:
    if not isinstance(images_per_group, int) or images_per_group < 1:
        raise ValueError("images_per_group must be a positive integer or None.")
    group_order = training_rows.sample(frac=1, random_state=seed).reset_index(drop=True)
    training_groups = group_order.groupby(["label", "group"])["filename"]
    group_positions = training_groups.cumcount()
    group_sizes = training_groups.transform("size")
```


- **How it works:** Shuffles training rows once with the seed. Within each (label, group), `cumcount()` gives each
  image's position (0, 1, 2, …) and `transform("size")` the group's size.

### 84. Cell 30, lines 10–16 — `training_rows_for_epoch`: the group cap

```python
def training_rows_for_epoch(epoch):
    rows = training_rows
    if images_per_group is not None:
        offset = epoch * images_per_group
        rows = group_order[(group_positions - offset) % group_sizes < images_per_group]
    if not fast_mode:
        return rows
```


- **How it works:** In epoch `e`, an image is used if `(position − e × cap) mod size < cap`.
- **Example:** A group of 20 images with a cap of 8 gives positions 0–7 in epoch 0, 8–15 in epoch 1, and 16–19 plus
  0–3 in epoch 2. Without fast mode these rows are returned.

### 85. Cell 30, lines 18–28 — `training_rows_for_epoch`: fast-mode sample

```python
    samples = []
    for _, disease_rows in rows.groupby("label", sort=True):
        disease_rows = disease_rows.sample(frac=1, random_state=seed)
        # Prioritize one image per group before taking additional images.
        image_numbers = disease_rows.groupby("group").cumcount()
        order = image_numbers.sort_values(kind="stable").index
        disease_rows = disease_rows.loc[order]
        sample_size = min(images_per_class, len(disease_rows))
        start = (epoch * sample_size) % len(disease_rows)
        samples.append(pd.concat([disease_rows.iloc[start:], disease_rows.iloc[:start]]).head(sample_size))
    return pd.concat(samples, ignore_index=True)
```


- **How it works:** for each diagnosis:
  - shuffle with the seed, then order by each image's number within its group, so the first pass takes one image per
    group;
  - take `images_per_class` rows from a starting point that moves every epoch, wrapping around.
- **Why:** Small runs still see as many different groups as possible.

### 86. Cell 30, lines 31–41 — First epoch's data and the selection set

```python
training_data = training_rows_for_epoch(0)
validation_data = selection_validation_data
if fast_mode:
    validation_parts = [
        rows.sample(n=min(validation_images_per_class, len(rows)), random_state=seed)
        for _, rows in selection_validation_data.groupby("label", sort=True)
    ]
    validation_data = pd.concat(validation_parts, ignore_index=True)

print("Training images available per epoch:", len(training_data), "out of", len(training_rows))
print("Validation images per epoch:", len(validation_data), "out of", len(selection_validation_data))
```


- **Explanation:** `training_data` is epoch 0's rows. In fast mode the validation set used to pick the best epoch is
  a seeded sample of 50 images per class; otherwise it is the whole selection set.
- **Interaction:** Part 2 (sections 12–19) uses these variables. Part 3 chooses its own rows (Part 6).
