"""Exercise the debug APK on a disposable emulator; never clears a physical device.

Usage: python scripts/android-smoke.py --serial emulator-5554 --sdk <Android SDK>
Artifacts and a JSON result log are written to build/android-smoke/.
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
    parser.error("This script clears app data and only accepts a disposable emulator serial.")
root = Path(__file__).resolve().parent.parent
out = root / "build/android-smoke"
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
    for _ in range(3):
        shell("uiautomator dump /data/local/tmp/fourburners-window.xml", check=False)
        text = shell("cat /data/local/tmp/fourburners-window.xml", check=False)
        try:
            return list(ET.fromstring(text).iter("node"))
        except ET.ParseError:
            time.sleep(0.5)
    raise AssertionError("Could not inspect the emulator UI")


def expect(text):
    found = nodes()
    assert any(text in n.get("text", "") for n in found), (text, [n.get("text") for n in found])


def tap(text, scroll=True):
    for _ in range(7 if scroll else 1):
        for node in nodes():
            if node.get("text") == text:
                bounds = list(map(int, re.findall(r"\d+", node.get("bounds", ""))))
                if len(bounds) == 4 and bounds[3] > bounds[1]:
                    shell(f"input tap {(bounds[0] + bounds[2]) // 2} {(bounds[1] + bounds[3]) // 2}")
                    time.sleep(0.7)
                    return
        shell("input swipe 500 1700 500 500 400")
    raise AssertionError("Button not found: " + text)


def screenshot(name):
    result = subprocess.run(adb + ["exec-out", "screencap", "-p"], capture_output=True, check=True)
    (out / (name + ".png")).write_bytes(result.stdout)


def launch():
    shell("am start -W -n app.fourburners/.MainActivity")
    time.sleep(1)


def session():
    return json.loads(shell("run-as app.fourburners cat files/session.json"))


def share(plan):
    text = "Here is your cooking plan:\n" + json.dumps(plan)
    shell("am start -W -a android.intent.action.SEND -t text/plain -p app.fourburners "
          "--es android.intent.extra.TEXT " + shlex.quote(text))
    time.sleep(1)


def link(plan):
    encoded = base64.urlsafe_b64encode(gzip.compress(json.dumps(plan).encode())).decode().rstrip("=")
    shell("am start -W -a android.intent.action.VIEW -p app.fourburners -d " + shlex.quote("cookplan://import?d=" + encoded))
    time.sleep(1)


def inject(filename, data):
    local = out / filename
    local.write_text(data if isinstance(data, str) else json.dumps(data), encoding="utf-8")
    command("push", str(local), "/data/local/tmp/" + filename)
    shell("run-as app.fourburners cp /data/local/tmp/" + filename + " files/" + filename)


reference = json.loads((root / "plans/sample-plan.json").read_text(encoding="utf-8"))
short = {"cookplan": 1, "title": "Alarm smoke test", "recipes": [{"id": "r", "name": "Test dish"}], "steps": [
    {"id": "a", "recipe": "r", "kind": "active", "title": "Start test timer", "duration_sec": 1, "planned_start_sec": 0},
    {"id": "p", "recipe": "r", "kind": "passive", "title": "Test timer", "timer_label": "test",
     "duration_sec": 20, "planned_start_sec": 1, "after": ["a"], "max_hold_sec": 60},
    {"id": "f", "recipe": "r", "kind": "active", "title": "Finish test dish", "duration_sec": 1,
     "planned_start_sec": 21, "after": ["p"], "interrupt": True},
]}

try:
    command("install", "-r", str(root / "app/build/outputs/apk/debug/app-debug.apk"))
    shell("pm clear " + package)
    shell("pm grant app.fourburners android.permission.POST_NOTIFICATIONS", check=False)
    shell("settings put global window_animation_scale 0")
    shell("settings put global transition_animation_scale 0")
    launch()
    expect("No cook in progress")
    tap("Load sample")
    expect("3 recipes"); expect("53 min"); expect("18")
    screenshot("sample-import")
    record("sample preview", "3 recipes, 53 min, 18 steps")
    tap("Cancel")
    shell("am force-stop " + package)
    share(reference)
    expect("New cook plan")
    record("cold text sharing")
    tap("Start cooking")
    existing = session()["startedAtMs"]
    share(short)
    tap("Start cooking")
    expect("Replace current cook?")
    tap("Keep")
    assert session()["startedAtMs"] == existing
    record("warm share and Keep preserve active session")
    link(short)
    tap("Start cooking"); tap("Replace")
    assert session()["plan"]["title"] == "Alarm smoke test"
    record("compressed cookplan link and confirmed replacement")
    tap("Done")
    current = session()
    assert current["steps"]["p"]["status"] == "RUNNING"
    shell("input keyevent KEYCODE_HOME")
    until = current["steps"]["p"]["startedAtMs"] / 1000 + 22
    time.sleep(max(0, until - time.time()))
    services = shell("dumpsys activity services app.fourburners")
    assert "RingingService" in services, services
    assert session()["steps"]["p"]["status"] == "DONE"
    (out / "ringing-services.txt").write_text(services, encoding="utf-8")
    record("background alarm delivery and foreground ringing service", "Emulator only; audible output not verified")
    launch()
    expect("Silence")
    screenshot("ringing-live")
    tap("Silence")
    assert session()["steps"]["p"].get("acknowledgedAtMs") is not None
    time.sleep(2)
    assert "ServiceRecord" not in shell("dumpsys activity services app.fourburners")
    record("Live Silence persists acknowledgment and stops ringing service")
    tap("Done")
    expect("Everything is ready.")
    completed = session()
    shell("input keyevent KEYCODE_HOME"); shell("am kill " + package)
    launch(); expect("Everything is ready.")
    assert session() == completed
    screenshot("completion")
    record("completion retained across process death")
    tap("Close"); expect("No cook in progress")
    assert shell("run-as app.fourburners ls files/session.json", check=False).strip() == ""
    record("Close clears stored session")
    shell("am force-stop " + package)
    inject("session.json.bak", completed)
    inject("session.json", "{truncated")
    launch(); expect("Everything is ready.")
    assert session() == completed
    record("atomic backup recovery on Android filesystem")
    tap("Close")
    shell("am force-stop " + package)
    inject("session.json", "{truncated")
    launch(); expect("No cook in progress")
    record("corrupt session discarded without crash loop")
    tap("Debug sample")
    expect("Engine debug"); expect("ToolNow")
    screenshot("engine-debug")
    record("engine debug view")
    log = shell("logcat -d -s AndroidRuntime:E")
    (out / "android-runtime.txt").write_text(log, encoding="utf-8")
    assert "FATAL EXCEPTION" not in log, log
    record("no AndroidRuntime fatal exceptions during smoke checks")
except Exception as error:
    results.append({"check": "smoke run", "result": "failed", "details": str(error)})
    (out / "results.json").write_text(json.dumps(results, indent=2), encoding="utf-8")
    screenshot("failure")
    raise
