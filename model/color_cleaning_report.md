# Full dataset cleaning and colour audit: 26 October 2026

---

## 1. Completed work

- **Inspected:** **423,016 extracted image files** across all nine source directories.
- **Manifests:** the training and official manifests account for every audited file: no missing manifest files, no
  extra files.
- **Result:** every file decoded and passed the current colour-policy checks.

**Note:** a file-integrity/colour result, not proof that every diagnosis label is correct.

---

## 2. Original pixel modes

| Mode | Images | Handling when loaded |
| --- | ---: | --- |
| RGB | 422,203 | Apply embedded ICC-to-sRGB conversion when available |
| RGBA | 675 | Convert colour, then composite alpha onto white |
| L (grayscale) | 85 | Copy the grey channel into three RGB channels |
| P (indexed palette) | 53 | Expand the palette; keep transparency before compositing |
| Total | 423,016 | Three-channel RGB input |

### Colour profiles

- **Transparency:** 679 images have alpha/transparency metadata.
- **Embedded ICC profiles:** 2,741 images, including 1,053 Display P3 and 28 Adobe RGB / Adobe RGB (1998), plus sRGB
  and monitor-specific profiles.
  - Every valid profile is converted to sRGB with Pillow ImageCms.
  - RGB pixel mode alone does not mean a file is sRGB.
- **No profile:** the other 420,275 images.
  - Untagged RGB/grayscale web images are **assumed sRGB**, and that assumption is recorded per image.
  - A missing profile cannot be used to reconstruct the original camera/display colour space.
  - EXIF colour-space tags and PNG gamma are recorded too; an "uncalibrated" EXIF tag is not taken as proof of
    Adobe RGB.

### Problem files

- **None found:** no corrupt files, invalid profiles, high-bit-depth or multi-frame images. Tests still cover how such
  cases are held for review.
- **Small:** 1,855 images are under 64 pixels on at least one side.
- **Low contrast:** 305 images, under the review threshold. Flagged, not used as an automatic skin-tone/brightness
  filter.
- These counts include unlabelled/out-of-scope and official images.

---

## 3. Label and image cleaning

The full 413,210-row training manifest was processed **before** selecting the 20 classes:

| Stage | Images/rows |
| --- | ---: |
| Original training rows | 413,210 |
| Excluded unknown, multi-diagnosis, or conflicting filename targets | 143,923 |
| Additional single-label images excluded by uncertain-caption screen | 4,834 |
| Remaining single-label candidates | 264,453 |
| Excluded because their source/case group also appears in the official set | 77,788 |
| Candidates checked for image quality/duplicate content | 186,665 |
| Excluded identical-pixel images with contradictory labels | 1,142 |
| Excluded repeated same-label copies, retaining one representative | 923 |
| Excluded images smaller than 64 pixels on the shorter side | 764 |
| Excluded training copies of readable official images | 171 |
| Full cleaned single-label candidate pool | **183,665** |

- **Removal reasons:** mutually exclusive.
- **Uncertain-caption screen:** flags 9,455 raw rows overall; some were already excluded by label rules, so it removes
  4,834 more single-label candidates. Flagged captions are saved for review and never used to guess replacement
  diagnoses.
- **Broad pool:** keeps 14,358 raw normalised label strings, many outside the task. It is structurally cleaned, not a
  medically curated 14,358-class dataset.
- **Training uses only the 20 selected labels.** Duplicate conflicts are checked across the broad pool before that
  restriction.

---

## 4. Prepared 20-class experiment

All 20 labels passed the image/group/source requirements: **45,972 images** after cleaning.

| Purpose | Images |
| --- | ---: |
| Full training partition | 36,777 |
| Training sample per epoch | **6,000** (300 per class) |
| Validation sample per epoch | **1,000** (50 per class) |
| Full internal validation partition | **9,195** |
| Official held-out inputs | 9,806 |

- **No overlap:** training and full internal validation share no source/case groups and no canonical-pixel hashes.
- **Unique pixels:** the cleaned pool has unique canonical pixel hashes, and none match the readable official images.
- **Official rows:** unchanged, in the same order. The official CSV has no diagnosis labels, so it still cannot give a
  measured test accuracy.

**Note:** source/case grouping is a proxy; patient independence cannot be guaranteed without patient identifiers.

---

## 5. Saved outputs

- Full per-image mode/profile/colour/integrity report:
  [`image_color_audit.csv`](../dataset/processed/color_audit_v1/image_color_audit.csv)
- Machine-readable colour summary:
  [`summary.json`](../dataset/processed/color_audit_v1/summary.json)
- Full cleaned pool:
  [`cleaned_single_label_manifest.csv`](../dataset/processed/student_v4_color_20/cleaned_single_label_manifest.csv)
- Excluded images and their reasons:
  [`removed_training_images.csv`](../dataset/processed/student_v4_color_20/removed_training_images.csv)
- Per-class support and selected lists:
  [`split_support.csv`](../dataset/processed/student_v4_color_20/split_support.csv),
  [`train.csv`](../dataset/processed/student_v4_color_20/train.csv),
  [`val.csv`](../dataset/processed/student_v4_color_20/val.csv),
  [`val_full.csv`](../dataset/processed/student_v4_color_20/val_full.csv)
- Notebook with the shared colour-correct loader: `testing_2.ipynb` (since replaced by [`mainmodel.ipynb`](mainmodel.ipynb), which keeps the same loader as `load_image`)

- **Originals kept:** colour standardisation happens at load time; no second lossy copy of every image.
- **Audit cache:** reused only when the policy version, file size and modification time match.
- **Output folder:** `student_v4_color_20/`, so earlier runs are kept.
- **`DOWNLOAD_IMAGES`:** now defaults to `False`.

---

## 6. Verification

- **24 regression checks passed:** ICC conversion, transparency, nested EXIF tags, invalid profiles/high-bit-depth
  review, cache invalidation, labels, duplicates, groups, prediction row order.
- **Prepared files passed:** balanced sample counts, unique cleaned pixels, minimum sizes, no training/validation/
  official pixel overlap, unchanged official rows.
- No model was trained for this cleaning task.

References: [Pillow ImageCms](https://pillow.readthedocs.io/en/stable/reference/ImageCms.html) and
[Pillow image modes](https://pillow.readthedocs.io/en/stable/handbook/concepts.html).
