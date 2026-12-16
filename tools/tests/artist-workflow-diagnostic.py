"""Browser regression against the actual Wasm distribution, not a mock of Compose.

Use the browser's accessibility tree and native file chooser/download events.
An opaque NASA photograph exercises automatic subject isolation, every studio tool
(brush, light placement, looks, cut risks), one global undo, and every format in the
Export sheet, at a desktop and a phone viewport. Physical-device and physical-material checks remain separate. Save screenshots even on failure.
"""
import argparse
import io
import json
import re
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from threading import Thread
from urllib.parse import parse_qsl, urlencode, urlsplit, urlunsplit

from PIL import Image
from playwright.sync_api import sync_playwright, expect


def control(page, name):
    """Resolve one visible real control, without relying on screen coordinates."""
    # Every control exercised here is a real Compose Button or OutlinedButton.
    # Do not choose a text fallback based on an instantaneous count: modal removal
    # and stage navigation rebuild the accessibility tree asynchronously.
    # The five studio tools are tabs (Role.Tab), everything else a button.
    return page.get_by_role("button", name=name, exact=True).or_(page.get_by_role("tab", name=name, exact=True)).first


def _number(text, what):
    try:
        value = float(text)
    except ValueError:
        raise AssertionError(f"{what}: {text!r} is not numeric") from None
    assert value == value and abs(value) != float("inf"), f"{what}: {text!r} is not finite"
    return value


def validate_gcode(content):
    """Structure of the G-code export: ends with M2, units set, tool on/off balanced, every ring a closed path of
    G1 moves after a G0 positioning move, numeric coordinates, and a positive feed word on cut moves."""
    lines = [line.strip() for line in content.splitlines() if line.strip()]
    assert lines and lines[-1] == "M2", f"G-code must end with M2, ends with {lines[-1:]!r}"
    assert lines.count("M2") == 1, "G-code has M2 before its end"
    assert any(line.startswith("G21") for line in lines), "units (G21) not set"
    on = sum(1 for line in lines if line.split(" ")[0] in ("M3", "M4"))
    off = sum(1 for line in lines if line.split(" ")[0] == "M5")
    assert on >= 1 and on == off, f"unbalanced tool on/off: {on} on, {off} off"
    word = re.compile(r"([A-Z])(-?\d+(?:\.\d+)?)$")
    start = last = None  # the open ring's first point, and the last XY drawn
    cut_moves = feeds = 0
    positioned = False

    def close_ring():
        nonlocal start, last
        if last is not None:
            assert last == start, f"ring starting {start} is not closed (ends {last})"
        start = last = None

    for line in lines:
        code = line.split(";")[0].split()
        if not code:
            continue
        if code[0] in ("G0", "G1"):
            words = {}
            for token in code[1:]:
                match = word.match(token)
                assert match, f"malformed word {token!r} in {line!r}"
                words[match.group(1)] = _number(match.group(2), line)
            if "F" in words:
                assert words["F"] > 0, f"non-positive feed in {line!r}"
            xy = (words["X"], words["Y"]) if "X" in words and "Y" in words else None
            if code[0] == "G0":
                close_ring()
                if xy:
                    start, positioned = xy, True
            else:
                assert positioned, f"G1 before any G0 positioning move: {line!r}"
                cut_moves += 1
                feeds += "F" in words
                if xy:
                    last = xy
        elif code[0] in ("M5", "M2"):
            close_ring()
    assert cut_moves >= 3, f"only {cut_moves} cut moves"
    assert feeds >= 1, "no G1 move carries a feed (F) word"


def validate_hpgl(content):
    """Structure of the HPGL export: IN; first, SP pen selection before drawing, PU positioning then PD runs of
    integer coordinate pairs, and PU;SP0; at the end."""
    commands = [c.strip() for c in content.replace("\n", "").split(";") if c.strip()]
    assert commands[0] == "IN", f"HPGL must begin IN; got {commands[0]!r}"
    assert commands[-2:] == ["PU0,0", "SP0"], f"HPGL must end PU...;SP0; got {commands[-2:]!r}"
    pen_selected = False
    state = None  # None until a PU, then "up" or "down"
    runs = 0
    for command in commands[1:]:
        name, args = command[:2], command[2:]
        assert name in ("SP", "PU", "PD"), f"unexpected HPGL instruction {command!r}"
        if name == "SP":
            assert args.isdigit(), f"SP needs a pen number: {command!r}"
            pen_selected = True
            continue
        numbers = args.split(",") if args else []
        assert len(numbers) % 2 == 0, f"odd coordinate count in {command[:40]!r}"
        for n in numbers:
            assert re.fullmatch(r"-?\d+", n), f"non-integer HPGL coordinate {n!r} in {command[:40]!r}"
        if name == "PU":
            state = "up"
        else:
            assert numbers, "PD with no coordinates"
            assert state is not None, f"PD without a preceding PU: {command[:40]!r}"
            assert pen_selected, "drawing before SP"
            state = "down"
            runs += 1
    assert pen_selected, "no SP pen selection"
    assert runs >= 1, "no PD drawing runs"


def validate_dxf(content):
    """Structure of the DXF export: clean group-code/value pairs, balanced sections, an ENTITIES section holding at
    least one closed POLYLINE with >= 3 VERTEX records and a SEQEND, and EOF as the last pair."""
    raw = content.split("\n")
    if raw and raw[-1] == "":
        raw.pop()
    assert len(raw) % 2 == 0, "DXF has an odd number of lines"
    pairs = []
    for i in range(0, len(raw), 2):
        code = raw[i].strip()
        assert re.fullmatch(r"-?\d+", code), f"bad DXF group code {raw[i]!r} at line {i + 1}"
        pairs.append((int(code), raw[i + 1].strip()))
        if 10 <= int(code) <= 59:
            _number(raw[i + 1], f"DXF value at line {i + 2}")
    assert pairs[-1] == (0, "EOF"), f"DXF must end with EOF, ends with {pairs[-1]}"
    assert pairs.count((0, "EOF")) == 1, "DXF has EOF before its end"
    bounds = [v for c, v in pairs if c == 0 and v in ("SECTION", "ENDSEC")]
    assert bounds and all(v == ("SECTION", "ENDSEC")[n % 2] for n, v in enumerate(bounds)) and len(bounds) % 2 == 0, \
        "unbalanced DXF SECTION/ENDSEC"
    starts = [i for i in range(len(pairs) - 1) if pairs[i] == (0, "SECTION") and pairs[i + 1] == (2, "ENTITIES")]
    assert starts, "no ENTITIES section"
    end = next(i for i in range(starts[0], len(pairs)) if pairs[i] == (0, "ENDSEC"))
    closed = 0
    current = None
    for code, value in pairs[starts[0] + 2:end]:
        if (code, value) == (0, "POLYLINE"):
            assert current is None, "POLYLINE inside a POLYLINE without SEQEND"
            current = {"closed": False, "vertices": 0}
        elif (code, value) == (0, "VERTEX"):
            assert current is not None, "VERTEX outside a POLYLINE"
            current["vertices"] += 1
        elif (code, value) == (0, "SEQEND"):
            assert current is not None, "SEQEND without POLYLINE"
            if current["closed"] and current["vertices"] >= 3:
                closed += 1
            current = None
        elif code == 70 and current is not None and current["vertices"] == 0:
            current["closed"] = bool(int(value) & 1)
    assert current is None, "POLYLINE without SEQEND"
    assert closed >= 1, "no closed POLYLINE with >= 3 VERTEX and SEQEND in ENTITIES"


CUTTER_VALIDATORS = {"DXF": validate_dxf, "HPGL": validate_hpgl, "G-code": validate_gcode}


def click(page, name, timeout=30000):
    """Click a control that Compose may rebuild under the pointer: retry until the live node takes it."""
    from playwright.sync_api import Error as PlaywrightError
    for attempt in range(6):
        node = control(page, name)
        try:
            node.wait_for(state="visible", timeout=timeout)
            node.click(force=True, timeout=5000)
            return
        except PlaywrightError:
            if attempt == 5:
                raise
            page.wait_for_timeout(500)


def wait_ready(page, timeout=300000):
    """Export is in the menu and always opens; the studio has settled once its progress notes are gone."""
    control(page, "Menu").wait_for(state="visible", timeout=timeout)
    page.wait_for_timeout(1500)
    expect(page.get_by_label(re.compile("Making the stencil|Updating stencil|Working")).first).to_be_hidden(timeout=timeout)


def open_export(page):
    """Open the Export sheet from the menu."""
    click(page, "Menu")
    control(page, "Export").wait_for(state="visible", timeout=10000)
    page.wait_for_timeout(500)
    click(page, "Export")
    page.wait_for_timeout(500)


def canvas_point(width, height, fx, fy):
    """A point inside the picture area: left of the tool column on wide screens, above the tray on phones."""
    if width >= 720:
        left, top, right, bottom = 0, 64, width - 360, height
    else:
        left, top, right, bottom = 0, 64, width, int(height * .48)
    return left + (right - left) * fx, top + (bottom - top) * fy


def drag(page, start, end, steps=12):
    """A real pointer drag on the Compose canvas."""
    page.mouse.move(*start)
    page.mouse.down()
    page.mouse.move(*end, steps=steps)
    page.mouse.up()


def smoke(browser, url, width, height, directory, profile=False):
    context = browser.new_context(viewport={"width": width, "height": height},
                                  device_scale_factor=1, accept_downloads=True,
                                  has_touch=width < 720)
    # First-run tutorial steps open as modal dialogs and hide the controls behind them (#103), so the
    # flow under test starts with every step already marked seen.
    context.add_init_script(
        "try { localStorage.setItem('stencil-artist:tutorial.seen', "
        "'start,projects,subject,colour,light,edges,check,export'); } catch (e) {}")
    page = context.new_page()
    errors = []
    records = []
    page.on("pageerror", lambda error: errors.append(str(error)))
    if profile:
        page.on("console", lambda message: records.append(message.text)
                if message.text.startswith("StencilPerf ") else None)
        parts = urlsplit(url)
        query = [(key, value) for key, value in parse_qsl(parts.query, keep_blank_values=True)
                 if key != "profile"]
        url = urlunsplit(parts._replace(query=urlencode(query + [("profile", "1")])))
    page.set_default_timeout(20000)
    label = f"{width}x{height}"
    try:
        response = page.goto(url, wait_until="load", timeout=90000)
        assert response and response.ok, f"Failed to load {url}"
        page.locator("#loading").wait_for(state="detached", timeout=90000)
        page.locator("canvas").first.wait_for(state="visible")
        # Compose's semantic divs are overlays; the real canvas receives pointer events.
        # Forced locator clicks still send physical browser pointer input at those bounds.
        # Do not invoke DOM click handlers or bypass the actual chooser/download assertions.
        # Enable the browser accessibility tree before looking up Compose semantics.
        page.keyboard.press("Tab")
        control(page, "Open image").wait_for(state="visible")
        page.screenshot(path=directory / f"{label}-initial.png")

        from skimage import data
        fixture = Image.fromarray(data.astronaut()).convert("RGB").resize((256, 256))
        buffer = io.BytesIO()
        fixture.save(buffer, format="PNG")
        fixture.save(directory / f"{label}-input.png")
        with page.expect_file_chooser() as chooser:
            control(page, "Open image").click(force=True)
        chooser.value.set_files({"name": "smoke.png", "mimeType": "image/png",
                                 "buffer": buffer.getvalue()})
        # Processing shows its progress in place on the canvas; nothing blocks the studio and no dialog appears.
        control(page, "Subject tool").wait_for(state="visible")
        assert page.locator("dialog").count() == 0, "A modal dialog appeared during processing"
        page.screenshot(path=directory / f"{label}-subject.png")
        wait_ready(page)
        print("STENCIL ready", flush=True)

        # Subject: an erase stroke on the canvas lands in history and one Undo takes it back.
        click(page, "Subject tool")
        click(page, "Erase")
        drag(page, canvas_point(width, height, .2, .3), canvas_point(width, height, .35, .45))
        page.screenshot(path=directory / f"{label}-erase.png")
        expect(control(page, "Undo")).to_be_enabled(timeout=30000)
        wait_ready(page)
        page.wait_for_timeout(1000)  # the history records a change once it has settled
        click(page, "Undo")
        wait_ready(page)
        page.screenshot(path=directory / f"{label}-erase-undone.png")
        print("SUBJECT erase stroke and undo", flush=True)

        # Light: drag on the picture to place the light.
        click(page, "Light tool")
        drag(page, canvas_point(width, height, .5, .5), canvas_point(width, height, .8, .2))
        wait_ready(page)
        page.screenshot(path=directory / f"{label}-light.png")
        print("LIGHT placed by dragging", flush=True)

        # Colour: one look.
        click(page, "Colour tool")
        click(page, "Bold")
        wait_ready(page)
        page.screenshot(path=directory / f"{label}-colour.png")
        print("COLOUR look applied", flush=True)

        # Edges, then Check with its cut-risk view.
        click(page, "Edges tool")
        wait_ready(page)
        page.screenshot(path=directory / f"{label}-edges.png")
        click(page, "Check tool")
        click(page, "Cut risks")
        page.wait_for_timeout(1500)
        page.screenshot(path=directory / f"{label}-cut-risks.png")
        click(page, "Sheets")
        wait_ready(page)
        print("CHECK cut risks shown", flush=True)

        # Export sheet: every format through the one sheet.
        for attempt in range(6):
            # A tap while Export waits escorts to the reason instead of opening the sheet; retry until it opens.
            wait_ready(page)
            open_export(page)
            try:
                control(page, "Close export").wait_for(state="attached", timeout=30000)
                break
            except Exception:
                if attempt == 5:
                    raise
        page.screenshot(path=directory / f"{label}-export-sheet.png")

        def reveal(label):
            """Bring a control inside the Export sheet into view by wheeling over the sheet itself. Compose only
            exposes controls inside the visible part of a scrolling column, so an absent one is searched for by
            scrolling down to the end and then back up."""
            target = control(page, label)
            direction = 300
            for step in range(60):
                bounds = target.bounding_box(timeout=1000) if target.count() else None
                if bounds is not None and bounds["height"] > 0:
                    y = bounds["y"] + bounds["height"] / 2
                    if 40 < y < height - 20:
                        return target
                    direction = 300 if y >= height - 20 else -300
                elif step == 25:
                    direction = -300
                page.mouse.move(width / 2, height - 160)
                page.mouse.wheel(0, direction)
                page.wait_for_timeout(200)
            raise AssertionError(f"Unable to reveal {label!r}")

        def press(label):
            """Reveal and click a sheet control; Compose may replace the node between the two, so retry."""
            from playwright.sync_api import Error as PlaywrightError
            for attempt in range(5):
                try:
                    reveal(label).click(force=True, timeout=3000)
                    return
                except PlaywrightError:
                    if attempt == 4:
                        raise
                    page.wait_for_timeout(300)

        # Download the actual exports from the remaining stages, without calling the pipeline directly.
        import zipfile
        import xml.etree.ElementTree as ET
        def save(chip, button, name, wait_ms=300000):
            press(chip)
            target = reveal(button)
            expect(target).to_be_enabled(timeout=wait_ms)
            with page.expect_download(timeout=90000) as pending:
                target.click(force=True)
            path = directory / f"{width}x{height}-{name}"
            pending.value.save_as(path)
            assert path.stat().st_size > 0
            print(f"EXPORTED {name} {path.stat().st_size} bytes", flush=True)
            # The button reads "Exporting…" until the file is written; wait for it to come back.
            control(page, button).wait_for(state="attached", timeout=60000)
            return path

        output = save("PNG", "Save PNG", "composite.png")
        with Image.open(output) as decoded:
            # Isolation can remove any of the source borders. The photo's drawn frame is
            # model-dependent; require a nonempty frame within the known source dimensions.
            # Every independently downloaded plane and manifest must match this frame exactly.
            framed_size = decoded.size
            assert all(0 < extent <= 256 for extent in framed_size), f"Invalid framed dimensions: {framed_size}"
            rgba = decoded.convert("RGBA")
            alpha = rgba.getchannel("A")
            assert alpha.getextrema() == (0, 255), "Expected both isolated background and retained subject"
            colors = {p[:3] for p in rgba.getdata() if p[3] == 255}
            assert len(colors) > 1, "Stencil collapsed into a single paint color"
            print(f"PHOTO stencil colors: {len(colors)}; alpha range: {alpha.getextrema()}", flush=True)
        pack = save("ZIP", "Save ZIP", "pngs.zip")
        with zipfile.ZipFile(pack) as archive:
            names = [n for n in archive.namelist() if n.endswith(".png")]
            assert len(names) > 2, names
            for n in names:
                with Image.open(io.BytesIO(archive.read(n))) as png:
                    assert png.size == framed_size
        layered = save("StencilPack", "Save StencilPack", "layers.stencilpack")
        with zipfile.ZipFile(layered) as archive:
            assert archive.testzip() is None
            manifest = json.loads(archive.read("manifest.json"))
            assert manifest["format"] == "com.hereliesaz.stencilpack"
            assert manifest["version"] == 1 and manifest["order"] == "bottom-to-top"
            assert (manifest["width"], manifest["height"]) == framed_size
            assert len(manifest["layers"]) > 1
            with Image.open(io.BytesIO(archive.read(manifest["composite"]))) as packed, Image.open(output) as standalone:
                assert packed.convert("RGBA").tobytes() == standalone.convert("RGBA").tobytes()
            composed = Image.new("RGBA", framed_size)
            for layer in manifest["layers"]:
                with Image.open(io.BytesIO(archive.read(layer["file"]))) as png:
                    assert png.size == framed_size
                    composed = Image.alpha_composite(composed, png.convert("RGBA"))
            with Image.open(output) as standalone:
                assert composed.tobytes() == standalone.convert("RGBA").tobytes(), "Layer paint order differs from exported composite"
        pdf = save("Print PDF", "Save print PDF", "print.pdf")
        page.screenshot(path=directory / f"{width}x{height}-print.png")
        from pypdf import PdfReader
        reader = PdfReader(pdf, strict=True)
        assert len(reader.pages) > 1
        assert len(reader.page_labels) == len(reader.pages)
        assert len(set(reader.page_labels)) == len(reader.pages)
        assert reader.page_labels[0] == "Instructions 1"
        assert any(" - assembly map" in label for label in reader.page_labels)
        assert any(" - Row " in label for label in reader.page_labels)
        print(f"PDF pages: {len(reader.pages)}", flush=True)
        press("Cutter")
        page.screenshot(path=directory / f"{width}x{height}-cutter.png")
        press("One piece")
        for format, extension in (("SVG", "svg"), ("DXF", "dxf"), ("HPGL", "plt"), ("G-code", "gcode")):
            out = save(format, f"Save {format}", f"stencil.{extension}")
            if format == "SVG":
                root = ET.parse(out).getroot()
                assert root.tag.endswith("svg")
                assert any(node.tag.endswith("path") for node in root.iter())
            else:
                content = out.read_text(encoding="utf-8")
                try:
                    CUTTER_VALIDATORS[format](content)
                except AssertionError as problem:
                    raise AssertionError(f"Invalid {format} output: {problem}") from None
        click(page, "Close")
        control(page, "Close export").wait_for(state="detached", timeout=10000)
        control(page, "Menu").wait_for(state="visible")
        assert not errors, f"Uncaught browser errors: {errors}"
        if profile:
            assert any("status=ok " in record and "total_ms=" in record for record in records)
        print(f"PASS {label}: photograph through subject brush and undo, light, looks, edges, cut risks, and PNG, ZIP, StencilPack, print and cutter exports", flush=True)
    finally:
        try:
            page.screenshot(path=directory / f"{label}-last.png")
            # Record which semantic controls remain when a transition fails.
            (directory / f"{label}-accessibility.txt").write_text(
                page.locator("body").aria_snapshot())
        finally:
            if profile:
                (directory / f"{label}-timings.json").write_text(json.dumps(records, indent=2) + "\n")
            context.close()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    target = parser.add_mutually_exclusive_group(required=True)
    target.add_argument("--url")
    target.add_argument("--distribution", type=Path)
    parser.add_argument("--artifacts", type=Path, required=True)
    parser.add_argument("--chromium", help="Optional path to an installed Chromium executable")
    parser.add_argument("--profile", action="store_true", help="Capture local processing timings")
    args = parser.parse_args()
    args.artifacts.mkdir(parents=True, exist_ok=True)
    server = None
    url = args.url
    if args.distribution:
        candidates = [index.parent for index in args.distribution.rglob("index.html")
                      if (index.parent / "stencil-artist.js").is_file()]
        if len(candidates) != 1:
            parser.error(f"Expected exactly one distribution, found {candidates}")
        server = ThreadingHTTPServer(("127.0.0.1", 0),
                                     partial(SimpleHTTPRequestHandler, directory=candidates[0]))
        Thread(target=server.serve_forever, daemon=True).start()
        url = f"http://127.0.0.1:{server.server_port}/"
    try:
        with sync_playwright() as playwright:
            browser = playwright.chromium.launch(executable_path=args.chromium,
                args=["--force-renderer-accessibility"])
            try:
                for width, height in ((1280, 900), (390, 844)):
                    smoke(browser, url, width, height, args.artifacts, args.profile)
            finally:
                browser.close()
    finally:
        if server:
            server.shutdown()
            server.server_close()


if __name__ == "__main__":
    main()
