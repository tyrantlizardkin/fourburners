"""M6 interaction checks on a disposable emulator. Clears only emulator app data.

Usage: python scripts/m6-smoke.py --serial emulator-5554 --sdk <SDK directory>
Artifacts: build/m6-device/. Physical haptic feel and sound require a real device.
"""
import argparse
import base64
import gzip
import json
from pathlib import Path
import re
import shlex
import subprocess
import time
import xml.etree.ElementTree as ET

parser = argparse.ArgumentParser()
parser.add_argument("--serial", required=True)
parser.add_argument("--sdk", type=Path, required=True)
args = parser.parse_args()
if not re.fullmatch(r"emulator-\d+", args.serial):
    parser.error("Only disposable emulator serials are accepted; this script clears app data.")
root = Path(__file__).resolve().parent.parent
out = root / "build/m6-device"
out.mkdir(parents=True, exist_ok=True)
adb = [str(args.sdk / "platform-tools/adb.exe"), "-s", args.serial]
package = "app.fourburners"
results = []


def command(*parts, check=True):
    result = subprocess.run(adb + list(parts), capture_output=True, timeout=60)
    if check and result.returncode:
        raise RuntimeError(result.stderr.decode(errors="replace"))
    return result.stdout.decode(errors="replace")


def shell(text, check=True):
    return command("shell", text, check=check)


def record(name, details=""):
    results.append({"check": name, "result": "passed", "details": details})
    (out / "results.json").write_text(json.dumps(results, indent=2), encoding="utf-8")
    print("PASS", name, details, flush=True)


def nodes():
    for _ in range(5):
        shell("rm -f /data/local/tmp/m6-window.xml")
        shell("uiautomator dump /data/local/tmp/m6-window.xml", check=False)
        text = shell("cat /data/local/tmp/m6-window.xml", check=False)
        try:
            return list(ET.fromstring(text).iter("node"))
        except ET.ParseError:
            time.sleep(.3)
    raise AssertionError("No parseable UI hierarchy")


def expect(text):
    found = nodes()
    assert any(text in n.get("text", "") or text in n.get("content-desc", "") for n in found), (
        text, [n.get("text") or n.get("content-desc") for n in found])


def point(text, scroll=True):
    for _ in range(8 if scroll else 1):
        for node in nodes():
            if text in (node.get("text"), node.get("content-desc")):
                bounds = list(map(int, re.findall(r"\d+", node.get("bounds", ""))))
                if len(bounds) == 4 and bounds[3] > bounds[1]:
                    return ((bounds[0] + bounds[2]) // 2, (bounds[1] + bounds[3]) // 2)
        shell("input swipe 500 1700 500 500 250")
    raise AssertionError("Target not found: " + text)


def tap(text, scroll=True):
    x, y = point(text, scroll)
    shell(f"input tap {x} {y}")
    time.sleep(.7)


def hold(text, duration):
    x, y = point(text)
    # A dump taken just before the gesture can leave the instrumentation busy;
    # the swipe's first events get dropped and the hold never recognizes.
    time.sleep(.6)
    for attempt in range(4):
        before = session()
        shell(f"input swipe {x} {y} {x} {y} {duration}")
        time.sleep(.5)
        after = session()
        if after != before:
            return
        print(f"hold {text!r} attempt {attempt + 1} produced no change; retrying", flush=True)
    raise AssertionError(f"hold on {text!r} never registered")


def capture(name):
    result = subprocess.run(adb + ["exec-out", "screencap", "-p"], capture_output=True, check=True)
    (out / (name + ".png")).write_bytes(result.stdout)
    shell("uiautomator dump /data/local/tmp/m6-window.xml", check=False)
    (out / (name + ".xml")).write_text(shell("cat /data/local/tmp/m6-window.xml", check=False), encoding="utf-8")


def session():
    return json.loads(shell("run-as app.fourburners cat files/session.json"))


def link(plan):
    encoded = base64.urlsafe_b64encode(gzip.compress(json.dumps(plan).encode())).decode().rstrip("=")
    shell("am start -W -a android.intent.action.VIEW -p app.fourburners -d " + shlex.quote("cookplan://import?d=" + encoded))
    time.sleep(1)


def share(plan):
    text = "Cooking plan:\n" + json.dumps(plan)
    shell("am start -W -a android.intent.action.SEND -t text/plain -p app.fourburners "
          "--es android.intent.extra.TEXT " + shlex.quote(text))
    time.sleep(1)


reference = json.loads((root / "plans/sample-plan.json").read_text(encoding="utf-8"))
old_font = shell("settings get system font_scale").strip()
old_animator = shell("settings get global animator_duration_scale").strip()
try:
    command("install", "-r", str(root / "app/build/outputs/apk/debug/app-debug.apk"))
    shell("pm clear " + package)
    shell("pm grant app.fourburners android.permission.POST_NOTIFICATIONS", check=False)
    shell("logcat -c")
    share(reference)
    expect("3 recipes"); expect("53 min"); expect("18")
    capture("import")
    record("shared reference import", "3 recipes, 53 min, 18 steps")
    tap("Start cooking")
    # Let the first-use banner expire before timing a hold at a fixed screen coordinate.
    time.sleep(6.2)
    initial = session()
    running = next(k for k, v in initial["steps"].items() if v["status"] == "RUNNING")
    tap("+1 min")
    assert session()["steps"][running].get("extraSec", 0) == 60
    hold("+1 min", 1800)
    extra = session()["steps"][running].get("extraSec", 0)
    assert extra >= 240, extra
    time.sleep(1)
    assert session()["steps"][running].get("extraSec", 0) == extra
    record("repeat extension and cancellation on release", f"{extra // 60} minutes added")
    shell("input keyevent KEYCODE_VOLUME_DOWN")
    time.sleep(1)
    assert session()["steps"][running]["status"] == "DONE"
    record("volume Done retains cooking behavior")
    tap("Undo")
    assert session()["steps"][running]["status"] == "RUNNING"
    record("Undo after volume Done")
    tap("Adjust")
    tap("End session")
    # A hierarchy dump can outlast this two-second hint; capture pixels promptly.
    capture("end-tap-hint")
    assert session()["startedAtMs"] == initial["startedAtMs"]
    record("tap End session retains cook")
    hold("End session", 700)
    assert session()["startedAtMs"] == initial["startedAtMs"]
    record("early release cancels End session")
    hold("End session", 1500)
    expect("No cook in progress")
    record("1.2 second hold ends session")
    shell("settings put system font_scale 1.3")
    capture("empty-font-1.3")
    link(reference)
    capture("import-font-1.3")
    tap(reference["recipes"][1]["name"])
    expect("Serves")
    hold("Half a serving fewer", 3000)
    expect("½")
    capture("recipe-limit-font-1.3")
    tap("Reset")
    tap("Half a serving more")
    tap("Grams")
    capture("recipe-grams-font-1.3")
    shell("input keyevent KEYCODE_BACK")
    tap("Save meal")
    expect("Not cooked yet")
    capture("saved-detail-font-1.3")
    shell("input keyevent KEYCODE_BACK")
    capture("saved-meals-font-1.3")
    tap(reference.get("title", "Untitled plan"))
    tap("Cook this meal")
    tap("Start cooking")
    record("servings repeat limits, grams and saved-plan replay", "At font scale 1.3; uncooked archive retained")
    capture("live-font-1.3")
    tap("Kitchen")
    expect("Kitchen")
    capture("kitchen-font-1.3")
    shell("input keyevent KEYCODE_BACK")
    tap("Full schedule")
    capture("schedule-font-1.3")
    shell("input keyevent KEYCODE_BACK")
    tap("Adjust")
    capture("adjust-font-1.3")
    shell("input keyevent KEYCODE_BACK")
    shell("settings put global animator_duration_scale 0")
    time.sleep(1)
    capture("system-reduced-motion")
    record("font scale and system reduced-motion smoke", "Screens captured for visual inspection; effect policy also JVM-tested")
    tap("Adjust")
    hold("End session", 1500)
    short = {"cookplan": 1, "title": "M6 layout test", "recipes": [{"id": "r", "name": "Test dish"}],
             "steps": [{"id": "a", "recipe": "r", "kind": "active", "title": "Finish test meal",
                        "duration_sec": 1, "planned_start_sec": 0}]}
    link(short)
    tap("Start cooking")
    tap("Done")
    expect("Everything is ready.")
    capture("done-font-1.3")
    tap("Close")
    capture("save-dialog-font-1.3")
    tap("Discard")
    expect("No cook in progress")
    record("completed cook and save/discard prompt at large font")
    log = shell("logcat -d -s AndroidRuntime:E")
    (out / "android-runtime.txt").write_text(log, encoding="utf-8")
    assert "FATAL EXCEPTION" not in log, log
    record("no AndroidRuntime fatal exceptions")
except Exception as error:
    results.append({"check": "M6 smoke run", "result": "failed", "details": str(error)})
    (out / "results.json").write_text(json.dumps(results, indent=2), encoding="utf-8")
    capture("failure")
    raise
finally:
    for namespace, name, value in [("system", "font_scale", old_font), ("global", "animator_duration_scale", old_animator)]:
        shell(f"settings {'delete' if value == 'null' else 'put'} {namespace} {name}" + ("" if value == "null" else " " + value), check=False)
