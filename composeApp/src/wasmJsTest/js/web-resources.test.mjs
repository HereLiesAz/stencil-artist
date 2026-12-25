// Regression tests for the web build's plain JavaScript: the barcode scanner and offline precaching.
// Run from the repository root with: node composeApp/src/wasmJsTest/js/web-resources.test.mjs
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import vm from "node:vm";

const resource = (name) => readFileSync(`composeApp/src/wasmJsMain/resources/${name}`, "utf8");

// zxing-wasm reports a UPC-E symbol's format as "UPCE"; the scanner must flag it as such.
{
  const element = () => ({ style: {}, setAttribute() {}, appendChild() {}, remove() {}, pause() {}, play: async () => {},
    readyState: 4, videoWidth: 10, videoHeight: 10,
    getContext: () => ({ drawImage() {}, getImageData: () => ({}) }) });
  let requested;
  let frame = 0;
  const context = vm.createContext({
    URL,
    document: { baseURI: "https://stencil.example/", createElement: element, body: { appendChild() {} } },
    navigator: { mediaDevices: { getUserMedia: async () => ({ getTracks: () => [] }) } },
    requestAnimationFrame: (tick) => (frame++ < 3 ? (setTimeout(() => tick(frame * 1000), 5), frame) : 0),
    cancelAnimationFrame() {},
    ZXingWASM: {
      prepareZXingModule: async () => {},
      readBarcodes: async (_, options) => {
        requested = options.formats;
        return [{ format: "UPCE", text: "0042100005264", isValid: true }];
      },
    },
  });
  vm.runInContext(resource("scanner.js"), context);
  const read = await new Promise((resolve, reject) => {
    const session = context.StencilScanner.start(
      (text, upcE) => { session.stop(); resolve({ text, upcE }); },
      (kind, message) => reject(new Error(`${kind} ${message}`)),
    );
    setTimeout(() => reject(new Error("no read")), 2000).unref();
  });
  assert.equal(read.upcE, true);
  assert.deepEqual([...requested], ["EAN13", "EAN8", "UPCA", "UPCE"]);
}

// Installing the service worker stores the app's own content-hashed .wasm, and the page can hand it
// whatever else it loaded before the worker was in control.
{
  const stores = new Map();
  const origin = "https://stencil.example";
  const absolute = (key) => new URL(typeof key === "string" ? key : key.url, `${origin}/app/`).href;
  const open = async (name) => {
    if (!stores.has(name)) stores.set(name, new Map());
    const store = stores.get(name);
    return {
      add: async (key) => {
        const body = key === "stencil-artist.js" ? 'e.exports="0123456789abcdef0123.wasm";r="fedcba9876543210fedc.wasm"' : "";
        store.set(absolute(key), { text: async () => body });
      },
      match: async (key) => store.get(absolute(key)),
    };
  };
  const handlers = {};
  vm.runInNewContext(resource("sw.js"), {
    URL,
    caches: { open },
    self: {
      location: { origin, href: `${origin}/app/sw.js` },
      addEventListener: (name, handler) => { handlers[name] = handler; },
      skipWaiting() {},
    },
  });
  const run = async (name, event) => {
    let work;
    handlers[name]({ ...event, waitUntil: (promise) => { work = promise; } });
    await work;
  };
  const cached = (kind) => [...[...stores].find(([name]) => name.includes(kind))[1].keys()];

  await run("install", {});
  assert.ok(cached("heavy").includes(`${origin}/app/0123456789abcdef0123.wasm`));
  assert.ok(cached("heavy").includes(`${origin}/app/fedcba9876543210fedc.wasm`));

  await run("message", { data: { keep: [`${origin}/app/composeResources/x/font/a.ttf`, "https://fonts.gstatic.com/f.woff2"] } });
  assert.ok(cached("shell").includes(`${origin}/app/composeResources/x/font/a.ttf`));
  assert.ok(![...stores.values()].some((store) => [...store.keys()].some((key) => key.includes("gstatic"))));
}

console.log("Web resource tests passed");
