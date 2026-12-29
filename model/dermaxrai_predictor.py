"""DermaXRAI skin-disease classifier: inference for the backend.

Loads one or more ConvNeXt checkpoints trained in `model/mainmodel.ipynb` (Part 3) and
returns the averaged class probabilities for an image. The preprocessing is the same as in
training: colour handling of `load_image` (EXIF rotation, ICC profile to sRGB, alpha on
white), padding to a square with colour (124, 116, 104), resize to 224 x 224 (bilinear),
ImageNet mean/std normalisation.

Usage:
    from dermaxrai_predictor import DermaXRAIPredictor
    predictor = DermaXRAIPredictor(["convnext_base_22k_cleandata_v2_model.pth",
                                    "convnext_base_22k_cleandata_noyt_v2_model.pth"])
    result = predictor.predict("photo.jpg", top_k=3)

Command line:
    python dermaxrai_predictor.py photo.jpg --weights convnext_base_22k_cleandata_v2_model.pth convnext_base_22k_cleandata_noyt_v2_model.pth

The output is a research model, not a medical diagnosis.
"""
import argparse
import hashlib
import io
import json
from pathlib import Path

import numpy as np
import timm
import torch
from PIL import Image, ImageCms, ImageOps

MEAN = np.array([0.485, 0.456, 0.406], dtype=np.float32)
STD = np.array([0.229, 0.224, 0.225], dtype=np.float32)
PAD_COLOR = (124, 116, 104)

# Known good weight files (SHA-256). A file with another hash still loads, with a warning.
# The first two are the backend's models; the last two are its earlier pair.
KNOWN_WEIGHTS = {
    "b817f697e67bea54d510416b17f10a7ac26a4d57c66c8eb00ea882cb5216504e": "convnext_base_22k_cleandata_v2_model.pth",
    "376954714d7137c257741f97bde7c65fac5b90efe88dc1de050180f988f8c696": "convnext_base_22k_cleandata_noyt_v2_model.pth",
    "a89806d65e58b7c186ad30bfd46a968fdeaaebb7c12090379225495f008e17ce": "convnext_base_22k_v1_model.pth",
    "ce3f850c226cca4778a5d9b1a34a3a30dec78242eb933b51507a91a51cd7cf97": "convnext_base_22k_cap16_v1_model.pth",
}


def load_image(source):
    """Same colour handling as training. `source` is a path, bytes, a file object or a PIL image.

    Training skipped images that raised ValueError. For the backend, such images fall back to a
    plain RGB conversion and a warning is returned instead of failing the request.
    """
    warnings = []
    if isinstance(source, Image.Image):
        original = source
    elif isinstance(source, (bytes, bytearray)):
        original = Image.open(io.BytesIO(source))
    else:
        original = Image.open(source)
    try:
        return _training_color_handling(original), warnings
    except ValueError as error:
        warnings.append("Colour handling differs from training: " + str(error))
        if getattr(original, "n_frames", 1) > 1:
            original.seek(0)
        return ImageOps.exif_transpose(original).convert("RGB"), warnings


def _training_color_handling(original):
    if getattr(original, "n_frames", 1) != 1:
        raise ValueError("This image has multiple frames.")
    image = ImageOps.exif_transpose(original)
    if image.mode not in ["1", "L", "LA", "P", "RGB", "RGBA", "CMYK", "LAB", "YCbCr"]:
        raise ValueError("This image mode needs review: " + image.mode)

    alpha = None
    if "A" in image.getbands() or "transparency" in image.info:
        rgba_image = image.convert("RGBA")
        alpha = rgba_image.getchannel("A")
    color_image = rgba_image if alpha is not None else image
    profile_bytes = image.info.get("icc_profile")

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
    else:
        exif = image.getexif()
        color_tag = exif.get_ifd(34665).get(40961, exif.get(40961))
        if image.mode in ["CMYK", "LAB"] or color_tag == 2:
            raise ValueError("This image needs a color profile.")
        color_image = color_image.convert("RGB")

    if alpha is not None:
        color_image = Image.composite(color_image, Image.new("RGB", image.size, "white"), alpha)
    return color_image


def preprocess(image, size=224):
    """PIL RGB image -> float32 array (3, size, size), as in training."""
    padded = ImageOps.pad(image, (size, size), method=Image.Resampling.BILINEAR, color=PAD_COLOR).convert("RGB")
    array = np.asarray(padded, dtype=np.uint8).astype(np.float32) / 255.0
    return ((array - MEAN) / STD).transpose(2, 0, 1)


def file_sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for block in iter(lambda: handle.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


class DermaXRAIPredictor:
    def __init__(self, weight_files, device="auto", check_hash=True):
        if isinstance(weight_files, (str, Path)):
            weight_files = [weight_files]
        # "auto": NVIDIA GPU (cuda), then Apple Silicon GPU (mps), else the CPU.
        if device == "auto":
            if torch.cuda.is_available():
                device = "cuda"
            elif torch.backends.mps.is_available():
                device = "mps"
            else:
                device = "cpu"
        self.device = torch.device(device)
        # float16 on the GPU (cuda or mps), normal float32 on the CPU; the same rule as the notebook.
        self.use_float16 = self.device.type in ["cuda", "mps"]
        self.networks, self.model_names, self.load_warnings = [], [], []
        self.class_names, self.image_size = None, None
        for file in weight_files:
            file = Path(file)
            if check_hash and file_sha256(file) not in KNOWN_WEIGHTS:
                self.load_warnings.append("Unknown weight file (hash not in KNOWN_WEIGHTS): " + file.name)
            checkpoint = torch.load(file, map_location="cpu", weights_only=True)
            classes, size = list(checkpoint["classes"]), int(checkpoint.get("image_size", 224))
            if self.class_names is None:
                self.class_names, self.image_size = classes, size
            if classes != self.class_names or size != self.image_size:
                raise ValueError("All checkpoints must have the same classes and image size: " + file.name)
            network = timm.create_model(checkpoint["architecture"], pretrained=False, num_classes=len(classes))
            network.load_state_dict(checkpoint["weights"])
            self.networks.append(network.to(self.device).eval())
            self.model_names.append(file.stem.replace("_model", ""))

    @torch.no_grad()
    def predict_probabilities(self, images):
        """List of PIL RGB images -> numpy array (n, number of classes), average over the models."""
        batch = torch.from_numpy(np.stack([preprocess(image, self.image_size) for image in images])).to(self.device)
        total = None
        for network in self.networks:
            with torch.autocast(self.device.type, dtype=torch.float16, enabled=self.use_float16):
                outputs = network(batch)
            probabilities = torch.softmax(outputs.float(), 1)
            total = probabilities if total is None else total + probabilities
        return (total / len(self.networks)).cpu().numpy()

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


if __name__ == "__main__":
    main()
