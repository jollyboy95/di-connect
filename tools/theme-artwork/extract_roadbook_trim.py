#!/usr/bin/env python3
"""Build Roadbook's decorative trim from the original, approved 1086x366 PNG.

The inclusion masks below are hand-traced strips of stationary trim. Nothing outside
the listed strips is copied into an app asset. This does not attempt to erase text
from a full screenshot, or to infer reusable data from map or media imagery.
"""
import argparse
import hashlib
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw

REFERENCE_SHA = "3371dca4ae8c605681f8fae6e546c008db3371dccc90516d367dc7e8042861db"
CROP = (0, 66, 1086, 354)
# The shapes use coordinates from the original export, before the crop.
ISLANDS = (
    # Thin upper/lower reflected edge. The reference map starts below the upper lip.
    ((65,69),(350,67),(795,67),(1022,71),(1021,77),(790,73),(340,73),(66,77)),
    ((48,344),(170,344),(997,344),(1039,343),(1038,349),(995,351),(166,351),(47,350)),
    # The original dividing bevel, inset from each edge to exclude neighbouring pixels.
    ((797,81),(808,83),(794,89),(783,101),(776,121),(768,144),(759,165),
     (751,189),(742,214),(734,237),(725,261),(716,284),(708,305),(698,327),
     (693,338),(686,339),(690,329),(699,311),(708,287),(716,266),(725,241),
     (733,217),(742,191),(750,167),(759,142),(768,116),(776,98),(785,87)),
    # Left speed shelf lip only, never the presentation (digits and unit) below it.
    ((14,253),(109,253),(155,256),(182,259),(201,266),(217,279),(226,290),
     (244,316),(257,334),(265,339),(259,336),(245,321),(226,296),(214,282),
     (199,272),(181,266),(154,263),(109,260),(14,260)),
)

def feather(distance, span):
    f = min(1, max(0, distance / span))
    return f * f * (3 - 2 * f)

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("approved_original", type=Path)
    p.add_argument("output", type=Path)
    args = p.parse_args()
    if hashlib.sha256(args.approved_original.read_bytes()).hexdigest() != REFERENCE_SHA:
        p.error("Expected the original approved export; don't trace a gallery thumbnail or another render.")
    with Image.open(args.approved_original) as im:
        im = im.convert("RGB").crop(CROP)
    mask_scale = 3
    matte = Image.new("L", im.size)
    for polygon, axis, start, end, fade in zip(ISLANDS,
            (0, 0, 1, 0), (65, 47, 81, 14), (1022, 1039, 339, 265), (34, 32, 9, 12)):
        island = Image.new("L", (im.width * mask_scale, im.height * mask_scale))
        ImageDraw.Draw(island).polygon([(x*mask_scale,(y-CROP[1])*mask_scale)
            for x,y in polygon], fill=238)
        # Keep the exact source colour, but blend the ends into the continuous fallback bevel.
        island = island.resize(im.size,Image.Resampling.BOX)
        box = island.getbbox()
        if box is not None:
            for y in range(box[1], box[3]):
                for x in range(box[0], box[2]):
                    pos = x if axis == 0 else y + CROP[1]
                    strength = feather(min(pos-start,end-pos), fade)
                    island.putpixel((x,y), round(island.getpixel((x,y)) * strength))
        matte = ImageChops.lighter(matte,island)
    assert 0 < sum(a > 0 for a in matte.getdata()) < im.width * im.height * .10
    transparent = Image.new("RGBA", im.size, (0,0,0,0))
    # Zero outside the explicit islands (including behind transparency): do not retain
    # recoverable RGB from a map, media tile or fake speed in the runtime asset.
    source = im.convert("RGBA")
    source.putalpha(matte)
    transparent.alpha_composite(source)
    args.output.parent.mkdir(parents=True,exist_ok=True)
    transparent.save(args.output,optimize=True)

if __name__ == "__main__":
    main()
