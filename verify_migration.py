#!/usr/bin/env python3
"""Structural verification of the TAVRO migration."""
import os, re, sys, json, xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.abspath(__file__))
errors, warnings = [], []

pkg_re = re.compile(r'^package\s+([\w.]+)', re.M)
imp_re = re.compile(r'^import\s+(com\.tavro\.[\w.]+)', re.M)
decl_re = re.compile(
    r'^(?:@\w+(?:\([^)]*\))?\s+)*(?:public\s+|internal\s+|private\s+|protected\s+)?'
    r'(?:abstract\s+|open\s+|sealed\s+|data\s+|enum\s+|annotation\s+|value\s+|inner\s+)*'
    r'(?:class|object|interface|fun|val|var)\s+`?([A-Za-z_]\w*)`?', re.M)

files = []
for dp, dns, fns in os.walk(ROOT):
    dns[:] = [d for d in dns if d not in {".git", "build", ".gradle"}]
    for fn in fns:
        if fn.endswith(".kt"):
            files.append(os.path.join(dp, fn))

symbols = {}
pkg_files = {}
sources = {}

for path in files:
    rel = os.path.relpath(path, ROOT).replace("\\", "/")
    src = open(path, encoding="utf-8", errors="surrogateescape").read()
    sources[path] = src
    m = pkg_re.search(src)
    if not m:
        errors.append(f"no package decl: {rel}")
        continue
    pkg = m.group(1)
    parts = rel.split("/")
    if "java" in parts:
        ji = parts.index("java")
        dir_pkg = ".".join(parts[ji + 1:-1])
        if dir_pkg != pkg:
            errors.append(f"package mismatch: {rel}: '{pkg}' vs dir '{dir_pkg}'")
    symbols.setdefault(pkg, set()).update(decl_re.findall(src))
    pkg_files.setdefault(pkg, set()).add(os.path.basename(path))

checked = 0
unresolved = []
for path in files:
    rel = os.path.relpath(path, ROOT).replace("\\", "/")
    for m in imp_re.finditer(sources[path]):
        fq = m.group(1)
        checked += 1
        name = fq.split(".")[-1]
        parent = fq.rsplit(".", 1)[0]
        ok = (name in symbols.get(parent, set())
              or f"{name}.kt" in pkg_files.get(parent, set()))
        if not ok:
            unresolved.append(f"{rel}: {fq}")

print(f"checked {len(files)} kt files, {checked} com.tavro imports, {len(unresolved)} unresolved")
for u in unresolved[:40]:
    warnings.append("unresolved import: " + u)

xml_count = 0
for dp, dns, fns in os.walk(ROOT):
    dns[:] = [d for d in dns if d not in {".git", "build", ".gradle"}]
    for fn in fns:
        if fn.endswith(".xml"):
            p = os.path.join(dp, fn)
            try:
                ET.parse(p); xml_count += 1
            except Exception as e:
                errors.append(f"XML invalid: {os.path.relpath(p, ROOT)}: {e}")
print(f"parsed {xml_count} xml files")

json_count = 0
for dp, dns, fns in os.walk(ROOT):
    dns[:] = [d for d in dns if d not in {".git", "build", ".gradle"}]
    for fn in fns:
        if fn.endswith(".json"):
            p = os.path.join(dp, fn)
            try:
                json.load(open(p, encoding="utf-8")); json_count += 1
            except Exception as e:
                errors.append(f"JSON invalid: {os.path.relpath(p, ROOT)}: {e}")
print(f"parsed {json_count} json files")

ALLOW = re.compile(
    r'euthopiar-gifts\.sehgalvansh716|euthopiar-vault\.sehgalvansh716|'
    r'Euthopiar-Catalogs|agent=Euthopiar|TheARCreactorGUY/Euthopiar|'
    r'TheARCreactorGUY/Plugins|buymeacoffee\.com/TheARCreactorGUY|'
    r'"euthopiar|_euthopiar|EUTHOPIAR_|Euthopiar TV|'
    r'marker != "Euthopiar"|LEGACY|legacy|upstream|Euthopiar/', re.I)
leftover = []
for dp, dns, fns in os.walk(ROOT):
    dns[:] = [d for d in dns if d not in {".git", "build", ".gradle"}]
    for fn in fns:
        if not fn.endswith((".kt", ".kts", ".xml", ".html", ".yml", ".pro", ".txt", ".json", ".properties")):
            continue
        p = os.path.join(dp, fn)
        rel = os.path.relpath(p, ROOT)
        try:
            txt = open(p, encoding="utf-8", errors="surrogateescape").read()
        except Exception:
            continue
        for i, line in enumerate(txt.splitlines(), 1):
            if re.search(r'euthopiar', line, re.I):
                if not ALLOW.search(line):
                    leftover.append(f"{rel}:{i}: {line.strip()[:130]}")
print(f"non-allowlisted euthopiar lines: {len(leftover)}")
for l in leftover[:40]:
    errors.append("branding leftover: " + l)

print(f"\nERRORS ({len(errors)}):")
for e in errors[:60]:
    print("  " + e)
print(f"WARNINGS ({len(warnings)}):")
for w in warnings[:40]:
    print("  " + w)
sys.exit(1 if errors else 0)
