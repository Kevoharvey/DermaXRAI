# Part 3. File: `model/dermaxrai_predictor.py`

## Purpose

- **Role:** turns a photo into ranked disease probabilities.
- **Steps:**
  1. loads the ConvNeXt checkpoints trained in Part 3 of `model/mainmodel.ipynb`;
  2. prepares the image exactly as training did;
  3. runs every network and averages their softmax outputs.
- **Ensemble:** that average is the *ensemble* prediction.

| | |
|---|---|
| Responsibility | Image loading and colour handling, preprocessing, checkpoint loading, inference |
| Used by | `backend/server.py` (imports `DermaXRAIPredictor`); `backend/test_server.py` (imports `load_image`); the command line |
| Depends on | PyTorch, timm 1.0.31, Pillow (`Image`, `ImageCms`, `ImageOps`), NumPy (see `model/requirements.txt`) |
| Inputs | Weight files `convnext_base_22k_v1_model.pth` and `convnext_base_22k_cap16_v1_model.pth` (not in git); one image |
| Output | `{"predictions": [{"label", "probability"}…], "models": [...], "warnings": [...]}` |

---

## Code walkthrough

### 1. Lines 1–19 — Module docstring

```python
"""DermaXRAI skin-disease classifier: inference for the backend.

Loads one or more ConvNeXt checkpoints trained in `model/mainmodel.ipynb` (Part 3) and
returns the averaged class probabilities for an image. The preprocessing is the same as in
training: colour handling of `load_image` (EXIF rotation, ICC profile to sRGB, alpha on
white), padding to a square with colour (124, 116, 104), resize to 224 x 224 (bilinear),
ImageNet mean/std normalisation.

Usage:
    from dermaxrai_predictor import DermaXRAIPredictor
    predictor = DermaXRAIPredictor(["convnext_base_22k_v1_model.pth",
                                    "convnext_base_22k_cap16_v1_model.pth"])
    result = predictor.predict("photo.jpg", top_k=3)

Command line:
    python dermaxrai_predictor.py photo.jpg --weights convnext_base_22k_v1_model.pth convnext_base_22k_cap16_v1_model.pth

The output is a research model, not a medical diagnosis.
"""
```

- **Explanation:** Describes what the module does, the preprocessing chain, how to call it from Python and from a
  terminal, and that it is not a diagnosis.
- **Why:** The most important property of an inference module is that it matches training. The docstring lists every
  preprocessing step so a reader can compare it with notebook cell 50 (Part 6) and cell 14 (Part 4).

### 2. Lines 20–29 — Imports

```python
import argparse
import hashlib
import io
import json
from pathlib import Path

import numpy as np
import timm
import torch
from PIL import Image, ImageCms, ImageOps
```

- **Explanation:**
  - Standard library: `argparse` (command-line options), `hashlib` (SHA-256 of weight files), `io` (bytes as a file),
    `json` (command-line output), `Path` (file paths).
  - Third-party:
    - `numpy` (arrays), `timm` (the ConvNeXt architecture), `torch` (tensors and inference);
    - Pillow `Image` (open and create images), `ImageCms` (colour management with ICC profiles), `ImageOps`
      (EXIF rotation and padding).
- **Interaction:** `timm` must be the same version as in training (pinned to 1.0.31) so that layer names in the saved
  `state_dict` match the model it builds.

### 3. Lines 31–33 — Normalisation and padding constants

```python
MEAN = np.array([0.485, 0.456, 0.406], dtype=np.float32)
STD = np.array([0.229, 0.224, 0.225], dtype=np.float32)
PAD_COLOR = (124, 116, 104)
```

- **Explanation:** `MEAN` and `STD` are the per-channel (red, green, blue) mean and standard deviation of the
  ImageNet dataset. `PAD_COLOR` fills the borders when a non-square photo is made square.
- **How it works:** Normalising a channel value `x` in [0, 1] as `(x − mean) / std` centres the inputs near 0 with a
  spread near 1, which is what the ImageNet-pretrained network saw during pretraining.
- **Why:**
  - `PAD_COLOR` is the ImageNet mean in 0–255 units: 0.485 × 255 ≈ 124, 0.456 × 255 ≈ 116, 0.406 × 255 ≈ 104.
  - After normalisation the padding becomes almost exactly 0 in every channel, so borders carry no signal.
- **Example:** Red channel of the pad: `(124/255 − 0.485) / 0.229 = 0.006`. A pure white red channel:
  `(1 − 0.485) / 0.229 = 2.25`.

### 4. Lines 35–39 — Known weight file hashes

```python
# Known good weight files (SHA-256). A file with another hash still loads, with a warning.
KNOWN_WEIGHTS = {
    "a89806d65e58b7c186ad30bfd46a968fdeaaebb7c12090379225495f008e17ce": "convnext_base_22k_v1_model.pth",
    "ce3f850c226cca4778a5d9b1a34a3a30dec78242eb933b51507a91a51cd7cf97": "convnext_base_22k_cap16_v1_model.pth",
}
```

- **Explanation:** A dictionary from a SHA-256 fingerprint to the file it belongs to.
- **How it works:** SHA-256 turns a file of any size into a 64-character hexadecimal value. Changing even one byte
  changes the value completely, so the same hash means the same file.
- **Why:** The weight files are not in git and are copied by hand. The check catches a wrong, partial or retrained
  file. It warns rather than refusing, so a newly trained model can still be tried.
- **Interaction:** Used in `DermaXRAIPredictor.__init__` (line 128). The warning reaches the server log (Part 1,
  `load_predictor`) and every `/predict` response's `warnings`.

### 5. Lines 42–47 — `load_image`: signature and docstring

```python
def load_image(source):
    """Same colour handling as training. `source` is a path, bytes, a file object or a PIL image.

    Training skipped images that raised ValueError. For the backend, such images fall back to a
    plain RGB conversion and a warning is returned instead of failing the request.
    """
```

- **Explanation:** Opens an image from any common source and returns `(rgb_image, warnings)`.
- **Why:** In training, an image whose colours could not be handled safely was skipped. A user's request cannot be
  skipped, so the backend converts it the simple way and says so in `warnings`.

### 6. Lines 48–54 — Accepting several kinds of source

```python
    warnings = []
    if isinstance(source, Image.Image):
        original = source
    elif isinstance(source, (bytes, bytearray)):
        original = Image.open(io.BytesIO(source))
    else:
        original = Image.open(source)
```

- **Explanation:** Ends with a Pillow image in `original`, whatever the input type.
- **How it works:**
  - A PIL image is used as is.
  - Raw bytes are wrapped in `io.BytesIO`, a file-like object in memory, because `Image.open` needs a file.
  - Anything else (a path string, a `Path`, an open file) goes straight to `Image.open`.
  - `Image.open` is *lazy*: it reads only the header; pixels are decoded later.
- **Interaction:** The server passes `bytes(data)` (Part 1); the command line passes a path; the tests' fake
  predictor passes bytes.
- **Errors:** Bytes that are not an image raise `UnidentifiedImageError` here. The server turns it into HTTP 400.

### 7. Lines 55–61 — Training colour handling with a fallback

```python
    try:
        return _training_color_handling(original), warnings
    except ValueError as error:
        warnings.append("Colour handling differs from training: " + str(error))
        if getattr(original, "n_frames", 1) > 1:
            original.seek(0)
        return ImageOps.exif_transpose(original).convert("RGB"), warnings
```

- **Explanation:** Tries the exact training conversion. If it refuses the image with `ValueError`, it records a
  warning and uses a simpler conversion.
- **How it works:**
  - `getattr(original, "n_frames", 1)` reads the frame count, defaulting to 1 for formats without the attribute.
  - For an animated GIF or multi-page TIFF, `seek(0)` selects the first frame.
  - `ImageOps.exif_transpose` rotates the image as the camera's EXIF orientation tag says; `.convert("RGB")` makes it
    three-channel.
- **Why:** Only `ValueError` is caught, because only the "this image needs review" cases raise it. A damaged file
  raises `OSError` and still fails the request.
- **Example:** An Adobe RGB photo without an embedded profile returns the image plus
  `["Colour handling differs from training: This image needs a color profile."]`.

### 8. Lines 64–69 — `_training_color_handling`: first checks

```python
def _training_color_handling(original):
    if getattr(original, "n_frames", 1) != 1:
        raise ValueError("This image has multiple frames.")
    image = ImageOps.exif_transpose(original)
    if image.mode not in ["1", "L", "LA", "P", "RGB", "RGBA", "CMYK", "LAB", "YCbCr"]:
        raise ValueError("This image mode needs review: " + image.mode)
```

- **Explanation:** The leading underscore marks this as a private helper. It refuses multi-frame images, applies EXIF
  rotation and refuses unusual pixel modes.
- **How it works:**
  - A Pillow *mode* names the pixel layout.
  - Accepted: `1` (black and white), `L` (grey), `LA` (grey with alpha), `P` (palette), `RGB`, `RGBA`, `CMYK` (print),
    `LAB` (CIELAB), `YCbCr` (JPEG's internal space).
  - Refused: modes such as `I;16` (16-bit) or `F` (floating point).
- **Why:** This is the same function as notebook cell 14 (Part 4), so the server sees images the way the model was
  trained to.

### 9. Lines 71–76 — Separating transparency

```python
    alpha = None
    if "A" in image.getbands() or "transparency" in image.info:
        rgba_image = image.convert("RGBA")
        alpha = rgba_image.getchannel("A")
    color_image = rgba_image if alpha is not None else image
    profile_bytes = image.info.get("icc_profile")
```

- **Explanation:** If the image has transparency, keeps its alpha channel aside; reads the embedded ICC profile, if
  any.
- **How it works:**
  - `getbands()` lists channel names, for example `("R", "G", "B", "A")`.
  - Palette and some greyscale images keep transparency in `image.info["transparency"]` instead of a channel, so both
    are checked.
  - Converting to RGBA turns either form into a real alpha channel.
  - `rgba_image` is only defined when `alpha` is set, and line 75 only reads it then.
- **Why:** Transparent pixels have meaningless colour. They are filled with white at the end (line 98).

### 10. Lines 78–89 — Converting with the ICC profile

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

- **Explanation:** When the photo has an embedded colour profile, converts its colours from that profile to sRGB.
- **How it works:**
  - An *ICC profile* describes what the numbers in an image mean as real colours. Phones often save in Display P3,
    and cameras in Adobe RGB. The same RGB numbers look different in each.
  - `xcolor_space` is the profile's colour space (`"RGB "`, `"GRAY"`, `"CMYK"`, `"Lab "`); `.strip()` removes the
    padding spaces.
  - The branches make the image's mode match the profile: RGB profiles get RGB pixels, grey profiles get `L`, and CMYK
    or Lab images must have a matching profile. Any other combination is refused.
  - `ImageCms.profileToProfile` uses LittleCMS to map every pixel from the embedded profile into sRGB, the space of
    nearly all web images and of ImageNet.
- **Why:** Without this, a vivid Display P3 photo would be read as sRGB and look duller to the model than it does to
  a person. Training used the same conversion.
- **Edge case:** A corrupt profile makes `ImageCmsProfile` raise `OSError`, not `ValueError`, so the fallback does not
  run and the server answers 400 (checked on 4 December 2026 with a PNG holding a garbage profile).

### 11. Lines 90–95 — No profile

```python
    else:
        exif = image.getexif()
        color_tag = exif.get_ifd(34665).get(40961, exif.get(40961))
        if image.mode in ["CMYK", "LAB"] or color_tag == 2:
            raise ValueError("This image needs a color profile.")
        color_image = color_image.convert("RGB")
```

- **Explanation:** Without a profile the image is treated as sRGB, except in cases where that is clearly wrong.
- **How it works:**
  - EXIF tag 40961 is `ColorSpace`: 1 means sRGB; cameras use 2 for Adobe RGB.
  - It lives in the EXIF sub-directory (IFD) 34665, so that is checked first, then the main directory.
  - CMYK and Lab cannot be guessed without a profile.
- **Why:** Such images were skipped in training, so they raise `ValueError` and take the fallback path in
  `load_image`.

### 12. Lines 97–99 — Putting transparency on white

```python
    if alpha is not None:
        color_image = Image.composite(color_image, Image.new("RGB", image.size, "white"), alpha)
    return color_image
```

- **How it works:** `Image.composite(a, b, mask)` takes pixels from `a` where the mask is 255, from `b` where it is
  0, and blends in between. With a white `b`, transparent areas become white.
- **Example:** A PNG of a lesion cut out on a transparent background becomes the lesion on white.

### 13. Lines 102–106 — `preprocess`

```python
def preprocess(image, size=224):
    """PIL RGB image -> float32 array (3, size, size), as in training."""
    padded = ImageOps.pad(image, (size, size), method=Image.Resampling.BILINEAR, color=PAD_COLOR).convert("RGB")
    array = np.asarray(padded, dtype=np.uint8).astype(np.float32) / 255.0
    return ((array - MEAN) / STD).transpose(2, 0, 1)
```

- **Explanation:** Turns an RGB image into the numeric array the network expects.
- **How it works:**
  1. `ImageOps.pad` scales the image so its longer side is `size` (keeping the aspect ratio) and centres it on a
     `size × size` canvas filled with `PAD_COLOR`. Bilinear resampling averages the four nearest source pixels.
  2. `np.asarray` gives a `(height, width, 3)` array of 0–255 integers; dividing by 255 scales it to 0–1.
  3. `(array − MEAN) / STD` normalises each channel; NumPy *broadcasting* applies the 3-number vectors to every pixel.
  4. `.transpose(2, 0, 1)` reorders to `(channels, height, width)`, PyTorch's layout.
- **Why:**
  - Padding instead of cropping keeps the whole photo, so a lesion near the edge is not cut off.
  - This is the ConvNeXt pipeline (Part 3 of the notebook).
  - The older Swin-T pipeline (Part 2) went the other way: commit `4d20db2` (24 November 2026) changed its validation
    to resize and centre-crop, to match its `RandomResizedCrop` training views.
- **Example:** A 640 × 480 photo is scaled to 224 × 168 and gets 28 pixel bands of pad colour above and below.
- **Interaction:** Must match `pad_to_square` and the cached-image path in notebook cell 50 (Part 6).

### 14. Lines 109–114 — `file_sha256`

```python
def file_sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for block in iter(lambda: handle.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()
```

- **How it works:** Reads the file in 1 MiB blocks (`1 << 20` = 1,048,576 bytes) and feeds each to the hash.
  `iter(function, sentinel)` calls the function until it returns the sentinel, here `b""` at end of file.
- **Why:** Reading in blocks keeps memory use constant; each weight file is about 350 MB.

### 15. Lines 117–125 — `DermaXRAIPredictor.__init__`: setup

```python
class DermaXRAIPredictor:
    def __init__(self, weight_files, device="auto", check_hash=True):
        if isinstance(weight_files, (str, Path)):
            weight_files = [weight_files]
        if device == "auto":
            device = "cuda" if torch.cuda.is_available() else "cpu"
        self.device = torch.device(device)
        self.networks, self.model_names, self.load_warnings = [], [], []
        self.class_names, self.image_size = None, None
```

- **Explanation:** Accepts one file or a list, picks a device and prepares empty lists for the networks, their names
  and any loading warnings.
- **How it works:** `"auto"` picks an NVIDIA GPU if PyTorch can use one, otherwise the CPU. Apple Silicon's `mps` is
  never chosen automatically, though `device="mps"` can be passed explicitly.
- **Interaction:** The server passes `DERMAXRAI_DEVICE` here (Part 1).

### 16. Lines 126–130 — Loading each checkpoint

```python
        for file in weight_files:
            file = Path(file)
            if check_hash and file_sha256(file) not in KNOWN_WEIGHTS:
                self.load_warnings.append("Unknown weight file (hash not in KNOWN_WEIGHTS): " + file.name)
            checkpoint = torch.load(file, map_location="cpu", weights_only=True)
```

- **How it works:**
  - `torch.load` reads the saved dictionary.
  - `map_location="cpu"` loads tensors into main memory even if they were saved from a GPU.
  - `weights_only=True` allows only tensors and simple Python types, so a tampered file cannot run code while loading
    (ordinary Python pickles can).
- **Interaction:** The checkpoint keys `classes`, `image_size`, `architecture` and `weights` are written by
  `fit_convnext` / `train_convnext_run` in notebook cell 52 (Part 6).

### 17. Lines 131–135 — Checking that checkpoints agree

```python
            classes, size = list(checkpoint["classes"]), int(checkpoint.get("image_size", 224))
            if self.class_names is None:
                self.class_names, self.image_size = classes, size
            if classes != self.class_names or size != self.image_size:
                raise ValueError("All checkpoints must have the same classes and image size: " + file.name)
```

- **Explanation:** The first checkpoint sets the class list and image size; every later one must match exactly.
- **Why:** Averaging probabilities is only meaningful if column *i* means the same disease in every network.

### 18. Lines 136–139 — Building the network

```python
            network = timm.create_model(checkpoint["architecture"], pretrained=False, num_classes=len(classes))
            network.load_state_dict(checkpoint["weights"])
            self.networks.append(network.to(self.device).eval())
            self.model_names.append(file.stem.replace("_model", ""))
```

- **How it works:**
  - `timm.create_model` builds an empty network of the named architecture with a 20-output classification head.
    `pretrained=False` avoids downloading ImageNet weights, because the trained weights come next.
  - `load_state_dict` copies every saved tensor into the matching layer; it is strict, so a missing or extra layer is an
    error.
  - `.to(self.device)` moves the weights to the GPU or CPU, and `.eval()` switches dropout and stochastic depth off.
  - `file.stem` is the filename without extension.
- **Example:** `convnext_base_22k_cap16_v1_model.pth` → model name `convnext_base_22k_cap16_v1`.

### 19. Lines 141–151 — `predict_probabilities`

```python
    @torch.no_grad()
    def predict_probabilities(self, images):
        """List of PIL RGB images -> numpy array (n, number of classes), average over the models."""
        batch = torch.from_numpy(np.stack([preprocess(image, self.image_size) for image in images])).to(self.device)
        total = None
        for network in self.networks:
            with torch.autocast(self.device.type, dtype=torch.float16, enabled=self.device.type == "cuda"):
                outputs = network(batch)
            probabilities = torch.softmax(outputs.float(), 1)
            total = probabilities if total is None else total + probabilities
        return (total / len(self.networks)).cpu().numpy()
```

- **Explanation:** Runs a batch of images through every network and returns the mean of their probability vectors.
- **How it works:**
  - `@torch.no_grad()` turns off gradient tracking, which inference does not need, saving memory and time.
  - `np.stack` joins the preprocessed arrays into shape `(n, 3, 224, 224)`; `torch.from_numpy` shares that memory as a
    tensor.
  - `torch.autocast(..., float16)` runs suitable operations in 16-bit floats on a GPU, as in training; on CPU it is
    disabled.
  - `softmax(z)_i = exp(z_i) / Σ_j exp(z_j)` turns the network's raw scores (*logits*) into probabilities that sum to
    1. `.float()` returns to 32-bit first for accuracy.
  - The sum over networks divided by their number is the ensemble average.
- **Why:** Averaging two differently trained models usually smooths out their individual mistakes. The notebook
  measured the two-model ensemble at 0.6152 accuracy and 0.5671 macro F1 on the internal validation set (Part 6).
- **Example:** If model A gives melanoma 0.60 and model B gives 0.80, the ensemble gives 0.70.

### 20. Lines 153–162 — `predict`

```python
    def predict(self, source, top_k=3):
        image, warnings = load_image(source)
        probabilities = self.predict_probabilities([image])[0]
        order = np.argsort(-probabilities)[:top_k]
        return {
            "predictions": [{"label": self.class_names[i], "probability": round(float(probabilities[i]), 4)}
                            for i in order],
            "models": self.model_names,
            "warnings": self.load_warnings + warnings,
        }
```

- **Explanation:** The method the server calls: one image in, a JSON-ready dictionary out.
- **How it works:**
  - `[0]` takes the only row of the batch.
  - `np.argsort(-p)` orders the indices from highest to lowest probability; `[:top_k]` keeps the first `top_k`.
  - `float()` turns a NumPy number into a Python number JSON can encode; `round(..., 4)` keeps four decimals.
- **Interaction:** The server adds `display_name`, `scan_id` and the disclaimer (Part 1). The Android app reads
  `label`, `display_name` and `probability` (Part 9).
- **Example:** `{"predictions": [{"label": "melanoma", "probability": 0.7012}, …], "models":
  ["convnext_base_22k_v1", "convnext_base_22k_cap16_v1"], "warnings": []}`.

### 21. Lines 165–174 — `main`: command-line interface

```python
def main():
    parser = argparse.ArgumentParser(description="DermaXRAI prediction for one or more images")
    parser.add_argument("images", nargs="+")
    parser.add_argument("--weights", nargs="+", required=True)
    parser.add_argument("--top-k", type=int, default=3)
    parser.add_argument("--device", default="auto")
    arguments = parser.parse_args()
    predictor = DermaXRAIPredictor(arguments.weights, device=arguments.device)
    for path in arguments.images:
        print(json.dumps({"image": path, **predictor.predict(path, arguments.top_k)}, ensure_ascii=False))
```

- **How it works:** `nargs="+"` accepts one or more values. `--top-k` becomes `arguments.top_k`. Each image prints
  one JSON line (the *JSON Lines* format); `{"image": path, **result}` puts the path first and merges in the result.
- **Why:** Lets the model be tested without the server.

### 22. Lines 177–178 — Script guard

```python
if __name__ == "__main__":
    main()
```

- **Explanation:** Runs `main()` only when the file is executed directly, not when the server imports it.

---

## Data flow through this file

```
bytes / path / PIL image
  → load_image            (open; EXIF rotation; ICC → sRGB; alpha → white; or fallback + warning)
  → preprocess            (pad to square with the ImageNet-mean colour; resize 224; normalise; CHW)
  → each ConvNeXt network (logits, float16 on GPU)
  → softmax, then average over networks
  → argsort, top_k, round to 4 decimals
  → {"predictions", "models", "warnings"}
```
