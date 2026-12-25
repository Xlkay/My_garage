"""Exercise Android's package replacement on a new, disposable emulator."""

import json
import pathlib
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = "com.mygarage.app.preview"
ACTIVITY = PACKAGE + "/com.mygarage.app.MainActivity"
DOC = "12341234-0000-4000-a000-123412341234"
DOCUMENT = b"Garage update test document\n"
CARS = [
    dict(id="a", name="Skoda Roomster", km=16164, parts=[]),
    dict(id="b", name="Renault Kardian", km=164959, plate="KA 7944 CB",
         documents=[dict(id="policy", name="Policy", date="2030-01-01",
                         files=[dict(id=DOC, name="policy.txt", mime="text/plain")])],
         parts=[dict(id="pads", name="Pads", last=160000, interval=30000,
                     history=[dict(id="service", km=160000, price=1200)])]),
]


def adb(*args, data=None):
    return subprocess.run(["adb", "-e", *args], check=True, timeout=90,
                          input=data, stdout=subprocess.PIPE).stdout


def shell(*args):
    return adb("shell", *args).decode().strip()


def write_file(path, data):
    assert adb("shell", "-T", "run-as", PACKAGE, "tee", path, data=data) == data


def read_file(path):
    return adb("exec-out", "run-as", PACKAGE, "cat", path)


def packages():
    return shell("pm", "list", "packages", "-U", "com.mygarage.app").splitlines()


def check_install(version):
    installed = packages()
    assert len(installed) == 1 and installed[0].startswith("package:" + PACKAGE + " uid:"), installed
    assert "versionName=" + version in shell("dumpsys", "package", PACKAGE)
    launchers = shell("cmd", "package", "query-activities", "--components",
                      "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER",
                      "-p", PACKAGE).splitlines()
    assert launchers == [ACTIVITY], launchers
    output = shell("am", "start", "-W", "-n", ACTIVITY)
    assert "Status: ok" in output, output
    # Wait for the application window, not a splash screen or launcher animation.
    for _ in range(5):
        time.sleep(1)
        result = shell("uiautomator", "dump", "/sdcard/garage-window.xml")
        if "dumped" not in result:
            continue
        xml = adb("exec-out", "cat", "/sdcard/garage-window.xml").decode()
        if "Renault Kardian" in xml and "v" + version in xml and "ТЕСТ" in xml:
            break
    else:
        raise RuntimeError("Could not confirm active car and Test version on the dashboard")
    prefs = ET.fromstring(read_file("shared_prefs/garage.xml"))
    values = {node.attrib["name"]: node.get("value", node.text) for node in prefs}
    assert json.loads(values["cars"]) == CARS
    assert values["active_car"] == "1" and values["light"] == "true"
    assert values["docDays"] == "14"
    assert read_file("files/media/" + DOC) == DOCUMENT
    print(version, installed[0], "one launcher, active car, service history, document and settings OK")
    return installed[0]


def main(old, update):
    assert adb("get-serialno").startswith(b"emulator-") and not packages(), "Use a fresh emulator"
    adb("install", old)
    shell("run-as", PACKAGE, "mkdir", "-p", "shared_prefs", "files/media")
    prefs = ET.Element("map")
    ET.SubElement(prefs, "string", name="cars").text = json.dumps(CARS)
    ET.SubElement(prefs, "int", name="active_car", value="1")
    ET.SubElement(prefs, "boolean", name="light", value="true")
    ET.SubElement(prefs, "int", name="docDays", value="14")
    write_file("shared_prefs/garage.xml", ET.tostring(prefs))
    write_file("files/media/" + DOC, DOCUMENT)
    shell("wm", "dismiss-keyguard")
    original = check_install("4.1")
    adb("install", "-r", update)
    version = next(line.split("=", 1)[1] for line in pathlib.Path("gradle.properties")
                   .read_text().splitlines() if line.startswith("garageVersion="))
    assert check_install(version) == original, "Android UID changed"
    print("PASS: Android replaced 4.1 with", version, "without uninstalling")


if __name__ == "__main__":
    main(*sys.argv[1:])
