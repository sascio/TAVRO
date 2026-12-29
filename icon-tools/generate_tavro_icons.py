#!/usr/bin/env python3
"""Generate TAVRO's own ImageVector icon set from pinned upstream icon sources.

Why: the multiplatform (iOS) conversion cannot rely on the AndroidX
material-icons-extended artifact, so the icons TAVRO actually uses are
generated into TAVRO's own icon set (`TavroIconSet`) with identical path
data, viewport, fill and autoMirror flags. Call sites only change the
qualifier: `Icons.Outlined.Check` -> `TavroIconSet.Outlined.Check`, and
`Icons.AutoMirrored.Outlined.ArrowBack` ->
`TavroIconSet.AutoMirrored.Outlined.ArrowBack`. Layout, tint and size API
are unchanged, so the UI look does not change.

Source of truth: the sources jars of the exact icon artifact version the
app already ships (Compose BOM 2024.11.00 -> material-icons 1.7.5),
downloaded from Google Maven into icon-tools/.cache (git-ignored). The
generated file carries only the upstream open-source licence header.

Usage:
  python3 icon-tools/generate_tavro_icons.py            # regenerate
  python3 icon-tools/generate_tavro_icons.py --check    # fail on drift
  python3 icon-tools/generate_tavro_icons.py --scan     # remaining imports
  python3 icon-tools/generate_tavro_icons.py --convert  # rewrite call sites

--convert only rewrites files whose every `Icons.*` use (and every
non-wildcard material-icon import) is already in the manifest. Wildcard
imports (`outlined.*`, `filled.*`, ...) are handled by enumerating the
file's actual `Icons.*` uses: if every use is generated, the wildcard
import can be dropped safely; if any use is not generated yet, the file
is left untouched. In converted files the material-icon imports are
removed entirely and replaced by one `com.tavro.ui.icons.TavroIconSet`
import. Files that still use icons outside the manifest are left
untouched until those icons are generated.

To grow the set: add lines to icon-tools/icons-manifest.txt
(`outlined/Check`, `automirrored/outlined/ArrowBack`, `filled/Star`, ...),
rerun this script, then --convert. When no material-icon imports remain,
the material-icons-extended dependency can be dropped.
"""

from __future__ import annotations

import argparse
import re
import sys
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MANIFEST = ROOT / "icon-tools" / "icons-manifest.txt"
CACHE = ROOT / "icon-tools" / ".cache"
OUTPUT = ROOT / "app/src/main/java/com/tavro/ui/icons/TavroIconSet.kt"
APP_SRC = ROOT / "app/src/main"

# Compose BOM 2024.11.00 (gradle/libs.versions.toml) pins this version.
ICONS_VERSION = "1.7.5"
ARTIFACTS = ("material-icons-core-android", "material-icons-extended-android")
MAVEN = "https://dl.google.com/dl/android/maven2/androidx/compose/material"

SEGMENT_NAMES = {
    "automirrored": "AutoMirrored",
    "outlined": "Outlined",
    "filled": "Filled",
    "rounded": "Rounded",
    "sharp": "Sharp",
    "twotone": "TwoTone",
}

LICENCE_HEADER = """/*
 * Copyright 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
"""


def read_manifest() -> list[str]:
    entries = []
    for line in MANIFEST.read_text().splitlines():
        line = line.strip()
        if line and not line.startswith("#"):
            entries.append(line)
    if len(entries) != len(set(entries)):
        raise SystemExit("duplicate entries in icons-manifest.txt")
    return sorted(entries)


def ensure_sources() -> list[zipfile.ZipFile]:
    CACHE.mkdir(parents=True, exist_ok=True)
    jars = []
    for artifact in ARTIFACTS:
        name = f"{artifact}-{ICONS_VERSION}-sources.jar"
        path = CACHE / name
        if not path.exists():
            url = f"{MAVEN}/{artifact}/{ICONS_VERSION}/{name}"
            print(f"downloading {url}")
            urllib.request.urlretrieve(url, path)
        jars.append(zipfile.ZipFile(path))
    return jars


def read_icon_source(jars: list[zipfile.ZipFile], entry: str) -> str:
    member = f"commonMain/androidx/compose/material/icons/{entry}.kt"
    for jar in jars:
        if member in jar.namelist():
            return jar.read(member).decode("utf-8")
    raise SystemExit(f"icon not found in pinned sources: {entry}")


def parse_icon(entry: str, source: str) -> dict:
    # Whitespace-tolerant: some upstream headers wrap, e.g.
    # `autoMirror =\n                true`.
    head = re.search(
        r'materialIcon\(\s*name\s*=\s*"([^"]+)"'
        r'(?:\s*,\s*autoMirror\s*=\s*(true|false))?\s*\)',
        source,
    )
    if not head:
        raise SystemExit(f"cannot parse materialIcon header for {entry}")
    paths = []
    for match in re.finditer(
        r"materialPath(?:\(([^)]*)\))? \{\n(.*?)\n\s*\}", source, re.DOTALL
    ):
        params, body = (match.group(1) or "").strip(), match.group(2)
        commands = [line.strip() for line in body.splitlines() if line.strip()]
        paths.append((params, commands))
    if not paths:
        raise SystemExit(f"no materialPath blocks for {entry}")
    segments = entry.split("/")
    return {
        "entry": entry,
        "name": head.group(1),
        "auto_mirror": head.group(2) == "true",
        "groups": [SEGMENT_NAMES[s] for s in segments[:-1]],
        "property": segments[-1],
        "paths": paths,
    }


def render_icon(icon: dict, indent: str) -> list[str]:
    lines = [f"{indent}val {icon['property']}: ImageVector by lazy {{"]
    mirror = ", autoMirror = true" if icon["auto_mirror"] else ""
    lines.append(f'{indent}    tavroIcon(name = "{icon["name"]}"{mirror}) {{')
    for params, commands in icon["paths"]:
        args = []
        fill_alpha = re.search(r"fillAlpha = ([\d.]+f)", params)
        if fill_alpha:
            args.append(f"fillAlpha = {fill_alpha.group(1)}")
        fill_type = re.search(r"pathFillType = PathFillType\.(\w+)", params)
        if fill_type:
            args.append(f"pathFillType = PathFillType.{fill_type.group(1)}")
        joined = ", ".join(args)
        lines.append(f"{indent}        tavroPath({joined}) {{")
        lines.extend(f"{indent}            {cmd}" for cmd in commands)
        lines.append(f"{indent}        }}")
    lines.append(f"{indent}    }}")
    lines.append(f"{indent}}}")
    return lines


def render(icons: list[dict]) -> str:
    # Group icons by their qualifier path, preserving manifest order.
    tree: dict = {}
    for icon in icons:
        node = tree
        for group in icon["groups"]:
            node = node.setdefault(group, {})
        node.setdefault("_icons", []).append(icon)

    def render_node(node: dict, indent: str) -> list[str]:
        lines: list[str] = []
        for group in sorted(k for k in node if k != "_icons"):
            lines.append(f"{indent}object {group} {{")
            inner = render_node(node[group], indent + "    ")
            while inner and inner[-1] == "":
                inner.pop()
            lines.extend(inner)
            lines.append(f"{indent}}}")
            lines.append("")
        for icon in node.get("_icons", []):
            lines.extend(render_icon(icon, indent))
            lines.append("")
        return lines

    body = render_node(tree, "    ")
    while body and body[-1] == "":
        body.pop()

    return (
        LICENCE_HEADER
        + """
// Generated by icon-tools/generate_tavro_icons.py from
// icon-tools/icons-manifest.txt. Do not edit by hand; add the icon to the
// manifest and rerun the generator. Path data, viewport, fill and
// autoMirror flags are identical to the pinned upstream icon sources
// (material-icons 1.7.5, via Compose BOM 2024.11.00), so replacing
// `Icons.` with `TavroIconSet.` at a call site does not change the UI.

package com.tavro.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.DefaultFillType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * TAVRO's own icon set. Only Compose UI graphics types are used, so this
 * file can move to commonMain unchanged in the multiplatform conversion.
 */
object TavroIconSet {

"""
        + "\n".join(body)
        + """
}

private fun tavroIcon(
    name: String,
    autoMirror: Boolean = false,
    block: ImageVector.Builder.() -> ImageVector.Builder,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
    autoMirror = autoMirror,
).block().build()

private fun ImageVector.Builder.tavroPath(
    fillAlpha: Float = 1f,
    pathFillType: PathFillType = DefaultFillType,
    pathBuilder: PathBuilder.() -> Unit,
) = path(
    fill = SolidColor(Color.Black),
    fillAlpha = fillAlpha,
    stroke = null,
    strokeAlpha = 1f,
    strokeLineWidth = 1f,
    strokeLineCap = StrokeCap.Butt,
    strokeLineJoin = StrokeJoin.Bevel,
    strokeLineMiter = 1f,
    pathFillType = pathFillType,
    pathBuilder = pathBuilder,
)
"""
    )


IMPORT_RE = re.compile(r"^import androidx\.compose\.material\.icons\.([\w.*]+)$", re.M)
# Word boundary matters: without it, TAVRO's own `TavroIcons.Home.outlined`
# matches as an `Icons.Home.outlined` use and blocks conversion of the file.
# The optional prefix covers fully-qualified uses
# (`androidx.compose.material.icons.Icons.Outlined.X`, as SettingsModels
# had): without consuming it, conversion would leave a dangling
# `androidx.compose.material.icons.TavroIconSet...` that does not compile.
USE_RE = re.compile(
    r"(?:androidx\.compose\.material\.icons\.)?"
    r"\bIcons\.((?:AutoMirrored\.)?\w+)\.(\w+)"
)


def manifest_qualifiers(entries: list[str]) -> dict[tuple[str, str], str]:
    """(qualifier, property) -> TavroIconSet replacement prefix."""
    result = {}
    for entry in entries:
        segments = entry.split("/")
        qualifier = ".".join(SEGMENT_NAMES[s] for s in segments[:-1])
        result[(qualifier, segments[-1])] = f"TavroIconSet.{qualifier}.{segments[-1]}"
    return result


def scan(entries: list[str]) -> int:
    generated = set(entries)
    remaining: dict[str, int] = {}
    files = 0
    for path in APP_SRC.rglob("*.kt"):
        text = path.read_text(errors="ignore")
        imports = IMPORT_RE.findall(text)
        if imports:
            files += 1
        for imp in imports:
            if imp == "Icons" or "*" in imp:
                continue
            entry = imp.replace(".", "/")
            if entry not in generated:
                remaining[imp] = remaining.get(imp, 0) + 1
        # Wildcard imports hide which icons a file uses; count the actual
        # `Icons.*` uses in those files so the remaining set is complete.
        fq_uses = "androidx.compose.material.icons.Icons." in text
        if any("*" in imp for imp in imports) or fq_uses:
            segment = {v: k for k, v in SEGMENT_NAMES.items()}
            seen = set()
            for qualifier, prop in USE_RE.findall(text):
                parts = qualifier.split(".")
                if parts[0] not in segment:
                    continue
                entry = "/".join(segment[p] for p in parts) + "/" + prop
                already = entry.replace("/", ".") in imports
                if entry not in generated and entry not in seen and not already:
                    seen.add(entry)
                    dotted = entry.replace("/", ".")
                    remaining[dotted] = remaining.get(dotted, 0) + 1
    print(f"files importing material icons: {files}")
    print(f"generated icons in manifest: {len(generated)}")
    print(f"distinct import paths not yet generated: {len(remaining)}")
    for imp, count in sorted(remaining.items(), key=lambda kv: -kv[1]):
        print(f"  {count:3d}  {imp}")
    return 0


def convert(entries: list[str]) -> int:
    qualifiers = manifest_qualifiers(entries)
    entry_set = set(entries)
    changed = 0
    for path in sorted(APP_SRC.rglob("*.kt")):
        text = path.read_text(errors="ignore")
        imports = IMPORT_RE.findall(text)
        if not imports and "androidx.compose.material.icons.Icons." not in text:
            continue
        # Wildcard imports (outlined.*, filled.*, ...) do not name the
        # icons they bring in, so they cannot be checked against the
        # manifest directly. They are safe to drop only when every
        # actual `Icons.*` use in the file is already generated (checked
        # below); a single not-yet-generated use leaves the file alone.
        icon_imports = [
            imp for imp in imports if imp != "Icons" and "*" not in imp
        ]
        if any(imp.replace(".", "/") not in entry_set for imp in icon_imports):
            continue
        uses = USE_RE.findall(text)
        if not uses or any(use not in qualifiers for use in uses):
            continue
        # Guard: every `Icons.` occurrence must be one of the matched
        # uses. An unmatched occurrence (e.g. a bare `Icons.Outlined`
        # reference) could still need the material imports, so skip.
        if len(re.findall(r"\bIcons\.", text)) != len(uses):
            continue
        new_text = USE_RE.sub(
            lambda m: qualifiers[(m.group(1), m.group(2))], text
        )
        # Drop every material-icon import and insert the TavroIconSet
        # import in alphabetical position within the import block.
        tavro_import = "import com.tavro.ui.icons.TavroIconSet\n"
        lines = [
            line
            for line in new_text.splitlines(keepends=True)
            if not IMPORT_RE.match(line.rstrip("\n"))
        ]
        insert_at = None
        for i, line in enumerate(lines):
            if line.startswith("import "):
                if line > tavro_import:
                    insert_at = i
                    break
                insert_at = i + 1
        if insert_at is None:
            continue
        if tavro_import not in lines:
            lines.insert(insert_at, tavro_import)
        new_text = "".join(lines)
        if new_text != text:
            path.write_text(new_text)
            changed += 1
            print(f"converted {path.relative_to(ROOT)}")
    print(f"converted files: {changed}")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="fail if output drifts")
    parser.add_argument("--scan", action="store_true", help="list remaining imports")
    parser.add_argument("--convert", action="store_true", help="rewrite call sites")
    args = parser.parse_args()

    entries = read_manifest()
    if args.scan:
        return scan(entries)
    if args.convert:
        return convert(entries)

    jars = ensure_sources()
    icons = [parse_icon(entry, read_icon_source(jars, entry)) for entry in entries]
    generated = render(icons)
    if args.check:
        current = OUTPUT.read_text() if OUTPUT.exists() else ""
        if current != generated:
            print("TavroIconSet.kt is out of date; rerun the generator")
            return 1
        print(f"TavroIconSet.kt up to date ({len(icons)} icons)")
        return 0
    OUTPUT.write_text(generated)
    print(f"wrote {OUTPUT.relative_to(ROOT)} ({len(icons)} icons)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
