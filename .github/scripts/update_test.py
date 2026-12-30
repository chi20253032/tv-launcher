#!/usr/bin/env python3
"""Update test on an emulator: install the previous release by hand, then update it to the latest
release (a) with `adb install -r` and (b) through Obtainium, and check version, signature, kept
data and that the launcher still starts. Prints screenshots as ===SHOT name=== base64 blocks."""
import base64, io, re, subprocess, sys, time, xml.etree.ElementTree as ET

PKG = "com.example.m3etvlauncher"
OBT = "dev.imranr.obtainium"
REPO = "https://github.com/chi20253032/tv-launcher"
prev_apk, latest_apk, prev_ver, latest_ver, obtainium_apk = sys.argv[1:6]
older_apk, older_ver = (sys.argv[6], sys.argv[7]) if len(sys.argv) > 7 else (None, None)
failures = []


def adb(*a, check=False):
    r = subprocess.run(["adb", *a], capture_output=True, text=True)
    if check and r.returncode != 0:
        raise RuntimeError(f"adb {' '.join(a)}: {r.stdout}{r.stderr}")
    return r.stdout + r.stderr


def sh(cmd):
    return adb("shell", cmd)


def shot(name):
    png = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout
    try:
        from PIL import Image
        im = Image.open(io.BytesIO(png)).convert("RGB")
        im.thumbnail((960, 960))
        buf = io.BytesIO(); im.save(buf, "JPEG", quality=70); data = buf.getvalue()
    except Exception:
        data = png
    print(f"===SHOT {name}.jpg===\n{base64.b64encode(data).decode()}\n===END===", flush=True)


def nodes():
    for _ in range(3):
        sh("uiautomator dump /sdcard/ui.xml >/dev/null 2>&1")
        xml = adb("exec-out", "cat", "/sdcard/ui.xml")
        try:
            root = ET.fromstring(xml[xml.index("<?xml"):] if "<?xml" in xml else xml)
            break
        except Exception:
            time.sleep(1)
    else:
        return []
    out = []
    for n in root.iter("node"):
        label = (n.get("text") or "").strip() or (n.get("content-desc") or "").strip()
        b = re.findall(r"\d+", n.get("bounds", ""))
        if label and len(b) == 4:
            out.append((label, tuple(map(int, b)), n.get("package", ""), n.get("clickable") == "true"))
    return out


def tap(b):
    sh(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}")


def find(ns, pattern):
    rx = re.compile(pattern, re.I | re.S)
    return next((n for n in ns if rx.fullmatch(n[0])), None)


def info():
    d = sh(f"dumpsys package {PKG}")
    def g(k):
        m = re.search(rf"{k}=(\S+(?: \S+)?)", d)
        return m.group(1) if m else None
    return {"version": (re.search(r"versionName=(\S+)", d) or [None, None])[1],
            "firstInstall": g("firstInstallTime"), "lastUpdate": g("lastUpdateTime")}


def cert():
    d = sh(f"dumpsys package {PKG} | grep -A3 -i 'signatures'")
    return d.strip()


def launch(ver):
    # Since 8.0 this phone emulator shows the companion; before, the home.
    sh(f"am start -W -n {PKG}/.{'CompanionActivity' if int(ver.split('.')[0]) >= 8 else 'MainActivity'}")
    time.sleep(5)


def home():
    return sh("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME").strip().splitlines()[-1]


def onboard(ver):
    """Finish the first-run guide of the old version (data the update must keep)."""
    launch(ver)
    if int(ver.split(".")[0]) >= 8:
        return
    for _ in range(12):
        ns = nodes()
        n = find(ns, r"(はじめる|スキップ|次へ|ホームへ|Start|Skip|Next|Go home)")
        if not n:
            break
        tap(n[1]); time.sleep(2)
    shot(f"onboarded_{ver}")
    # The worst case for the update to 8.0: ours is the home.
    sh(f"cmd package set-home-activity {PKG}/.MainActivity")
    print(f"home before the update: {home()}", flush=True)
    if PKG not in home():
        failures.append("test setup: could not make the old version the home")
    if find(nodes(), r"(ようこそ|はじめる|Welcome|Start)"):
        failures.append("test setup: could not finish the first-run guide of the old version")


def check_after(tag, before):
    a = info()
    print(f"[{tag}] before={before} after={a}", flush=True)
    if a["version"] != latest_ver:
        failures.append(f"{tag}: version is {a['version']}, expected {latest_ver}")
    if before["firstInstall"] != a["firstInstall"]:
        failures.append(f"{tag}: app was reinstalled, not updated (data lost)")
    sh("logcat -c")
    launch(latest_ver)
    ns = nodes()
    shot(f"{tag}_after_update")
    labels = [n[0] for n in ns if n[2] == PKG]
    print(f"[{tag}] screen: {labels[:40]}", flush=True)
    if find(ns, r"ようこそ|Welcome"):
        failures.append(f"{tag}: first-run guide shown again (settings were lost)")
    # Override size (portrait natural size) shown rotated to landscape: the screen width is the larger side.
    w, h = map(int, re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1])
    width = max(w, h)
    # The app must have given the home back, and never leave the phone without one.
    h = home(); print(f"[{tag}] home: {h}", flush=True)
    if PKG in h or "No activity" in h:
        failures.append(f"{tag}: the phone's own home did not come back ({h})")
    close = find(ns, r"わかった|Got it")
    if not close:
        failures.append(f"{tag}: nothing explains that the phone home is gone")
    else:
        tap(close[1]); time.sleep(2); ns = nodes(); shot(f"{tag}_companion")
    for want in ("テレビとつなぐ|Connect to a TV", "QR コードを読み取る|Scan QR code"):
        n = find(ns, want)
        if not n:
            failures.append(f"{tag}: '{want}' not on screen")
        elif n[1][2] > width:
            failures.append(f"{tag}: '{want}' button cut off {n[1]}")
    crash = sh("logcat -d -b crash")
    if PKG in crash:
        failures.append(f"{tag}: crash after update:\n{crash[-2000:]}")


# Make the phone emulator look like a TV: landscape 1920x1080 at 320dpi.
sh("settings put system accelerometer_rotation 0")
sh("settings put system user_rotation 1")
sh("wm size 1080x1920")
sh("wm density 320")
time.sleep(3)
print("screen:", sh("wm size").strip(), sh("wm density").strip(), flush=True)

# ---------------- (a) adb install -r ----------------
print("== (a) adb install -r ==", flush=True)
adb("uninstall", PKG)
print(adb("install", prev_apk), flush=True)
onboard(prev_ver)
before = info(); cert_before = cert()
r = adb("install", "-r", latest_apk)
print(r, flush=True)
if "Success" not in r:
    failures.append(f"adb install -r failed: {r.strip()}")
else:
    check_after("adb", before)
    if cert() != cert_before:
        failures.append("adb: signing certificate changed")

# ---------------- (c) two versions back ----------------
import os
if older_apk and os.path.exists(older_apk) and older_ver:
    print(f"== (c) {older_ver} -> {latest_ver} with adb install -r ==", flush=True)
    adb("uninstall", PKG)
    print(adb("install", older_apk), flush=True)
    onboard(older_ver)
    before = info()
    r = adb("install", "-r", latest_apk)
    print(r, flush=True)
    if "Success" not in r:
        failures.append(f"older: adb install -r failed: {r.strip()}")
    else:
        check_after("older", before)

# ---------------- (b) Obtainium ----------------
if "-beta" in latest_ver:
    # Obtainium only offers pre-releases when "include pre-releases" is on for the app; betas are checked with adb above.
    print("== (b) Obtainium skipped for a beta ==", flush=True)
    print("==== RESULT ====")
    if failures:
        print("FAILED:\n" + "\n".join(f"- {f}" for f in failures)); sys.exit(1)
    print(f"OK: {prev_ver} -> {latest_ver} via adb install -r; version, data and launch verified"); sys.exit(0)
print("== (b) Obtainium ==", flush=True)
adb("uninstall", PKG)
print(adb("install", prev_apk), flush=True)
onboard(prev_ver)
before = info()
print(adb("install", "-r", "-g", obtainium_apk), flush=True)
sh(f"appops set {OBT} REQUEST_INSTALL_PACKAGES allow")
sh(f"pm grant {OBT} android.permission.POST_NOTIFICATIONS")
sh(f"am start -W -n {OBT}/.MainActivity || monkey -p {OBT} -c android.intent.category.LAUNCHER 1")
time.sleep(6)
shot("obtainium_start")
sh(f"am start -W -a android.intent.action.VIEW -d obtainium://add/{REPO} {OBT}")
time.sleep(5)

# Buttons we may press, in priority order. System installer and Obtainium labels (English UI).
steps = [
    r"(Update|UPDATE|更新|Install|INSTALL|インストール)",
    r"(Add|ADD|追加)",
    r"(Continue|OK|Ok|Okay|Got it|Allow|ALLOW|Done|Yes|続行|許可)",
]
done = False
seen = []
add_taps = 0
for i in range(45):
    if info()["version"] == latest_ver:
        done = True
        break
    ns = nodes()
    labels = [f"{n[0]}@{n[2].split('.')[-1]}" for n in ns]
    if labels != seen:
        print(f"[obtainium {i}] {labels[:50]}", flush=True)
        shot(f"obtainium_{i:02d}")
        seen = labels
    # Every "Add" tap costs GitHub API requests from the shared runner IP; on failure (e.g. rate
    # limit) wait instead of hammering.
    if find(ns, r"(Add|ADD|追加)") and add_taps >= 1:
        if add_taps >= 4:
            break
        print(f"[obtainium {i}] Add did not go through; waiting 90s before retrying", flush=True)
        time.sleep(90)
    pressed = False
    for p in steps:
        n = find([x for x in ns if x[3] or x[2] != PKG], p)
        if n:
            print(f"[obtainium {i}] tap '{n[0]}' ({n[2]})", flush=True)
            if re.fullmatch(r"(Add|ADD|追加)", n[0]): add_taps += 1
            tap(n[1]); pressed = True
            break
    if not pressed:
        # Obtainium may need a refresh to see the release.
        n = find(ns, r"(Check for updates|Refresh|更新を確認)")
        if n: tap(n[1])
    time.sleep(4)

shot("obtainium_final")
if not done:
    failures.append(f"Obtainium did not update the app to {latest_ver} (installed: {info()['version']})")
else:
    check_after("obtainium", before)

print("\n==== RESULT ====")
if failures:
    print("FAILED:\n- " + "\n- ".join(failures))
    sys.exit(1)
print(f"OK: {prev_ver} -> {latest_ver} via adb install -r and via Obtainium; version, data and launch verified")
