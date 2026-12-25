"""Exercise the installed Android APK, real touch events and Storage Access Framework dialogs.

The test never invokes a stencil or exporter API directly. It saves the opaque photo,
UI screenshots, XML accessibility dumps, actual files and logcat for inspection.
Run only on a disposable emulator: its app data and fixture downloads are cleared.
"""
import argparse
import io
import json
import re
import subprocess
import time
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

from PIL import Image
from pypdf import PdfReader
from skimage import data

PACKAGE = "com.hereliesaz.stencil_artist"
FIXTURE = "stencil-acceptance-photo.png"


def adb(*args, check=True, timeout=45):
    return subprocess.run(["adb", *args], check=check, capture_output=True, timeout=timeout).stdout


class Device:
    """Operate on real Android accessibility nodes and screen coordinates."""
    def __init__(self, evidence):
        self.evidence = evidence
        self.width, self.height = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p"))).size

    def tree(self):
        for _ in range(3):
            adb("shell", "rm", "-f", "/sdcard/stencil-ui.xml")
            adb("shell", "uiautomator", "dump", "/sdcard/stencil-ui.xml", check=False)
            raw = adb("shell", "cat", "/sdcard/stencil-ui.xml", check=False)
            try:
                root = ET.fromstring(raw)
            except ET.ParseError:
                time.sleep(1)
                continue
            # A slow emulator can raise a system "isn't responding" dialog over the app. It says nothing
            # about the app; tap Wait and look again.
            if any("isn't responding" in (n.get("text") or "") for n in root.iter("node")):
                wait = self.match(root, ("Wait",))
                if wait:
                    adb("shell", "input", "tap", str(wait[0]), str(wait[1]))
                    time.sleep(2)
                    continue
            return root
        raise AssertionError("Android accessibility hierarchy unavailable")

    def shot(self, name):
        (self.evidence / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p"))
        (self.evidence / (name + ".xml")).write_bytes(ET.tostring(self.tree(), encoding="utf-8"))

    @staticmethod
    def match(root, labels):
        for node in root.iter("node"):
            if node.get("enabled") != "true":
                continue
            if not any(node.get(key) in labels for key in ("text", "content-desc")):
                continue
            coords = [int(n) for n in re.findall(r"\d+", node.get("bounds", ""))]
            if len(coords) == 4 and coords[2] > coords[0] and coords[3] > coords[1]:
                return ((coords[0] + coords[2]) // 2, (coords[1] + coords[3]) // 2)
        return None

    def dismiss_tutorial(self, root, labels):
        """A tutorial step (#103) opens by itself the first time a screen appears and hides the controls
        behind it; dismiss it unless the caller is looking for its button."""
        if "Got it" in labels:
            return False
        point = self.match(root, ("Got it",))
        if not point:
            return False
        adb("shell", "input", "tap", str(point[0]), str(point[1]))
        print("DISMISSED tutorial", flush=True)
        time.sleep(.45)
        return True

    def tap(self, *labels, seconds=45, scroll=False):
        deadline = time.monotonic() + seconds
        attempts = 0
        while time.monotonic() < deadline:
            root = self.tree()
            if self.dismiss_tutorial(root, labels):
                continue
            point = self.match(root, labels)
            if point:
                adb("shell", "input", "tap", str(point[0]), str(point[1]))
                print("TAPPED", labels, flush=True)
                time.sleep(.45)
                return
            if scroll:
                # Only swipe inside the lower tray or Export sheet, never across the canvas, where a
                # swipe would paint, pan or move the light. Alternate down and up to find the control.
                start, end = (.84, .61) if (attempts // 6) % 2 == 0 else (.61, .84)
                adb("shell", "input", "swipe", str(self.width // 2), str(int(self.height * start)),
                    str(self.width // 2), str(int(self.height * end)), "350")
                attempts += 1
            time.sleep(.5)
        raise AssertionError(f"Could not reach {labels}")

    def wait(self, *labels, seconds=300):
        """Wait until an enabled node with one of [labels] exists, without tapping it."""
        deadline = time.monotonic() + seconds
        while time.monotonic() < deadline:
            root = self.tree()
            if self.dismiss_tutorial(root, labels):
                continue
            if self.match(root, labels):
                return
            time.sleep(1)
        raise AssertionError(f"{labels} never became available")

    def optional(self, *labels):
        point = self.match(self.tree(), labels)
        if point:
            adb("shell", "input", "tap", str(point[0]), str(point[1]))
            time.sleep(.5)
            return True
        return False

    def choose_photo(self):
        # GetContent may open the system Photo Picker or DocumentsUI. Use Browse
        # when available to select the exact named fixture from Downloads.
        self.tap("Open image", seconds=90)
        self.shot("01-picker")
        # Android 35's Photo Picker exposes date descriptions, not filenames.
        # A disposable emulator with one seeded photo gives an unambiguous choice.
        deadline = time.monotonic() + 60
        while time.monotonic() < deadline:
            root = self.tree()
            photos = [node for node in root.iter("node")
                      if node.get("clickable") == "true" and
                      node.get("content-desc", "").startswith("Photo taken on ")]
            if photos:
                assert len(photos) == 1, "Expected exactly one seeded photo in disposable emulator"
                self.tap(photos[0].get("content-desc"))
                return
            if self.match(root, (FIXTURE,)):
                self.tap(FIXTURE)
                return
            if self.optional("Show roots", "Open navigation drawer"):
                self.tap("Downloads", "Download")
            elif not self.optional("Downloads", "Download"):
                time.sleep(.5)
        raise AssertionError("Seeded photo not visible in native image picker")

    def save(self, chip, label, filename):
        """Choose a format in the Export sheet, then save it through the system document picker."""
        self.tap(chip, scroll=True)
        # The Save button can sit below the fold (Print and Cutter settings are long): tap scrolls to find it.
        self.tap(label, seconds=300, scroll=True)
        self.shot("save-" + filename)
        # The app uses ACTION_CREATE_DOCUMENT; do not inject a result URI.
        if self.optional("Show roots", "Open navigation drawer"):
            self.tap("Downloads", "Download")
        self.tap("Save", "SAVE", seconds=90)
        remote = "/sdcard/Download/" + filename
        path = self.evidence / filename
        deadline = time.monotonic() + 120
        previous = None
        stable = 0
        while time.monotonic() < deadline:
            # The document exists as soon as the picker creates it, while the app is still writing
            # into it. Accept it only once its size stops changing and the content is complete.
            if adb("shell", "ls", remote, check=False).strip() == remote.encode():
                size = adb("shell", "stat", "-c", "%s", remote, check=False).strip()
                stable = stable + 1 if size == previous else 0
                previous = size
                if stable >= 2 and size.isdigit() and int(size) > 0:
                    adb("pull", remote, str(path))
                    if path.stat().st_size == int(size) and complete(path):
                        print("EXPORTED", filename, path.stat().st_size, flush=True)
                        return path
            time.sleep(1)
        actual = adb("shell", "ls", "-la", "/sdcard/Download", check=False).decode(errors="replace")
        (self.evidence / "downloads-on-failure.txt").write_text(actual)
        raise AssertionError(f"Document picker did not save a complete {filename} in Downloads:\n{actual}")


# How each exporter ends its file: a file without its ending is still being written.
ENDINGS = {
    ".png": b"IEND\xaeB`\x82",
    ".pdf": b"%%EOF",
    ".svg": b"</svg>",
    ".dxf": b"EOF",
    ".plt": b"SP0;",
    ".gcode": b"M2",
}


def complete(path):
    """Whether a pulled export is whole: its terminator, or a readable ZIP directory."""
    if path.suffix in (".zip", ".stencilpack"):
        return zipfile.is_zipfile(path)
    return path.read_bytes().rstrip().endswith(ENDINGS[path.suffix])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", type=Path, required=True)
    parser.add_argument("--artifacts", type=Path, required=True)
    args = parser.parse_args()
    assert adb("shell", "getprop", "ro.kernel.qemu").strip() == b"1", "Refusing to clear app data on a physical device"
    out = args.artifacts
    out.mkdir(parents=True, exist_ok=True)
    Image.fromarray(data.astronaut()).convert("RGB").resize((256, 256)).save(out / FIXTURE)
    adb("install", "-r", str(args.apk), timeout=180)
    adb("shell", "pm", "clear", PACKAGE)
    adb("shell", "mkdir", "-p", "/sdcard/Download")
    filenames = ("stencil-composite.png", "stencil-pngs.zip", "stencil-layers.stencilpack",
                 "stencil-print.pdf", "stencil.svg", "stencil.dxf", "stencil.plt", "stencil.gcode")
    for name in (FIXTURE, *filenames):
        adb("shell", "rm", "-f", "/sdcard/Download/" + name)
    adb("push", str(out / FIXTURE), "/sdcard/Download/" + FIXTURE)
    adb("shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
        "-d", "file:///sdcard/Download/" + FIXTURE, check=False)
    adb("shell", "am", "start", "-W", "-n", PACKAGE + "/.MainActivity")
    device = Device(out)
    try:
        device.choose_photo()
        device.shot("02-subject")
        # Progress shows in place on the canvas; Export is in the menu.
        device.wait("Menu")
        for tool in ("Subject", "Colour", "Light", "Edges", "Check"):
            device.tap(tool + " tool")
            device.shot("tool-" + tool.lower())
        # One global history: change the layer count, then undo it from the top bar.
        device.tap("Colour tool")
        device.wait("4 layers")  # the import default
        device.tap("Fewer layers", scroll=True)
        device.wait("3 layers")
        device.wait("Menu")
        time.sleep(1.5)  # history records a change once it has settled
        device.tap("Undo")
        device.wait("4 layers")
        device.wait("Menu")
        device.tap("Menu")
        device.tap("Export")
        device.shot("export-sheet")
        composite = device.save("PNG", "Save PNG", filenames[0])
        with Image.open(composite) as image:
            rgba = image.convert("RGBA")
            # Empty space is never print area: the stencil is trimmed to the subject, never larger than the picture.
            assert 0 < rgba.size[0] <= 256 and 0 < rgba.size[1] <= 256
            framed = rgba.size
            assert rgba.getchannel("A").getextrema() == (0, 255), "Subject isolation failed"
            assert len({p[:3] for p in rgba.getdata() if p[3] == 255}) > 1
        archive = device.save("ZIP", "Save ZIP", filenames[1])
        with zipfile.ZipFile(archive) as pack:
            assert pack.testzip() is None
            assert len([n for n in pack.namelist() if n.endswith(".png")]) > 2
        layered = device.save("StencilPack", "Save StencilPack", filenames[2])
        with zipfile.ZipFile(layered) as pack:
            manifest = json.loads(pack.read("manifest.json"))
            assert manifest["format"] == "com.hereliesaz.stencilpack"
            assert manifest["order"] == "bottom-to-top"
            result = Image.new("RGBA", framed)
            for layer in manifest["layers"]:
                with Image.open(io.BytesIO(pack.read(layer["file"]))) as image:
                    result = Image.alpha_composite(result, image.convert("RGBA"))
            with Image.open(composite) as image:
                assert result.tobytes() == image.convert("RGBA").tobytes()
        pdf = device.save("Print PDF", "Save print PDF", filenames[3])
        assert len(PdfReader(pdf, strict=True).pages) > 1
        device.tap("Cutter", scroll=True)
        device.tap("One piece", scroll=True)
        for format, filename in zip(("SVG", "DXF", "HPGL", "G-code"), filenames[4:]):
            exported = device.save(format, "Save " + format, filename)
            if format == "SVG":
                assert ET.parse(exported).getroot().tag.endswith("svg")
            else:
                markers = {"DXF": ("SECTION", "EOF"), "HPGL": ("IN;", "PU"), "G-code": ("G0", "G1")}
                assert all(marker in exported.read_text() for marker in markers[format])
        device.tap("Close")
        print("PASS: Android photo import, isolation, every tool, undo, and every Export sheet format saved natively", flush=True)
    finally:
        try:
            device.shot("last")
        finally:
            (out / "logcat.txt").write_bytes(adb("logcat", "-d", "-t", "3000", check=False))


if __name__ == "__main__":
    main()
