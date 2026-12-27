"""Browser regression against the actual Wasm distribution, not a mock of Compose.

Use the browser's accessibility tree and native file chooser/download events.
A transparent input deliberately avoids model inference; depth and physical-device
checks remain separate acceptance gates. Save screenshots even on failure.
"""
import sys
import re
import argparse
import io
import json
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from threading import Thread
from urllib.parse import parse_qsl, urlencode, urlsplit, urlunsplit

from PIL import Image
from playwright.sync_api import sync_playwright, expect


def control(page, name, last=False):
    """Resolve one visible real control, without relying on screen coordinates."""
    # Every control exercised here is a real Compose Button or OutlinedButton.
    # Do not choose a text fallback based on an instantaneous count: modal removal
    # and stage navigation rebuild the accessibility tree asynchronously.
    # Some Compose trays expose both a wrapper and its nested button with the same
    # accessible name. In those cases the first match is the hidden wrapper.
    # Chips may be tabs or radios; everything else is a button.
    matches = (
        page.get_by_role("button", name=name, exact=True)
        .or_(page.get_by_role("tab", name=name, exact=True))
        .or_(page.get_by_role("radio", name=name, exact=True))
    )
    return matches.last if last else matches.first


def click(page, name, timeout=30000, last=False):
    """Click a control that Compose may rebuild under the pointer: retry until the live node takes it."""
    from playwright.sync_api import Error as PlaywrightError
    for attempt in range(6):
        node = control(page, name, last=last)
        try:
            node.wait_for(state="visible", timeout=timeout)
            node.click(force=True, timeout=5000)
            return
        except PlaywrightError:
            if attempt == 5:
                raise
            page.wait_for_timeout(500)


def choose(page, item):
    """Open the ring from Menu and pick [item]; the ring is drawn last, so its entry is the last of that name."""
    click(page, "Menu")
    control(page, "Close menu").wait_for(state="attached", timeout=10000)
    page.wait_for_timeout(500)  # the entries are still travelling to their places
    click(page, item, last=True)
    control(page, "Close menu").wait_for(state="detached", timeout=10000)


def scroll_panel_to(page, name, last=False):
    """Scroll the Show panel with a real wheel gesture until [name] is on screen.

    Compose Web's verticalScroll is not reliably scrolled by DOM scroll_into_view_if_needed(), and the canvas
    is drawn over the accessibility nodes, so the mouse is moved to a spot in the panel rather than hovered."""
    target = control(page, name, last=last)
    target.wait_for(state="attached", timeout=10000)
    # The foot of the screen is inside the panel on a phone; beside the canvas, the right-hand column is.
    size = page.viewport_size
    narrow = size["width"] < 720
    page.mouse.move(size["width"] / 2 if narrow else size["width"] - 180, size["height"] - 120)
    for step in [150] * 30 + [-150] * 40:
        if target.is_visible():
            break
        page.mouse.wheel(0, step)
        page.wait_for_timeout(200)
    target.wait_for(state="visible", timeout=10000)
    page.wait_for_timeout(800)  # a click during the scroll lands where the chip was


def wait_ready(page, timeout=120000):
    """Menu is always there in the studio, which has settled once its progress notes are gone."""
    control(page, "Menu").wait_for(state="visible", timeout=timeout)
    page.wait_for_timeout(1500)
    expect(page.get_by_label(re.compile("Making the stencil|Updating stencil|Working")).first).to_be_hidden(timeout=timeout)


def open_export(page):
    """Open the Export sheet from the ring."""
    choose(page, "Export")
    page.wait_for_timeout(500)


def layers(page, count, timeout=60000):
    """The Colour tool's layer stepper names its value, so an undo or redo is checked by what it shows."""
    page.get_by_label(f"{count} layers", exact=True).first.wait_for(state="visible", timeout=timeout)


def close_sheet(page):
    """Close the Export sheet and wait for its scrim to go, so the next click reaches the studio, not the scrim."""
    click(page, "Close")
    control(page, "Close export").wait_for(state="detached", timeout=10000)


def open_sheet(page):
    """Open the Export sheet. Restoring regenerates the stencil, so Export can be ready for a moment and then wait
    again; a tap while it waits escorts to the reason instead of opening the sheet. Retry until the sheet is up."""
    from playwright.sync_api import Error as PlaywrightError
    for attempt in range(6):
        wait_ready(page)
        try:
            open_export(page)
            control(page, "Close export").wait_for(state="attached", timeout=30000)
            return
        except PlaywrightError:
            if attempt == 5:
                raise
            # Export is left out of the ring until there is a stencil: put the ring away and try again.
            if control(page, "Close menu").count():
                page.mouse.click(5, 5)
            page.wait_for_timeout(1000)


def export_png(page):
    """Open the Export sheet, keep PNG and save it. The sheet is rebuilt as the stencil lands, so retry
    until the live Save node takes the click."""
    from playwright.sync_api import Error as PlaywrightError
    open_sheet(page)
    click(page, "PNG")
    for attempt in range(4):
        target = control(page, "Save PNG")
        try:
            target.wait_for(state="visible", timeout=30000)
            expect(target).to_be_enabled(timeout=120000)
            with page.expect_download(timeout=20000) as pending:
                target.click(force=True, timeout=5000)
            download = pending.value
            close_sheet(page)
            return download
        except (PlaywrightError, AssertionError) as problem:
            if attempt == 3:
                raise
            print(f"RETRY export: {str(problem).splitlines()[0]}", flush=True)
            page.wait_for_timeout(500)


def smoke(browser, url, width, height, directory, profile=False):
    context = browser.new_context(viewport={"width": width, "height": height},
                                  device_scale_factor=1, accept_downloads=True,
                                  has_touch=width < 720)
    # First-run tutorial steps open as modal dialogs and hide the controls behind them (#103), so the
    # flow under test starts with every step already marked seen.
    context.add_init_script(
        "try { localStorage.setItem('stencil-artist:tutorial.seen', "
        "'start,projects,studio,subject,colour,light,edges,check,export'); } catch (e) {}")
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

        fixture = Image.new("RGBA", (80, 48), (0, 0, 0, 0))
        fixture.paste((240, 48, 24, 255), (8, 8, 32, 40))
        fixture.paste((30, 210, 180, 255), (40, 8, 72, 40))
        buffer = io.BytesIO()
        fixture.save(buffer, format="PNG")
        with page.expect_file_chooser() as chooser:
            control(page, "Open image").click(force=True)
        chooser.value.set_files({"name": "smoke.png", "mimeType": "image/png",
                                 "buffer": buffer.getvalue()})
        # Processing shows its progress in place on the canvas; nothing blocks the studio and no dialog appears.
        control(page, "Menu").wait_for(state="visible")
        assert page.locator("dialog").count() == 0, "A modal dialog appeared during processing"
        page.screenshot(path=directory / f"{label}-studio.png")
        wait_ready(page)

        # One global history: a change in one set of controls is undone and redone from the top.
        choose(page, "Colour")
        layers(page, 2)
        click(page, "More layers")
        layers(page, 3)
        wait_ready(page)
        page.wait_for_timeout(1000)  # the history records a change once it has settled
        click(page, "Undo")
        layers(page, 2)
        wait_ready(page)
        click(page, "Redo")
        layers(page, 3)
        wait_ready(page)
        page.wait_for_timeout(1000)
        click(page, "Undo")
        layers(page, 2)
        wait_ready(page)
        print(f"HISTORY {label}: undo and redo restored the layer count", flush=True)

        click(page, "Done")
        click(page, "Menu")
        page.wait_for_timeout(500)
        page.screenshot(path=directory / f"{label}-ring.png")
        page.mouse.click(5, 5)
        control(page, "Close menu").wait_for(state="detached", timeout=10000)
        # Holding the picture opens the same ring, once no controls are open over it.
        page.mouse.move(width / 2, height * .3)
        page.mouse.down()
        page.wait_for_timeout(900)
        page.mouse.up()
        control(page, "Close menu").wait_for(state="attached", timeout=10000)
        page.mouse.click(5, 5)
        control(page, "Close menu").wait_for(state="detached", timeout=10000)
        for tool in ("Cut out", "Colour", "Light", "Edges", "Check"):
            choose(page, tool)
            page.wait_for_timeout(500)
            page.screenshot(path=directory / f"{label}-tool-{tool.lower().replace(' ', '-')}.png")
        # The chosen view must survive switching tools. Actual sheet progression
        # is reachable without going to Check and must retain a complete comparison.
        choose(page, "Cut out")
        choose(page, "Look")
        click(page, "Diagnostics")
        scroll_panel_to(page, "View paint progression", last=True)
        click(page, "View paint progression", last=True)
        # Paint progression chooses sheet 1 itself.
        scroll_panel_to(page, "Compare views")
        click(page, "Compare views")
        choose(page, "Light")
        expect(page.get_by_label("Combined stencil", exact=True).first).to_be_visible(timeout=10000)
        expect(page.get_by_label("Painted through sheet 1", exact=True).first).to_be_visible(timeout=10000)
        page.screenshot(path=directory / f"{label}-progression.png")
        choose(page, "Look")
        scroll_panel_to(page, "Compare against fine source")
        click(page, "Compare against fine source")
        expect(page.get_by_label(re.compile(r"Source fine reference.*virtual paints")).first).to_be_visible(timeout=10000)
        scroll_panel_to(page, "Compare against fine evaluated")
        click(page, "Compare against fine evaluated")
        expect(page.get_by_label(re.compile(r"Evaluated fine reference.*virtual paints")).first).to_be_visible(timeout=10000)
        page.screenshot(path=directory / f"{label}-fine-evidence.png")
        choose(page, "Look")
        scroll_panel_to(page, "Stencil")
        click(page, "Stencil")
        output = directory / f"{label}-composite.png"
        export_png(page).save_as(output)
        with Image.open(output) as decoded:
            # Fixture occupies x=[8,72), y=[8,40); the documented five-pixel
            # framing margin gives x=[3,77), y=[3,45). Export is not source extent.
            assert decoded.size == (74, 42), f"Wrong framed export dimensions: {decoded.size}"
            rgba = decoded.convert("RGBA")
            assert rgba.getpixel((0, 0))[3] == 0, "Exterior became opaque"
            assert rgba.getpixel((15, 21))[3] != 0, "Left subject disappeared"
            assert rgba.getpixel((53, 21))[3] != 0, "Right subject disappeared"
            assert rgba.getpixel((15, 21)) != rgba.getpixel((53, 21)), "Distinct regions collapsed"
        page.screenshot(path=directory / f"{label}-images.png")
        # Observe the persisted checkpoint through the real storage transaction; do not assume
        # that completion of a download implies the asynchronously saved stage is committed.
        page.get_by_label("Saved", exact=True).wait_for(state="visible", timeout=30000)
        page.reload(wait_until="load", timeout=90000)
        page.locator("#loading").wait_for(state="detached", timeout=90000)
        page.keyboard.press("Tab")
        control(page, "Menu").wait_for(state="visible", timeout=60000)
        assert page.locator("dialog").count() == 0, "A modal dialog appeared after restoring"
        restored = directory / f"{label}-restored.png"
        export_png(page).save_as(restored)
        with Image.open(output) as before, Image.open(restored) as after:
            assert before.size == after.size
            assert before.convert("RGBA").tobytes() == after.convert("RGBA").tobytes(), "Restored stencil changed"

        # Projects: save a named version, delete it, and take the delete back before it lands.
        choose(page, "Projects")
        click(page, "Save this version")
        control(page, "Open Untitled").wait_for(state="visible", timeout=30000)
        page.screenshot(path=directory / f"{label}-projects.png")
        click(page, "Delete Untitled")
        click(page, "Undo delete", timeout=5000)
        control(page, "Open Untitled").wait_for(state="visible", timeout=10000)
        click(page, "Back to studio")
        control(page, "Menu").wait_for(state="visible")
        page.screenshot(path=directory / f"{label}-restored-screen.png")
        assert not errors, f"Uncaught browser errors: {errors}"
        if profile:
            assert any("status=ok " in record and "total_ms=" in record for record in records), (
                "No successful processing timing record")
        print(f"PASS {label}: startup, transparent image import, in-place progress, undo and redo, tools, PNG export, restore, projects")
    finally:
        try:
            page.screenshot(path=directory / f"{label}-last.png")
            # Record which semantic controls remain when a transition fails.
            tree = page.locator("body").aria_snapshot()
            (directory / f"{label}-accessibility.txt").write_text(tree)
            if sys.exc_info()[0] is not None:
                # Put the evidence in the job log, not only in the artifact: it says whether the app started,
                # crashed or is showing a dialog over the control the test is looking for.
                print(f"FAILED {label}: uncaught browser errors: {errors}", flush=True)
                print(f"FAILED {label}: accessibility tree:\n{tree[:3000]}", flush=True)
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
