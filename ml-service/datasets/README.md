# Dataset for complaint-category image classification

Populate this folder with **real, labelled photos** before running `training/train_model.py`.
Nothing in here is pre-filled with fake or placeholder data - an empty/synthetic dataset
would produce a meaningless model, so the training script refuses to run on too few images.

## Expected layout

```
datasets/
  sanitation/      *.jpg / *.png  - overflowing bins, garbage piles, litter
  road_damage/     *.jpg / *.png  - potholes, cracked/broken roads
  water/           *.jpg / *.png  - leaks, pipe bursts, waterlogging
  electricity/     *.jpg / *.png  - exposed/damaged wiring, transformer issues
  street_light/    *.jpg / *.png  - broken/non-functional street lights
  drainage/        *.jpg / *.png  - blocked/overflowing drains, sewage
  public_area/     *.jpg / *.png  - damaged public property, parks, benches
  other/           *.jpg / *.png  - anything that doesn't fit the above
```

## Guidance

- Aim for **at least 50-100 images per category** for a student-project-quality model;
  more (500+) will meaningfully improve accuracy.
- Use varied angles, lighting, and locations - a model trained on near-identical photos
  will not generalize to real citizen-submitted images.
- Keep an eye on class balance - wildly uneven category sizes bias the model toward
  whichever category has the most images.
- You can source images from: your own phone photos of local civic issues, publicly
  licensed image datasets (check the license before using), or your municipality's own
  open records, where available. Do not scrape/use images without appropriate rights.

## After training

`train_model.py` prints the *actual* validation accuracy it achieved - report that
number honestly in your documentation/presentation, whatever it is. Do not claim a
higher accuracy than what was measured.
