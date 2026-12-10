# Extra training images from outside Derm1M

Derm1M has few images of some of our 20 diagnoses (for example pityriasis rosea, scabies, cellulitis, impetigo).

- **Sections 3a–3f** of `model/mainmodel.ipynb` download photos of our diagnoses from other public, licensed sources.
- **Section 10a** adds them to the training data.
- **Training only:** the training/validation split and every validation view stay exactly the same, so scores stay
  comparable with earlier runs.
- **This folder** holds only this README and the hand checks (`<source>_review.csv`). The images and other tables are
  saved outside the repository.

---

## 1. How to use

In section 2 of `model/mainmodel.ipynb`:

```python
downloadExternalImages = True    # sections 3a-3e download (files already on disk are reused)
useExternalImages = True         # section 10a adds the photos to the training data
externalImagesFolder = Path("~/DermaXRAI_extra_images").expanduser()
```

- **`downloadExternalImages = False`:** the download sections print "Skipped"; section 10a uses whatever is already
  in `externalImagesFolder`.
- **`useExternalImages = True`:** Swin-T and ResNet18 train on the extra photos too; the ConvNeXt cells use them in runs with
  `data` ending in `plus_external`:
  - `convnext_base_22k_cleandata_v2` and `convnext_base_22k_cleandata_noyt_v2` (trained by default).
  - `convnext_base_22k_external_v1`; compare it with `convnext_base_22k_v1` (same settings, without them).
- **Cross-validation (section 21):** `cvData = "cleaned_plus_external"` (the default) or `"plus_external"` adds the
  extra photos to every training fold; they are never held out. Cell 21.2 first checks that no extra photo is the same
  image or lesion as **any** Derm1M image (not only the validation images, as in section 10a), using
  `tables/derm1m_swin_features.npy` and `tables/external_swin_features.npy`, and stops if one is.

### Folder layout

One folder per source and diagnosis:

```
~/DermaXRAI_extra_images/
    fitzpatrick17k/<diagnosis>/<md5>.jpg
    skindisnet/scabies/SC_<n>.jpg
    wikimedia/<diagnosis>/<title>_<code>.jpg
    openi/<diagnosis>/<PMC id>_<figure>.png
    downloads/SkinDisNet_2.zip
    tables/   <source>_rows.csv      photos each source keeps (filename relative to the folder, label, source, group, ...)
              <source>_steps.csv     images per diagnosis after every step
              <source>_to_review.csv photos waiting for the hand check
              wikimedia_candidates.csv, openi_search_results.csv   saved searches (reused)
              external_*hashes_256.csv                              saved fingerprints (reused; the Derm1M ones are in model/data_audit/)
              derm1m_copies.csv, external_steps.csv                made by section 10a
```

---

## 2. The sources

| Section | Source | What it adds | Licence |
|---|---|---|---|
| 3b | [Fitzpatrick17k](https://github.com/mattgroh/fitzpatrick17k) (Groh et al., CVPR 2021) | Atlas Dermatologico photos of 13 of our diagnoses, most for BCC, lichen planus, SCC, scabies, psoriasis, folliculitis and pityriasis rosea | CC BY-NC-SA 3.0 |
| 3c | [SkinDisNet](https://data.mendeley.com/datasets/yj3md44hxg/2) (Mendeley Data, 2025) | Scabies: smartphone photos from dermatology consultations in Bangladesh, grouped by patient | CC BY-NC 4.0 |
| 3d | [Wikimedia Commons](https://commons.wikimedia.org) and Wikipedia (English and 20 other languages) | Photos of 12 small diagnoses, including cellulitis, impetigo, herpes zoster and bullous pemphigoid | Per file: public domain, CC0, CC BY or CC BY-SA. Author and licence of every file in `wikimedia_rows.csv` |
| 3e | [Open-i](https://openi.nlm.nih.gov) (figures of open-access PubMed Central articles) | Case-report photos of 9 small diagnoses, from articles **not** in Derm1M | Per article: CC BY, CC BY-SA, CC0, CC BY-NC or CC BY-NC-SA (looked up in Europe PMC), saved in `openi_rows.csv` |

### Fitzpatrick17k

- **Only Atlas Dermatologico links still work:** the DermaAmin links (about 12,600 images) return "404 not found".
- **Checked:** every download against the md5 fingerprint in the Fitzpatrick17k table.
- **Dropped:** images the dataset authors marked as wrongly labelled.

### SkinDisNet

- **Download:** the zip once (1.4 GB, mostly unused augmented copies); only the original scabies photos are taken out.
- **Other diagnoses:** eczema types (eczema is already one of our largest classes) or not our classes.

### Wikimedia

- **Labels:** come from the people who uploaded the photos.
- **Dropped by name and categories:** files that are clearly not clinical photos of human skin (micrographs, diagrams,
  drawings, animals, ...).
- **Slow:** Wikimedia allows scripts only a few downloads per minute; the first download takes about two hours.

### Open-i

- **Leak risk:** Derm1M already has figures of about 25,000 PubMed Central articles, grouped by article. A figure from
  an article with another figure in our validation set would leak into training.
- **So:** every article anywhere in Derm1M is skipped, and each new article is its own group (`pubmed:pmc...`, like the
  notebook's PubMed groups).
- **Kept for the hand check only when** the caption names exactly one of our diagnoses and has no sign of histology,
  dermoscopy, scans, charts, "mimicking"/"differential"/"-like" or before/after treatment.

### Checked and not used

| Source | Why not |
|---|---|
| SCIN, ISIC/HAM10000, Kaggle DermNet | Already in Derm1M |
| PAD-UFES-20 | Only adds to classes that are already large |
| DDI | The agreement forbids derivative works; better as a test set |
| PASSION | Needs a request form |
| SD-198 | No official download |
| Atlas Dermatologico directly, DermNet NZ | "All rights reserved" |
| SkinDiseaseBD | Only 197 original photos |
| Kaggle / Hugging Face bundles | No clear source or licence for each image |

---

## 3. The hand check (`wikimedia_review.csv`, `openi_review.csv`)

For Wikimedia and Open-i, only photos marked `keep = yes` in `<source>_review.csv` are used.

- **Columns:** `filename` (as in `tables/<source>_to_review.csv`), `label`, `keep` (`yes` or `no`), `note`.
- **New photos:** listed in `tables/<source>_to_review.csv` and not used until someone checks them; section 3f shows a
  few.
- **The question asked:** is it a clinical photo of human skin, in colour, with no panel that is something else
  (histology, dermoscopy, a chart, an arrow-only close-up of another body part), that plausibly shows the diagnosis?

**Note:** the hand check is **not** a dermatologist's confirmation of the diagnosis.

**Results so far:** Open-i 221 of 481 figures kept; Wikimedia 250 of 1,262 photos kept.

- **Not skin at all:** most dropped Wikimedia files, because the search words also match other things ("BP" petrol
  stations for bullous pemphigoid, roof shingles and the Temple of Apollo Zoster for herpes zoster, barnacles for
  seborrheic keratoses, "MC" for molluscum contagiosum, roses and nudibranchs for rosacea, black-and-white "BW" photos
  for vitiligo).
- **Also dropped:** black-and-white photos, drawings, several panels or before/after pairs, inside the mouth, after
  treatment, a different condition (for example chickenpox under herpes zoster) or a repeat of another photo.

---

## 4. Removing copies of images we already have (section 10a)

Derm1M already contains some of these photos (for example Atlas Dermatologico images with the "SFS" watermark, some in
the validation set). Training on a copy of a validation image would make the validation score too good, so every
extra photo is compared with every Derm1M image of our 20 classes (training, recovered subtypes, validation), and the
extra photos with each other:

1. **Fingerprint:** a 256-bit "difference hash" of every image; images within 48 bits are candidates. A mirrored copy
   of the new image is compared too.
2. **Colour check:** each candidate pair is shrunk to 16 × 16 colour pixels; an average colour difference of at most 12
   (0–255 scale) means the same picture.

- **Why both:** smooth skin gives similar fingerprints for different photos, so a fingerprint alone is not enough.
- **Thresholds from checks by eye** on Fitzpatrick17k: real copies (resized, re-saved or slightly cropped) had a
  colour difference of 2–10; different photos 12 or more.
- **Effect:** with the 64-bit fingerprint tried first, 173 Fitzpatrick17k images counted as copies, almost all of them
  different photos. With these two checks 6 do: 5 real copies (2 of Derm1M validation images) and 1 different photo
  right at the limit (erring on the safe side).
- **Saved:** the removed pairs in `tables/derm1m_copies.csv`.
- **Conflicting copies:** if two near-copies among the extra photos have different diagnoses, both are dropped.

**Note:** heavily cropped or recoloured copies can still slip through.

---

## 5. The same cleaning as the Derm1M training data (section 10a)

The extra photos then get the section 10 checks of the Derm1M training images, with the same switches and limits.
Every image gets frozen ImageNet Swin-T features, and a photo is dropped when it is:

- **A copy of validation:** the same image or lesion (cosine similarity ≥ 0.93) as a Derm1M validation image
  (`dropTrainCopiesOfVal`).
- **A conflicting duplicate:** the same image or lesion as an image with another diagnosis, in Derm1M or among the
  extra photos (`dropConflictingDuplicates`).
- **A likely wrong label** (`dropLikelyWrongLabels`): a probe trained on the cleaned Derm1M training data gives its
  label under 3 % and another diagnosis over 60 %, **and** none of its 15 nearest neighbours from other groups has its
  label.

- **Not applied:** the YouTube caption check.
- **Saved:** every flag in `tables/external_audit_flags.csv`; the Derm1M features once, in
  `tables/derm1m_swin_features.npy`, and the extra photos' features in `tables/external_swin_features.npy` (with
  `_files.csv` listing the image of every row). Section 21 reuses both for its leak check.

---

## 6. Licences

- **All sources allow non-commercial research use**, like Derm1M (CC BY-NC 4.0).
- **Share-alike (CC BY-SA, CC BY-NC-SA):** anything made from the images must be shared under the same licence.
- **Credit (every CC BY licence):** cite the Fitzpatrick17k and SkinDisNet papers, and keep `wikimedia_rows.csv`
  (author, licence and page of every Wikimedia photo) and `openi_rows.csv` (article and licence of every Open-i
  figure) with any trained model or report that uses them.
