import io
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from PIL import Image, ImageChops, ImageStat

def adb(*args):
    return subprocess.check_output(["adb", *args])

pkg = "com.dasein.poryadok"
activity = pkg + "/.MainActivity"
adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
adb("shell", "wm", "size", "720x1600")
adb("shell", "wm", "density", "280")
adb("install", "-g", "DASEIN.apk")
adb("shell", "am", "start", "-W", "-n", activity, "--ez", "demo", "true")
time.sleep(14)
adb("shell", "am", "force-stop", pkg)
print(adb("shell", "am", "start", "-W", "-n", activity, "--es", "route", "health?tab=2"), flush=True)
for attempt in range(12):
    time.sleep(2)
    adb("shell", "uiautomator", "dump", "/sdcard/window.xml")
    from pathlib import Path
    if attempt in (0, 3, 10): Path(f"measure-launch-{attempt}.png").write_bytes(adb("exec-out", "screencap", "-p"))
    raw = adb("exec-out", "cat", "/sdcard/window.xml")
    try:
        root = ET.fromstring(raw)
    except ET.ParseError:
        continue
    nodes = list(root.iter("node"))
    if attempt in (0, 3, 10): print([(n.get("text"), n.get("content-desc")) for n in nodes if n.get("text") or n.get("content-desc")], flush=True)
    close = next((n for n in nodes if n.get("text") == "Close app"), None)
    if close is not None:
        x1,y1,x2,y2 = map(int,re.findall(r"\d+", close.get("bounds")))
        adb("shell","input","tap",str((x1+x2)//2),str((y1+y2)//2))
        adb("shell", "am", "start", "-W", "-n", activity, "--es", "route", "health?tab=2")
        continue
    figure = next((n for n in nodes if n.get("content-desc", "").startswith("Модель тела в 3D")), None)
    if figure is not None:
        break
else:
    from pathlib import Path
    Path("measure-diagnostic.png").write_bytes(adb("exec-out", "screencap", "-p"))
    print([(n.get("text"), n.get("content-desc"), n.get("bounds")) for n in ET.fromstring(adb("exec-out","cat","/sdcard/window.xml")).iter("node") if n.get("text") or n.get("content-desc")], flush=True)
    logs=adb("logcat","-d").decode(errors="replace").splitlines()
    print("\n".join(l for l in logs if any(s in l.lower() for s in ("[info:console", "uncaught", "gl_invalid", "fatal exception", "shader", "webgl")))[-4500:])
    raise RuntimeError("3D figure was not ready")

left, top, right, bottom = map(int, re.findall(r"\d+", figure.get("bounds")))
cx, cy = (left + right) // 2, (top + bottom) // 2
width, height = right - left, bottom - top

def capture(name):
    screen = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p"))).convert("RGB")
    screen.save(name + ".png")
    # Keep only the figure area, omitting the 360 degree caption and fields.
    crop = screen.crop((left + 2, top + height // 8, right - 2, bottom - height // 6))
    # A blank card has almost no horizontal contrast at each height.
    contrast = sum(ImageStat.Stat(crop.crop((0, y, crop.width, y + 1))).stddev[0]
                   for y in range(0, crop.height, 5)) / len(range(0, crop.height, 5))
    print(name, "horizontal contrast", contrast, flush=True)
    assert contrast > 12, "Blank figure"
    return crop

time.sleep(5)
front = capture("measure-front")
time.sleep(5)
capture("measure-idle")
adb("shell", "input", "swipe", str(cx - width // 4), str(cy),
    str(cx + width // 4), str(cy), "450")
time.sleep(2)
side = capture("measure-rotated")
change = sum(ImageStat.Stat(ImageChops.difference(front, side)).mean) / 3
print("mean pixel change after swipe", change, flush=True)
assert change > 3, "Swipe did not rotate the visible figure"
