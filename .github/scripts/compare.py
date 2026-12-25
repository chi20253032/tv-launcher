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

# The last run moves with every change, so slow drift would slip by: also compare with a fixed release (6.0, mean of two runs).
fixed = perf(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'perf-6.0.txt'))
for key, floor in (('cold_start_ms', 400), ('pss_kb', 25000)):
    if key in fixed and new.get(key, 0) > 0:
        worse = new[key] - fixed[key]
        print(f"PERF against 6.0 {key}: {fixed[key]} -> {new[key]} ({worse * 100 / fixed[key]:+.1f}%)")
        if worse > fixed[key] * 0.10 and worse > floor:
            print(f"::error::{key} is more than 10% worse than 6.0: {fixed[key]} -> {new[key]}")
            fail = True

if 'frame_p90_ms' in new:
    print(f"PERF frame_p90_ms: {new['frame_p90_ms']}")

# History: keep every run's numbers and show the trend in the job summary.
hist_path = os.path.join(base, 'history.txt')
hist = open(hist_path).read().splitlines() if os.path.exists(hist_path) else []
if new:
    hist.append(f"{os.environ.get('GITHUB_SHA', '')[:7]} {new.get('cold_start_ms', 0)} {new.get('pss_kb', 0)}")
    hist = hist[-30:]
    os.makedirs(cur, exist_ok=True)
    open(os.path.join(cur, 'history.txt'), 'w').write("\n".join(hist) + "\n")
    summary = os.environ.get('GITHUB_STEP_SUMMARY')
    if summary:
        with open(summary, 'a') as f:
            f.write("### 起動時間とメモリの推移\n\n| commit | 起動 (ms) | メモリ (MB) |\n|---|---|---|\n")
            for line in hist:
                c, t, m = (line.split() + ['', '0', '0'])[:3]
                f.write(f"| {c} | {t} | {int(m) // 1024} |\n")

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
            if diff > 0.40:
                # A screen that changed this much is broken (blank, stale frames, wrong page), not just restyled.
                print(f"::error::{name} changed {diff:.0%} from the last run")
                fail = True
            elif diff > 0.15:
                print(f"::warning::{name} looks different from the last run ({diff:.0%} change)")

sys.exit(1 if fail else 0)
