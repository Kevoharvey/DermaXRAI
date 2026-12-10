# 🌍 Extra training images from outside Derm1M

Derm1M has few images of some of our 20 diagnoses (for example pityriasis rosea, scabies, cellulitis, impetigo).

- **Sections 3a–3f** of `model/mainmodel.ipynb` download photos of our diagnoses from other public, licensed sources.
- **Section 10a** adds them to the training data.
- **Training only:** the training/validation split and every validation view stay exactly the same, so scores stay
  comparable with earlier runs.
- **This folder** holds only this README and the hand checks (`<source>_review.csv`). The images and other tables are
  saved outside the repository.

---

## 1.  ▶️ How to use

In section 2 of `model/mainmodel.ipynb`:

```python
downloadExternalImages = True    # sections 3a-3e download (files already on disk are reused)
useExternalImages = True         # section 10a adds the photos to the training data
externalImagesFolder = Path("~/DermaXRAI_extra_images").expanduser()
```

- **`downloadExternalImages = False`:** the download sections print "Skipped"; section 10a uses whatever is already
  in `externalImagesFolder`.
- **`useExternalImages = True`:** Part 2 trains on the extra photos too; Part 3 uses them in runs with
  `data="plus_external"`. Compare `convnext_base_22k_external_v1` with `convnext_base_22k_v1` (same settings, without
  them).

Then run the notebook as usual. With `download_external_images = False` the download sections print "Skipped" and
section 10a uses whatever is already in `external_images_folder`. With `use_external_images = True`, Part 2 trains on
the extra photos too, and Part 3 uses them in the runs whose `data` ends in `plus_external`: `convnext_base_22k_cleandata_v2` and
`convnext_base_22k_cleandata_noyt_v2` (trained by default) and `convnext_base_22k_external_v1` (compare it with
`convnext_base_22k_v1`, which has the same settings without them).

### 🗂️ Folder layout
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

## 2.  📚 The sources

| Section | Source | What it adds | Licence |
|---|---|---|---|
| 3b | [Fitzpatrick17k](https://github.com/mattgroh/fitzpatrick17k) (Groh et al., CVPR 2021) | Atlas Dermatologico photos of 13 of our diagnoses, most for BCC, lichen planus, SCC, scabies, psoriasis, folliculitis and pityriasis rosea | CC BY-NC-SA 3.0 |
| 3c | [SkinDisNet](https://data.mendeley.com/datasets/yj3md44hxg/2) (Mendeley Data, 2025) | Scabies: smartphone photos from dermatology consultations in Bangladesh, grouped by patient | CC BY-NC 4.0 |
| 3d | [Wikimedia Commons](https://commons.wikimedia.org) and Wikipedia (English and 20 other languages) | Photos of 12 small diagnoses, including cellulitis, impetigo, herpes zoster and bullous pemphigoid | Per file: public domain, CC0, CC BY or CC BY-SA. Author and licence of every file are in `wikimedia_rows.csv` |
| 3e | [Open-i](https://openi.nlm.nih.gov) (figures of open-access PubMed Central articles) | Case-report photos of 9 small diagnoses, from articles that are **not** in Derm1M | Per article: CC BY, CC BY-SA, CC0, CC BY-NC or CC BY-NC-SA (looked up in Europe PMC), saved in `openi_rows.csv` |

**Fitzpatrick17k:** only the Atlas Dermatologico links still work; the DermaAmin links (about 12,600 images) return
"404 not found". Every download is checked against the md5 fingerprint in the Fitzpatrick17k table. Images the dataset
authors marked as wrongly labelled are dropped.

**SkinDisNet:** the zip is downloaded once (1.4 GB, mostly augmented copies that are not used) and only the original
scabies photos are taken out of it. Its other diagnoses are eczema types (eczema is already one of our largest classes)
or not one of our classes.

**Wikimedia:** Commons labels come from the people who uploaded the photos. Files that are clearly not clinical photos
of human skin (micrographs, diagrams, drawings, animals, ...) are dropped by their name and categories. Wikimedia
allows scripts only a few downloads per minute, so the first download takes about two hours.

**Open-i:** Derm1M already has figures of about 25,000 PubMed Central articles and groups them by article. A figure
from an article with another figure in our validation set would leak into training, so every article that appears
anywhere in Derm1M is skipped, and each new article is its own group (`pubmed:pmc...`, written like the notebook's
PubMed groups). Figures are kept for the hand check only when the caption names exactly one of our diagnoses and has
no sign of histology, dermoscopy, scans, charts, "mimicking"/"differential"/"-like" or before/after treatment.

**Sources checked and not used:** SCIN (already in Derm1M), ISIC/HAM10000 and the Kaggle DermNet set (already in
Derm1M), PAD-UFES-20 (only adds to classes that are already large), DDI (agreement forbids derivative works; better as a
test set), PASSION (needs a request form), SD-198 (no official download), Atlas Dermatologico directly and DermNet NZ
("All rights reserved"), SkinDiseaseBD (197 original photos), and Kaggle/Hugging Face bundles without a clear source or
licence for each image.

## The hand check (`wikimedia_review.csv`, `openi_review.csv`)

For Wikimedia and Open-i only photos marked `keep = yes` in `<source>_review.csv` are used. The file has the columns
`filename` (as in `tables/<source>_to_review.csv`), `label`, `keep` (`yes` or `no`) and `note`. New photos that are
not in it yet are listed in `tables/<source>_to_review.csv` and are not used until someone checks them; section 3f
shows a few of them.

The check asks: is it a clinical photo of human skin, in colour, with no panel that is something else (histology,
dermoscopy, a chart, an arrow-only close-up of another body part), that plausibly shows the diagnosis? It is **not** a
dermatologist's confirmation of the diagnosis.

Results so far: Open-i 221 of 481 figures kept; Wikimedia 250 of 1,262 photos kept. Most Wikimedia files that were
dropped are not skin photos at all, because the search words also match other things ("BP" petrol stations for bullous
pemphigoid, roof shingles and the Temple of Apollo Zoster for herpes zoster, barnacles for seborrheic keratoses, "MC"
for molluscum contagiosum, roses and nudibranchs for rosacea, black-and-white "BW" photos for vitiligo). Wikimedia
photos were also dropped when they were in black and white, drawings, several panels or before/after pairs, inside the
mouth, after treatment, a different condition (for example chickenpox under herpes zoster) or a repeat of another photo.

## Removing copies of images we already have (section 10a)

Derm1M already contains some of these photos (for example Atlas Dermatologico images with the "SFS" watermark, some of
them in the validation set). Training on a copy of a validation image would make the validation score too good, so
every extra photo is compared with all Derm1M images of our 20 classes (training, recovered subtypes and validation),
and the extra photos are compared with each other:

1. A 256-bit fingerprint ("difference hash") of every image; images within 48 bits are candidates.
   A mirrored copy of the new image is compared too.
2. For each candidate, both images are shrunk to 16 x 16 colour pixels; an average colour difference of at most 12
   (0-255 scale) means the same picture.

A fingerprint alone is not enough for skin photos: smooth skin gives similar fingerprints for different photos.
Checked by eye on Fitzpatrick17k, real copies (resized, re-saved or slightly cropped) had a colour difference of 2-10
and different photos 12 or more. With the 64-bit fingerprint we first tried, 173 Fitzpatrick17k images counted as
copies, but almost all of them were different photos; with these two checks 6 do, 5 of them real copies (2 of Derm1M
validation images) and 1 different photo right at the limit (it errs on the safe side). The removed pairs are saved in
`tables/derm1m_copies.csv`. If two near-copies among the extra photos have different diagnoses, both are dropped.
Heavily cropped or recoloured copies can still slip through.

## The same cleaning as the Derm1M training data (section 10a)

After that, the extra photos get the checks section 10 gives the Derm1M training images, with the same switches and
limits. Every image gets frozen ImageNet Swin-T features, and a photo is dropped when it is:

- the same image or lesion (cosine similarity of at least 0.93) as a Derm1M validation image (`drop_train_copies_of_val`),
- the same image or lesion as an image with another diagnosis, in Derm1M or among the extra photos
  (`drop_conflicting_duplicates`),
- a likely wrong label (`drop_likely_wrong_labels`): a probe trained on the cleaned Derm1M training data gives its
  label less than 3% and another diagnosis over 60%, and none of its 15 nearest neighbours from other groups has its
  label.

- **Not applied:** the YouTube caption check.
- **Saved:** every flag in `tables/external_audit_flags.csv`; the Derm1M features once, in
  `tables/derm1m_swin_features.npy`.

---

## 6.  ⚖️ Licences

- **All sources allow non-commercial research use**, like Derm1M (CC BY-NC 4.0).
- **Share-alike (CC BY-SA, CC BY-NC-SA):** anything made from the images must be shared under the same licence.
- **Credit (every CC BY licence):** cite the Fitzpatrick17k and SkinDisNet papers, and keep `wikimedia_rows.csv`
  (author, licence and page of every Wikimedia photo) and `openi_rows.csv` (article and licence of every Open-i
  figure) with any trained model or report that uses them.
