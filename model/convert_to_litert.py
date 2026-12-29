"""Convert the two ConvNeXt models of the backend into one LiteRT file for the Android app.

The file contains everything after the resize to 224 x 224: the ImageNet normalisation, both
networks and the average of their probabilities. The app only has to give it the pixels.

    input:  float32 (1, 224, 224, 3), RGB pixel values from 0 to 255
    output: float32 (1, 20), one probability per class, in the order of skin_classes.txt

Install the converter in its own environment (it is not needed by the backend):
    python3 -m venv convert-env
    convert-env/bin/pip install litert-torch timm pillow

Run from model/ (needs the two .pth files):
    ../convert-env/bin/python convert_to_litert.py --output ../android/DermaXRAI/app/src/main/assets

Research model, not a medical diagnosis.
"""
import argparse
from pathlib import Path

import litert_torch
import torch
from litert_quantizer import qtyping, quantizer

from dermaxrai_predictor import MEAN, STD, DermaXRAIPredictor

# The two models that the backend averages
WEIGHT_FILES = ["convnext_base_22k_cleandata_v2_model.pth", "convnext_base_22k_cleandata_noyt_v2_model.pth"]


class PhoneModel(torch.nn.Module):
    """Normalisation + both networks + average, as in DermaXRAIPredictor.predict_probabilities."""

    def __init__(self, networks):
        super().__init__()
        self.networks = torch.nn.ModuleList(networks)
        self.register_buffer("mean", torch.from_numpy(MEAN).view(1, 3, 1, 1))
        self.register_buffer("std", torch.from_numpy(STD).view(1, 3, 1, 1))

    def forward(self, pixels):
        # (1, 224, 224, 3) from 0 to 255 -> (1, 3, 224, 224), normalised
        images = pixels.permute(0, 3, 1, 2) / 255.0
        images = (images - self.mean) / self.std

        # Average the probabilities of the networks
        total = 0
        for network in self.networks:
            total = total + torch.softmax(network(images), 1)
        return total / len(self.networks)


def shrink_weights(float_file, output_file, bits):
    """Store the weights with 16-bit floats or 8-bit integers instead of 32-bit floats."""
    shrinker = quantizer.Quantizer(str(float_file))
    if bits == 16:
        shrinker.add_weight_only_config(
            regex=".*", operation_name=qtyping.TFLOperationName.ALL_SUPPORTED, num_bits=16,
            algorithm_key=quantizer.AlgorithmName.FLOAT_CASTING)
    else:
        shrinker.add_dynamic_config(
            regex=".*", operation_name=qtyping.TFLOperationName.ALL_SUPPORTED, num_bits=8)
    shrinker.quantize().export_model(str(output_file), overwrite=True)


def main():
    parser = argparse.ArgumentParser(description="Convert the backend's models for the Android app")
    parser.add_argument("--output", type=Path, required=True, help="folder for the model and the class list")
    parser.add_argument("--bits", type=int, choices=[8, 16], default=16, help="size of the stored weights")
    arguments = parser.parse_args()
    arguments.output.mkdir(parents=True, exist_ok=True)

    # Load the networks exactly as the backend does
    predictor = DermaXRAIPredictor(WEIGHT_FILES, device="cpu")
    phone_model = PhoneModel(predictor.networks).eval()

    # PyTorch -> LiteRT with 32-bit weights, then shrink the weights
    float_file = arguments.output / "skin_model_32bit.tflite"
    example_input = (torch.zeros(1, predictor.image_size, predictor.image_size, 3),)
    litert_torch.convert(phone_model, example_input).export(str(float_file))
    model_file = arguments.output / "skin_model.tflite"
    shrink_weights(float_file, model_file, arguments.bits)
    float_file.unlink()

    # The class names, in the order of the model's output
    (arguments.output / "skin_classes.txt").write_text("\n".join(predictor.class_names) + "\n", encoding="utf-8")
    print("Saved", model_file, round(model_file.stat().st_size / 1e6), "MB")


if __name__ == "__main__":
    main()
