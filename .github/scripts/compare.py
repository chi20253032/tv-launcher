#!/usr/bin/env python3
"""Compares this run with the last saved one (baseline dir vs current dir).

Fails (exit 1) when the cold start or memory got more than 10% worse (with a floor so emulator noise
does not trip it). Screenshots that changed a lot and screens with weak text contrast only warn.
"""
import os, re, sys

base, cur = sys.argv[1], sys.argv[2]
fail = False

def perf(path):
    try:
        t = open(path).read()
        return {k: int(v) for k, v in re.findall(r'(\w+)=(\d+)', t)}
    except Exception:
        return {}

old, new = perf(os.path.join(base, 'perf.txt')), perf(os.path.join(cur, 'perf.txt'))
for key, floor in (('cold_start_ms', 400), ('pss_kb', 25000)):
    if key in old and key in new and old[key] > 0:
        worse = new[key] - old[key]
        print(f"PERF {key}: {old[key]} -> {new[key]} ({worse * 100 / old[key]:+.1f}%)")
        if worse > old[key] * 0.10 and worse > floor:
            print(f"::error::{key} got worse by more than 10%: {old[key]} -> {new[key]}")
            fail = True

try:
    from PIL import Image, ImageChops, ImageStat
except Exception:
    Image = None

if Image:
    shots = os.path.join(cur, 'shots')
    for name in sorted(os.listdir(shots)) if os.path.isdir(shots) else []:
        if not name.endswith('.jpg'):
            continue
        img = Image.open(os.path.join(shots, name)).convert('L').resize((240, 135))
        # Contrast: spread between dark and light pixels of the screen (text needs both).
        hist = img.histogram(); total = sum(hist); acc = 0; lo = hi = None
        for v, c in enumerate(hist):
            acc += c
            if lo is None and acc >= total * 0.05: lo = v
            if hi is None and acc >= total * 0.98: hi = v
        if lo is not None and hi is not None:
            l1, l2 = (hi / 255) ** 2.2, (lo / 255) ** 2.2
            ratio = (l1 + 0.05) / (l2 + 0.05)
            if ratio < 3.0:
                print(f"::warning::{name}: weak contrast {ratio:.1f}:1")
        prev = os.path.join(base, 'shots', name)
        if os.path.exists(prev):
            p = Image.open(prev).convert('L').resize((240, 135))
            diff = ImageStat.Stat(ImageChops.difference(img, p)).mean[0] / 255
            if diff > 0.15:
                print(f"::warning::{name} looks different from the last run ({diff:.0%} change)")

sys.exit(1 if fail else 0)
