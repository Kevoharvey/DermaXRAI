"""Make the photos and the expected answers for the Android test PhoneModelTest.

Copies validation photos to android/DermaXRAI/app/src/androidTest/assets/ and writes the
backend's 20 probabilities for each one to backend_answers.csv. The test then checks that the
model inside the app gives the same answers. The files are not committed (they are Derm1M photos).

Run from model/ (needs the two .pth files and the image folders):
    python make_phone_test.py --photos 30

Research model, not a medical diagnosis.
"""
import argparse
import csv
import random
from pathlib import Path

from PIL import Image, ImageOps

from dermaxrai_predictor import DermaXRAIPredictor, load_image

OUTPUT = Path(__file__).resolve().parent.parent / "android/DermaXRAI/app/src/androidTest/assets"
# The two models that the backend averages (the same list as in convert_to_litert.py)
WEIGHT_FILES = ["convnext_base_22k_cleandata_v2_model.pth", "convnext_base_22k_cleandata_noyt_v2_model.pth"]
PREDICTIONS_FILE = "convnext_base_22k_cleandata_v2_validation_predictions.csv"


def save_special_photos(photo_file):
    """Save one photo in the forms that need extra care: rotated, mirrored, transparent and gray."""
    photo = load_image(str(photo_file))[0]
    names = []

    # The camera's rotation is stored in EXIF tag 274, with values from 1 to 8
    for orientation in range(2, 9):
        exif = Image.Exif()
        exif[274] = orientation
        names.append(f"rotation_{orientation}.jpg")
        photo.save(OUTPUT / names[-1], quality=95, exif=exif)

    # The left half of this PNG is half transparent
    transparent = photo.convert("RGBA")
    alpha = Image.new("L", photo.size, 255)
    alpha.paste(128, (0, 0, photo.width // 2, photo.height))
    transparent.putalpha(alpha)
    names.append("transparent.png")
    transparent.save(OUTPUT / names[-1])

    names.append("gray.jpg")
    ImageOps.grayscale(photo).save(OUTPUT / names[-1], quality=95)
    return names


def main():
    parser = argparse.ArgumentParser(description="Make the files for the Android test PhoneModelTest")
    parser.add_argument("--photos", type=int, default=30)
    arguments = parser.parse_args()

    # Start with an empty folder
    OUTPUT.mkdir(parents=True, exist_ok=True)
    for old_file in OUTPUT.iterdir():
        old_file.unlink()

    # Pick random validation photos that exist on this computer
    with open(PREDICTIONS_FILE, newline="", encoding="utf-8") as file:
        photo_files = [row["filename"] for row in csv.DictReader(file)]
    random.seed(1)
    random.shuffle(photo_files)
    photo_files = [Path(name) for name in photo_files if Path(name).is_file()][:arguments.photos]

    # Copy them, and add the special forms of the first photo
    names = []
    for index, photo_file in enumerate(photo_files):
        names.append(f"photo_{index}{photo_file.suffix.lower()}")
        (OUTPUT / names[-1]).write_bytes(photo_file.read_bytes())
    names += save_special_photos(photo_files[0])

    # Ask the backend's predictor for all 20 probabilities of every photo
    predictor = DermaXRAIPredictor(WEIGHT_FILES)
    with open(OUTPUT / "backend_answers.csv", "w", encoding="utf-8") as file:
        for name in names:
            image = load_image(str(OUTPUT / name))[0]
            probabilities = predictor.predict_probabilities([image])[0]
            file.write(name + "," + ",".join(f"{value:.6f}" for value in probabilities) + "\n")
    print("Saved", len(names), "photos to", OUTPUT)


if __name__ == "__main__":
    main()
