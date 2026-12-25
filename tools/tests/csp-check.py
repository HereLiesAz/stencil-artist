"""Loads the built web distribution and fails on a Content-Security-Policy violation, an uncaught page
error, a service worker that does not register, or an app that does not render.

Serves --distribution over http://localhost (a secure context), opens the page, waits for the Compose
canvas to show more than a flat fill, checks the service worker registered, then exercises the scanner
script load (same-origin script tag). Prints every problem and exits non-zero if there is one.
"""
import argparse
import base64
import sys
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from threading import Thread

from playwright.sync_api import Error, sync_playwright


# A drawn interface has text and controls, so many colours; an empty canvas over the page background has few.
MIN_COLOURS = 32

COUNT_COLOURS = """async png => {
    const bytes = Uint8Array.from(atob(png), c => c.charCodeAt(0));
    const bitmap = await createImageBitmap(new Blob([bytes], {type: 'image/png'}));
    const context = new OffscreenCanvas(bitmap.width, bitmap.height).getContext('2d');
    context.drawImage(bitmap, 0, 0);
    return new Set(new Uint32Array(context.getImageData(0, 0, bitmap.width, bitmap.height).data.buffer)).size;
}"""


def colours(page):
    """Distinct colours in the canvas as composited on screen; the loading text is hidden first."""
    page.evaluate("document.getElementById('loading')?.style.setProperty('visibility', 'hidden')")
    png = page.locator("canvas").first.screenshot()
    return page.evaluate(COUNT_COLOURS, base64.b64encode(png).decode())


class Quiet(SimpleHTTPRequestHandler):
    def log_message(self, *args):
        pass


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--distribution", type=Path, required=True)
    parser.add_argument("--chromium")
    args = parser.parse_args()
    index = next(args.distribution.rglob("index.html"))
    server = ThreadingHTTPServer(("127.0.0.1", 0), partial(Quiet, directory=str(index.parent)))
    Thread(target=server.serve_forever, daemon=True).start()
    url = f"http://127.0.0.1:{server.server_port}/"
    problems = []
    with sync_playwright() as p:
        browser = p.chromium.launch(executable_path=args.chromium) if args.chromium else p.chromium.launch()
        page = browser.new_page()
        page.add_init_script(
            "document.addEventListener('securitypolicyviolation', e => console.error('CSPVIOLATION ' + "
            "e.violatedDirective + ' ' + e.blockedURI));"
        )
        page.on("console", lambda m: problems.append(m.text) if ("CSPVIOLATION" in m.text or "Content Security Policy" in m.text) else None)
        page.on("pageerror", lambda e: problems.append(f"page error: {e}"))
        page.goto(url)
        try:
            page.wait_for_selector("canvas", state="attached", timeout=60000)
            page.wait_for_timeout(5000)
            seen = colours(page)
            print("colours on the canvas:", seen)
            if seen < MIN_COLOURS:
                problems.append(f"the app did not render: {seen} colours on its canvas")
        except Error as error:
            problems.append(f"the app did not render: {error}")
        # `ready` resolves only once a registered worker is active, and never rejects, so it is raced with a timer.
        if not page.evaluate(
            "Promise.race([navigator.serviceWorker.ready.then(() => true),"
            "new Promise(done => setTimeout(() => done(false), 15000))])"
        ):
            problems.append("the service worker did not register")
        # The same-origin script tags the app adds later must be allowed too.
        page.evaluate(
            "Promise.all(['ort/ort.wasm.min.js','zxing/zxing_reader.js'].map(src => new Promise((ok, no) => {"
            "const s = document.createElement('script'); s.src = src; s.onload = ok; s.onerror = no; document.head.appendChild(s);})))"
        )
        page.wait_for_timeout(1000)
        browser.close()
    if problems:
        print("Problems:")
        for line in problems:
            print("  ", line)
        sys.exit(1)
    print("No CSP violations or page errors; the app rendered and its service worker registered.")


main()
