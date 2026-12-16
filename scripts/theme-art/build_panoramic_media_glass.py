"""Regenerate both decorated Panoramic Horizon music-card drawables offline."""
import argparse
from pathlib import Path
import shutil
import struct
import subprocess
import tempfile
import zlib


def chunk(tag, payload):
    return (struct.pack(">I", len(payload)) + tag + payload
            + struct.pack(">I", zlib.crc32(tag + payload)))


def png(width, height, rgba):
    stride = width * 4
    if len(rgba) != stride * height:
        raise ValueError("Wrong raster dimensions")
    # PNG's Sub filter stores the difference from the pixel to the left.
    data = bytearray()
    for start in range(0, len(rgba), stride):
        row = rgba[start:start + stride]
        data.extend(b"\x01" + row[:4])
        data.extend((a - b) & 255 for a, b in zip(row[4:], row))
    return (b"\x89PNG\r\n\x1a\n"
            + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(data, 9))
            + chunk(b"IEND", b""))


def main():
    here = Path(__file__).resolve().parent
    repo = here.parent.parent
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--rustc", default=shutil.which("rustc") or "rustc")
    parser.add_argument("--output", type=Path, default=repo / "common/src/main/res/drawable-nodpi")
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        work = Path(tmp)
        binary = work / "material"
        subprocess.run([args.rustc, "-O", str(here / "panoramic_media_glass.rs"),
                        "-o", str(binary)], check=True)
        subprocess.run([str(binary), str(work)], check=True)
        for height, suffix in ((67, ""), (75, "_wrapped")):
            rgba = (work / f"media-{height}-2x.rgba").read_bytes()
            (args.output / f"panoramic_horizon_media_glass{suffix}.png").write_bytes(
                png(454, height * 2, rgba))


if __name__ == "__main__":
    main()
