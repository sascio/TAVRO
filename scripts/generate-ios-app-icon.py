#!/usr/bin/env python3
"""Generate the 1024px iOS app icon from the existing Android artwork.

The repo's highest-resolution TAVRO icon is the 512px Play Store icon
(app/src/main/ic_launcher-playstore.png, also assets/tavro-logo.png).
There is no 1024px master artwork yet, and the iOS asset catalog needs a
1024x1024 opaque PNG. A plain 2x upscale of this flat red-on-black mark
goes soft on the diagonal edges, so instead this treats the red channel
as a coverage mask: supersample it, tighten the edge with a smoothstep,
downsample to 1024, and composite the brand red over black. The result
keeps the exact shape/composition of the Android icon with clean
anti-aliased edges at 1024px.

When real 1024px master artwork exists, drop it at
iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/app-icon-1024.png and
delete this script; scripts/build-ios-ipa.sh already prefers a committed
icon over generating one.

Usage:
    python3 scripts/generate-ios-app-icon.py [source.png] [output.png]

Requires Pillow. The IPA build script falls back to macOS
`sips` (plain upscale) when Pillow is unavailable, so CI never blocks on
this script.
"""

import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_SOURCE = ROOT / "app/src/main/ic_launcher-playstore.png"
DEFAULT_OUTPUT = (
    ROOT
    / "iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/app-icon-1024.png"
)
# Dominant red of the Android artwork (sampled, not invented).
BRAND_RED = (251, 1, 21)
SIZE = 1024
SUPERSAMPLE = 4096


def generate(source: Path, output: Path) -> None:
    src = Image.open(source).convert("RGB")
    if src.width != src.height:
        raise SystemExit(f"source icon is not square: {src.size}")
    # Red channel = coverage of the mark (background is pure black).
    mask = src.getchannel("R").resize(
        (SUPERSAMPLE, SUPERSAMPLE), Image.LANCZOS
    )
    # Smoothstep tighten: pushes the soft upscale ramp back to a crisp
    # edge while keeping one pixel of anti-aliasing after downsampling.
    lut = []
    for value in range(256):
        t = min(1.0, max(0.0, (value / 255.0 - 0.35) / 0.30))
        lut.append(round(255 * t * t * (3 - 2 * t)))
    mask = mask.point(lut).resize((SIZE, SIZE), Image.LANCZOS)
    icon = Image.composite(
        Image.new("RGB", (SIZE, SIZE), BRAND_RED),
        Image.new("RGB", (SIZE, SIZE), (0, 0, 0)),
        mask,
    )
    output.parent.mkdir(parents=True, exist_ok=True)
    icon.save(output, format="PNG")
    print(f"wrote {output} ({SIZE}x{SIZE}, opaque, from {source})")


if __name__ == "__main__":
    source = Path(sys.argv[1]) if len(sys.argv) > 1 else DEFAULT_SOURCE
    output = Path(sys.argv[2]) if len(sys.argv) > 2 else DEFAULT_OUTPUT
    generate(source, output)
