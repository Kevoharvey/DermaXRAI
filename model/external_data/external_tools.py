"""Shared steps for the scripts that add images from outside Derm1M (external_data/download_*.py).

Every download script:
  1. makes a table with one row per new image (columns filename, label, ...),
  2. drops images that are (almost) the same picture as a Derm1M image or an image of another extra source,
  3. drops near-copies inside its own source,
  4. saves external_data/<source>_rows.csv, which the notebook (section 20) adds to the training data.

How "the same picture" is found (two checks, because skin photos often look alike):
  a. A 256-bit fingerprint ("difference hash") of every image. Pictures whose fingerprints differ in at most
     candidate_hash_distance bits are candidates. A mirrored copy of the new image is checked too.
  b. For each candidate, both images are shrunk to 16 x 16 colour pixels. They count as the same picture when the
     average colour difference is at most max_thumbnail_difference (on the 0-255 scale).
  Checked by eye on Fitzpatrick17k: real copies (resized, re-saved or slightly cropped) had a fingerprint distance of
  15-33 and a colour difference of 2-10; different photos with a close fingerprint had a colour difference of 17 or more.

All paths are relative to the model/ folder, so run the scripts from there.
"""
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import numpy as np
import pandas as pd
from PIL import Image, ImageOps
from tqdm import tqdm

# ----- Settings shared by every source -----
output_folder = Path("external_data")

# The Derm1M images of our 20 classes: the training and validation split the notebook reuses (section 9).
derm1m_split_files = [Path("dropout_040_run_training.csv"), Path("dropout_040_run_validation.csv")]
derm1m_hashes_path = output_folder / "derm1m_hashes_256.csv"  # saved so Derm1M is hashed only once

# The two checks for "the same picture" (see the top of this file).
candidate_hash_distance = 48       # out of 256 bits
max_thumbnail_difference = 12      # average difference per colour value, 0-255

# The columns every <source>_rows.csv starts with (the notebook needs the first four).
row_columns = ["filename", "label", "source", "group", "hash"]

# The 20 diagnoses (the same list as the notebook's selected_diseases).
class_names = [
    "acne", "basal cell carcinoma", "bullous pemphigoid", "cellulitis",
    "eczema", "folliculitis", "herpes zoster", "impetigo", "lichen planus",
    "melanoma", "molluscum contagiosum", "nevus", "pityriasis rosea",
    "psoriasis", "rosacea", "scabies", "seborrheic keratoses",
    "squamous cell carcinoma", "urticaria", "vitiligo",
]


# ----- A table of images per diagnosis after every step -----
class StepTable:
    """Collects how many images per diagnosis are left after each step, like the notebook's cleaning table."""

    def __init__(self):
        self.rows = []

    def record(self, step, table):
        """Remember and print the number of images per diagnosis after one step."""
        for label, count in table["label"].value_counts().items():
            self.rows.append({"step": step, "label": label, "images": count})
        print(f"{step}: {len(table):,} images in {table['label'].nunique()} diagnoses")

    def save(self, path):
        """Save and print the table: one row per diagnosis, one column per step."""
        table = pd.DataFrame(self.rows).pivot_table(index="label", columns="step", values="images", sort=False)
        table = table.fillna(0).astype(int)
        table.to_csv(path)
        print()
        print(table.to_string())


# ----- Reading images -----
def open_small(path, size):
    """Open an image upright in RGB, decoded at about `size` pixels when it is a JPEG (much faster)."""
    with Image.open(path) as image:
        image.draft("RGB", (size, size))
        return ImageOps.exif_transpose(image).convert("RGB")


def image_size_or_none(path):
    """(width, height) of a readable image, or None if Pillow cannot read it."""
    try:
        with Image.open(path) as image:
            image.load()
            return ImageOps.exif_transpose(image).size
    except (OSError, ValueError, SyntaxError, Image.DecompressionBombError):
        return None


def keep_readable_images(table):
    """Drop rows whose image cannot be read or is smaller than 64 px (same rule as notebook section 7)."""
    sizes = [image_size_or_none(path) for path in table["filename"]]
    table = table.copy()
    table["width"] = [size[0] if size else 0 for size in sizes]
    table["height"] = [size[1] if size else 0 for size in sizes]
    return table[(table["width"] >= 64) & (table["height"] >= 64)]


# ----- Check a: picture fingerprints ("difference hashes") -----
def difference_hash(image):
    """A 256-bit fingerprint of what the picture looks like, as 64 hex letters.

    Shrink to 17 x 16 grey pixels and note, for each pixel, whether it is brighter than its left neighbour.
    Resized or re-saved copies of the same picture get almost the same 256 bits."""
    grey = image.convert("L").resize((17, 16), Image.Resampling.LANCZOS)
    pixels = np.asarray(grey, dtype=np.int16)
    bits = pixels[:, 1:] > pixels[:, :-1]
    return np.packbits(bits.flatten()).tobytes().hex()


def file_hash(path):
    """difference_hash of an image file, or "" when the image cannot be read."""
    try:
        return difference_hash(open_small(path, 128))
    except (OSError, ValueError, SyntaxError, Image.DecompressionBombError):
        return ""


def mirrored_file_hash(path):
    """difference_hash of the left-right mirrored image."""
    return difference_hash(ImageOps.mirror(open_small(path, 128)))


def hashes_as_bytes(hex_hashes):
    """Turn a list of 64-letter hex hashes into a numpy array with 32 bytes per hash."""
    return np.array([np.frombuffer(bytes.fromhex(text), dtype=np.uint8) for text in hex_hashes]).reshape(-1, 32)


# How many 1-bits each number from 0 to 255 has (used to count differing bits quickly).
ones_in_byte = np.array([bin(number).count("1") for number in range(256)], dtype=np.uint8)


def bit_distances(one_hash, many_hashes):
    """For one hash (32 bytes) and an array of hashes: how many of the 256 bits differ, for each of them."""
    different_bits = np.bitwise_xor(many_hashes, one_hash)               # 1 where the bits differ
    return ones_in_byte[different_bits].sum(axis=1, dtype=np.int32)      # count them


# ----- Check b: small colour thumbnails -----
def thumbnail(path, mirrored=False):
    """The image shrunk to 16 x 16 colour pixels, as numbers 0-255."""
    image = open_small(path, 128)
    if mirrored:
        image = ImageOps.mirror(image)
    return np.asarray(image.resize((16, 16), Image.Resampling.BOX), dtype=np.float32)


def thumbnail_difference(new_path, known_path, mirrored=False):
    """Average colour difference between two 16 x 16 thumbnails (0 = identical)."""
    return float(np.abs(thumbnail(new_path, mirrored) - thumbnail(known_path)).mean())


def closest_copy(new_path, new_hash, new_mirrored_hash, known_files, known_hashes):
    """Find a known image that is the same picture as new_path.

    Returns (filename, fingerprint distance, colour difference) of the best match, or None if there is none."""
    normal = bit_distances(new_hash, known_hashes)
    mirrored = bit_distances(new_mirrored_hash, known_hashes)
    best = None
    for distances, is_mirrored in [(normal, False), (mirrored, True)]:
        candidates = np.flatnonzero(distances <= candidate_hash_distance)
        for index in candidates[np.argsort(distances[candidates])][:20]:     # the 20 closest are plenty
            difference = thumbnail_difference(new_path, known_files[index], is_mirrored)
            if difference <= max_thumbnail_difference and (best is None or difference < best[2]):
                best = (known_files[index], int(distances[index]), round(difference, 1))
    return best


# ----- Images we already have: Derm1M and the other extra sources -----
def derm1m_hashes():
    """filename, label, split and hash of every Derm1M image of our 20 classes (hashed once, then read from disk)."""
    derm1m = pd.concat([pd.read_csv(path, keep_default_na=False).assign(split=split)
                        for path, split in zip(derm1m_split_files, ["train", "val"])], ignore_index=True)
    derm1m = derm1m[["filename", "label", "split"]]

    # Reuse the saved hashes; hash only the images that are missing.
    if derm1m_hashes_path.is_file():
        saved = pd.read_csv(derm1m_hashes_path, keep_default_na=False, dtype=str)
        derm1m = derm1m.merge(saved, on="filename", how="left")
        derm1m["hash"] = derm1m["hash"].fillna("")
    else:
        derm1m["hash"] = ""
    missing = derm1m["hash"] == ""
    if missing.any():
        with ThreadPoolExecutor(max_workers=8) as pool:
            new_hashes = list(tqdm(pool.map(file_hash, derm1m.loc[missing, "filename"]),
                                   total=int(missing.sum()), desc="Hashing Derm1M images (once)"))
        derm1m.loc[missing, "hash"] = new_hashes
        output_folder.mkdir(exist_ok=True)
        derm1m[["filename", "hash"]].to_csv(derm1m_hashes_path, index=False)
    return derm1m[derm1m["hash"] != ""].reset_index(drop=True)


def images_we_already_have(this_source):
    """Derm1M images plus the images of every other extra source (their <source>_rows.csv files)."""
    known = derm1m_hashes().assign(source="derm1m")
    for rows_path in sorted(output_folder.glob("*_rows.csv")):
        other = pd.read_csv(rows_path, keep_default_na=False, dtype=str)
        if len(other) == 0 or other["source"].iloc[0] == this_source:
            continue   # empty, or this source's own earlier result
        known = pd.concat([known, other[["filename", "label", "hash"]].assign(split="train", source=other["source"])],
                          ignore_index=True)
    return known


def add_hashes(table):
    """Add the columns hash and mirrored_hash (fingerprints of every new image)."""
    table = table.copy()
    table["hash"] = [file_hash(path) for path in tqdm(table["filename"], desc="Hashing new images")]
    table["mirrored_hash"] = [mirrored_file_hash(path) for path in table["filename"]]
    return table


def remove_copies_of_known_images(table, this_source, matches_path):
    """Drop rows whose picture is the same as a Derm1M image or an image of another extra source.

    table needs the columns filename, label, hash and mirrored_hash. The removed pairs are saved to matches_path."""
    known = images_we_already_have(this_source)
    known_files = known["filename"].tolist()
    known_hashes = hashes_as_bytes(known["hash"])
    split_of = dict(zip(known["filename"], known["split"]))
    source_of = dict(zip(known["filename"], known["source"]))

    # Look for a copy of every new image.
    matches = []
    for path, new_hash, new_mirrored_hash in tqdm(list(zip(table["filename"], hashes_as_bytes(table["hash"]),
                                                           hashes_as_bytes(table["mirrored_hash"]))),
                                                  desc="Looking for copies"):
        match = closest_copy(path, new_hash, new_mirrored_hash, known_files, known_hashes)
        if match:
            matches.append({"filename": path, "copy_of": match[0], "copy_source": source_of[match[0]],
                            "copy_split": split_of[match[0]], "hash_distance": match[1],
                            "thumbnail_difference": match[2]})

    # Save the pairs, so they can be looked at, then drop the copies.
    matches = pd.DataFrame(matches, columns=["filename", "copy_of", "copy_source", "copy_split",
                                             "hash_distance", "thumbnail_difference"])
    matches.merge(table[["filename", "label"]], on="filename").to_csv(matches_path, index=False)
    print("Copies of images we already have:", len(matches),
          "| of which Derm1M validation images:", int((matches["copy_split"] == "val").sum()))
    return table[~table["filename"].isin(matches["filename"])]


def remove_near_copies_inside(table):
    """Drop near-copies inside one source.

    Go through the images in a fixed order. A copy of a kept image with the same label is dropped;
    a copy with a different label is dropped together with the kept image (we cannot tell which is right)."""
    table = table.sort_values("filename").reset_index(drop=True)
    files = table["filename"].tolist()
    hashes = hashes_as_bytes(table["hash"])
    mirrored_hashes = hashes_as_bytes(table["mirrored_hash"])
    keep = np.zeros(len(table), dtype=bool)
    conflict = np.zeros(len(table), dtype=bool)
    for index in range(len(table)):
        kept = np.flatnonzero(keep)
        match = None
        if len(kept):
            match = closest_copy(files[index], hashes[index], mirrored_hashes[index],
                                 [files[k] for k in kept], hashes[kept])
        if match is None:
            keep[index] = True
        else:
            other = files.index(match[0])
            if table.loc[other, "label"] != table.loc[index, "label"]:
                conflict[other] = True
    return table[keep & ~conflict]


def save_rows(table, source, extra_columns):
    """Save external_data/<source>_rows.csv: the standard columns first, then extra_columns."""
    assert set(table["label"]) <= set(class_names), "Unknown diagnosis name"
    assert table["filename"].is_unique
    result = table[row_columns + extra_columns].sort_values(["label", "filename"]).reset_index(drop=True)
    path = output_folder / (source + "_rows.csv")
    result.to_csv(path, index=False)
    print("Saved", len(result), "training rows to", path)
    return result
