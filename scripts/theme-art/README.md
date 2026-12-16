# Offline Android theme artwork

Use the Rust material generator to develop decorative surfaces without adding a
runtime native library. The Android renderer still owns layout, text, projection,
touch behaviour and live values.

To regenerate the Panoramic Horizon media glass, run from the checkout root:

    python3 scripts/theme-art/build_panoramic_media_glass.py

It requires Python 3 and rustc on the design/build workstation only. The two
transparent 2× PNGs are bundled in `drawable-nodpi`; Gradle does not run the
generator. For review, pass `--output` to render into a scratch directory.

Before adopting a finish on another theme, compare native renders at that theme's
target sizes. Keep live readouts and the map unmodified, and preserve each
theme's distinct look rather than applying one finish throughout.
