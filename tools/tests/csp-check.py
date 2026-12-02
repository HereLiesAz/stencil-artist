"""Loads the built web distribution and fails on any Content-Security-Policy violation.

Serves --distribution over http://localhost (a secure context), opens the page, waits for the Compose
canvas, lets the service worker register, then exercises the scanner script load (same-origin script
tag). Prints every violation and exits non-zero if there is one, or if the app never drew.
"""
import argparse
import sys
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from threading import Thread

from playwright.sync_api import sync_playwright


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
        page.on("pageerror", lambda e: print("pageerror:", e))
        page.goto(url)
        page.wait_for_selector("canvas", state="attached", timeout=60000)
        page.wait_for_timeout(5000)
        registered = page.evaluate("navigator.serviceWorker.getRegistration().then(r => !!r)")
        print("service worker registered:", registered)
        # The same-origin script tags the app adds later must be allowed too.
        page.evaluate(
            "Promise.all(['ort/ort.wasm.min.js','zxing/zxing_reader.js'].map(src => new Promise((ok, no) => {"
            "const s = document.createElement('script'); s.src = src; s.onload = ok; s.onerror = no; document.head.appendChild(s);})))"
        )
        page.wait_for_timeout(1000)
        browser.close()
    if problems:
        print("CSP violations:")
        for line in problems:
            print("  ", line)
        sys.exit(1)
    print("No CSP violations; app drew its canvas.")


main()
