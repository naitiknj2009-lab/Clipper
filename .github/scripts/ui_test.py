#!/usr/bin/env python3
"""NJ Launcher virtual-device UI test: install, tap/type through screens,
screenshot each, record video, report issues. Runs inside the emulator step."""
import re, subprocess, sys, time
import xml.etree.ElementTree as ET

PKG = "com.nj.launcher"
issues, steps = [], []

def adb(*args, timeout=60):
    return subprocess.run(["adb", *args], capture_output=True, text=True, timeout=timeout)

def shell(cmd, timeout=60):
    return adb("shell", cmd, timeout=timeout)

def shot(name):
    with open(name, "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, timeout=60)
    steps.append(f"screenshot {name}")

def hierarchy():
    shell("uiautomator dump /sdcard/ui.xml")
    out = adb("exec-out", "cat", "/sdcard/ui.xml").stdout
    try:
        return ET.fromstring(out)
    except Exception:
        return None

def find(root, text=None, desc=None, pattern=None):
    if root is None:
        return None
    for node in root.iter("node"):
        t, d = node.get("text", ""), node.get("content-desc", "")
        if text and t.lower() == text.lower() or desc and d == desc or pattern and re.fullmatch(pattern, t):
            m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
            if m:
                x1, y1, x2, y2 = map(int, m.groups())
                return (x1 + x2) // 2, (y1 + y2) // 2
    return None

def tap_text(label, text=None, desc=None, pattern=None, wait=2):
    pos = find(hierarchy(), text=text, desc=desc, pattern=pattern)
    if not pos:
        issues.append(f"NOT FOUND: {label}")
        steps.append(f"tap {label}: not found")
        return False
    shell(f"input tap {pos[0]} {pos[1]}")
    time.sleep(wait)
    steps.append(f"tap {label} at {pos}")
    return True

def back(wait=1.5):
    shell("input keyevent 4"); time.sleep(wait)

def alive():
    return shell(f"pidof {PKG}").stdout.strip() != ""

# --- install & launch ---
print(adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk").stdout)
shell(f"cmd package set-home-activity {PKG}/.MainActivity")
shell(f"am start -n {PKG}/.MainActivity")
time.sleep(8)
if not alive():
    issues.append("CRASH: app not running after launch")
rec = subprocess.Popen(["adb", "shell", "screenrecord", "--time-limit", "170", "/sdcard/nj-test.mp4"])
time.sleep(1)
shot("01-home-portrait.png")
shell("uiautomator dump /sdcard/ui.xml")
open("hierarchy-home.xml","w").write(adb("exec-out","cat","/sdcard/ui.xml").stdout)

# --- control panel ---
if tap_text("Controls button", text="Controls"):
    shot("02-controls.png")
    back()

# --- search: tap the Search pill above the dock, then type like a user ---
if tap_text("Search pill", desc="Open search"):
    time.sleep(1)
    pos = find(hierarchy(), text="Search apps")
    if pos:
        shell(f"input tap {pos[0]} {pos[1]}"); time.sleep(1)
    shell("input text wifi"); time.sleep(2)
    shot("03-search-wifi.png")
    for _ in range(6):
        shell("input keyevent 67")
    back()  # hides the search field, back to the pill

# --- page swipe ---
size = shell("wm size").stdout
m = re.search(r"(\d+)x(\d+)", size)
w, h = (int(m.group(1)), int(m.group(2))) if m else (1536, 2048)
shell(f"input swipe {int(w*0.8)} {h//2} {int(w*0.2)} {h//2} 300"); time.sleep(2)
shot("04-page-swipe.png")
shell(f"input swipe {int(w*0.2)} {h//2} {int(w*0.8)} {h//2} 300"); time.sleep(2)

# --- app library via Controls > Library, widgets and more ---
if tap_text("Controls button (library)", text="Controls"):
    if tap_text("Library entry", text="Library, widgets and more"):
        if tap_text("App Library", text="App Library"):
            shot("05-app-library.png")
            back()
        back()
    back()

# --- edit mode: long-press the date/time widget (top-left) ---
pos = find(hierarchy(), pattern=r"\d{1,2}:\d{2}.*") or find(
    hierarchy(), pattern=r"(Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday)[\s\S]*")
if pos:
    shell(f"input swipe {pos[0]} {pos[1]} {pos[0]} {pos[1]} 900"); time.sleep(2)
    shot("06-edit-mode.png")
    tap_text("Done button", text="Done")
else:
    issues.append("NOT FOUND: date widget for edit-mode long-press")

# --- landscape ---
shell("settings put system accelerometer_rotation 0")
shell("settings put system user_rotation 1"); time.sleep(3)
shot("07-home-landscape.png")
shell("settings put system user_rotation 0"); time.sleep(3)

# --- HOME key returns to launcher ---
shell("input keyevent 3"); time.sleep(3)
shot("08-after-home-key.png")
if not alive():
    issues.append("CRASH: app died during test (rotation/HOME)")

# --- stop recording, collect logs ---
shell("pkill -INT screenrecord"); time.sleep(3)
adb("pull", "/sdcard/nj-test.mp4", "nj-test.mp4")
log = adb("logcat", "-d").stdout
open("logcat.txt", "w").write(log)
for block in re.findall(r"FATAL EXCEPTION.*?(?=\n\d\d-\d\d |\Z)", log, re.S):
    if PKG in block:
        issues.append("CRASH in logcat:\n" + block[:1500])

with open("issues.txt", "w") as f:
    f.write("NJ Launcher virtual-device UI test\n\nSteps:\n")
    f.write("\n".join("- " + s for s in steps))
    f.write("\n\nIssues:\n")
    f.write("\n".join("- " + i for i in issues) if issues else "- none found")
print(open("issues.txt").read())
sys.exit(1 if any(i.startswith("CRASH") for i in issues) else 0)
