#!/usr/bin/env python3
"""Removes the background of the hero car photos (rembg / U2-Net) → hero_N_cut.png with transparency."""
import glob, os
from PIL import Image
from rembg import remove, new_session

session = new_session("isnet-general-use")
for path in sorted(glob.glob(os.path.join(os.path.dirname(__file__), "..", "app/src/main/assets/photos/hero/hero_[0-9].jpg"))):
    out = path.replace(".jpg", "_cut.png")
    im = Image.open(path).convert("RGB")
    cut = remove(im, session=session, post_process_mask=True)
    bbox = cut.getbbox()
    if bbox:
        cut = cut.crop(bbox)
    cut.thumbnail((900, 600))
    cut.save(out, optimize=True)
    print("cutout", out, cut.size)
