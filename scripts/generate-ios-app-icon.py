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
    python3 scripts/generate-ios-app-icon.py --check [icon.png]

--check validates an existing icon without regenerating it: exactly
1024x1024, no alpha channel / fully opaque, and not blank (the mark
must actually be present). Expert R round 4: previously only the
source size was checked, never opacity or that the mark survived, so
a transparent or blank icon could pass into the .app (Expert N gap 6;
scripts/verify-ipa-gate.py now checks the icon inside the built IPA
the same way). Generation also self-checks its output and writes
atomically, so a failed run never leaves a half-written icon that the
build script would then prefer over regenerating.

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


def check(icon_path: Path) -> None:
    """Fail unless icon_path is a 1024x1024, opaque, non-blank PNG."""
    if not icon_path.is_file():
        raise SystemExit(f"icon not found: {icon_path}")
    with Image.open(icon_path) as icon:
        if icon.format != "PNG":
            raise SystemExit(f"icon is not PNG: {icon.format}")
        if icon.size != (SIZE, SIZE):
            raise SystemExit(f"icon must be {SIZE}x{SIZE}, got {icon.size}")
        if "A" in icon.getbands() or "transparency" in icon.info:
            alpha = icon.convert("RGBA").getchannel("A")
            if alpha.getextrema()[0] != 255:
                raise SystemExit("icon has transparency; iOS app icons must be opaque")
        # Non-blank: some pixels near brand red, corners near black.
        rgb = icon.convert("RGB")
        red_max = rgb.getchannel("R").getextrema()[1]
        corners = [rgb.getpixel(p) for p in
                   ((0, 0), (SIZE - 1, 0), (0, SIZE - 1), (SIZE - 1, SIZE - 1))]
        if red_max < 200:
            raise SystemExit(f"icon looks blank: max red channel {red_max}, mark missing")
        if any(max(c) > 32 for c in corners):
            raise SystemExit(f"icon corners must be near-black background, got {corners}")
    print(f"icon OK: {icon_path} ({SIZE}x{SIZE}, opaque, mark present)")


def generate(source: Path, output: Path) -> None:
    src = Image.open(source).convert("RGB")
    if src.width != src.height:
        raise SystemExit(f"source icon is not square: {src.size}")
    if src.width < 512:
        raise SystemExit(f"source icon too small to derive 1024px from: {src.size}")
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
    tmp = output.with_suffix(".png.tmp")
    icon.save(tmp, format="PNG")
    check(tmp)
    tmp.replace(output)
    print(f"wrote {output} ({SIZE}x{SIZE}, opaque, from {source})")


if __name__ == "__main__":
    if len(sys.argv) > 1 and sys.argv[1] == "--check":
        check(Path(sys.argv[2]) if len(sys.argv) > 2 else DEFAULT_OUTPUT)
    else:
        source = Path(sys.argv[1]) if len(sys.argv) > 1 else DEFAULT_SOURCE
        output = Path(sys.argv[2]) if len(sys.argv) > 2 else DEFAULT_OUTPUT
        generate(source, output)
