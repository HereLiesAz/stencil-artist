// Stencil Artist service worker: makes the app installable and usable offline.
//
// Everything is fetched relative to this file, so the app works from a sub-path
// (GitHub Pages serves it at /<repository>/).
//
// Two kinds of file, two rules:
//  - HEAVY files (the WebAssembly binaries, the ONNX runtime, the barcode reader in zxing/, the models, and the paint catalogue
//    paints.tsv, which is small but changes only with a release) are cached for good; the big ones are
//    tens of megabytes. Cache first: once fetched they are never fetched again, and they
//    are cached when first used, not up front, so nobody downloads a model they never run.
//  - The SHELL (index.html, the app's JavaScript, the manifest, icons) is small. Network first, so
//    a new release is picked up on the next visit; the cache is the fallback when offline.
//
// VERSION is not edited by hand. The build (composeApp/build.gradle.kts, `wasmJsProcessResources`)
// replaces the placeholder below with a hash of every heavy file it ships (models, the ONNX runtime,
// the zxing-wasm reader, the paint catalogue when it is included), so a heavy file that changes under
// the same name always gets new caches. The app's own .wasm files are content-hashed already.
const VERSION = '__BUILD_VERSION__';
const SHELL = `stencil-artist-shell-${VERSION}`;
const HEAVY = `stencil-artist-heavy-${VERSION}`;

const SHELL_FILES = ['./', 'index.html', 'stencil-artist.js', 'manifest.webmanifest',
  'icons/icon-192.png', 'icons/icon-512.png', 'icons/icon-maskable-512.png',
  'icons/apple-touch-icon.png', 'scanner.js', 'register-sw.js'];

const isHeavy = (url) => /\.(wasm|onnx|tsv)$/.test(url.pathname) || url.pathname.includes('/ort/') ||
  url.pathname.includes('/zxing/');

// The app's own WebAssembly has content-hashed names that only the built script knows. It is requested before
// this worker controls the first visit, so without fetching it here the app cannot start offline.
async function precacheAppWasm() {
  const script = await (await caches.open(SHELL)).match('stencil-artist.js');
  if (!script) return;
  const names = new Set((await script.text()).match(/[0-9a-f]{16,}\.wasm/g) || []);
  const heavy = await caches.open(HEAVY);
  await Promise.all([...names].map((name) => heavy.add(name).catch(() => undefined)));
}

// The page says what it loaded before this worker took control (fonts, pictures); keep those too.
async function keep(urls) {
  for (const href of urls) {
    const url = new URL(href, self.location.href);
    if (url.origin !== self.location.origin) continue;
    const cache = await caches.open(isHeavy(url) ? HEAVY : SHELL);
    if (!(await cache.match(url.href))) await cache.add(url.href).catch(() => undefined);
  }
}

self.addEventListener('message', (event) => {
  if (event.data && Array.isArray(event.data.keep)) event.waitUntil(keep(event.data.keep));
});

self.addEventListener('install', (event) => {
  // The shell is fetched up front so the very first offline visit has something to show. A file
  // that fails to fetch does not fail the install: the app still works online.
  event.waitUntil(
    caches.open(SHELL)
      .then((cache) => Promise.all(SHELL_FILES.map((file) => cache.add(file).catch(() => undefined))))
      .then(() => precacheAppWasm().catch(() => undefined))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener('activate', (event) => {
  // Drop caches left by earlier versions.
  event.waitUntil(
    caches.keys()
      .then((names) => Promise.all(names.filter((n) => n !== SHELL && n !== HEAVY).map((n) => caches.delete(n))))
      .then(() => self.clients.claim())
  );
});

async function cacheFirst(request) {
  const cache = await caches.open(HEAVY);
  const hit = await cache.match(request);
  if (hit) return hit;
  const response = await fetch(request);
  // Only complete, successful responses are kept (not a 206 range or an opaque error).
  if (response.status === 200) {
    // Cache Storage can reject when the browser is out of space. Download success must not
    // depend on optional persistence: keep the app usable online even with no cache capacity.
    try {
      await cache.put(request, response.clone());
    } catch (_) {
      // The fetched response still belongs to the caller.
    }
  }
  return response;
}

async function networkFirst(request) {
  const cache = await caches.open(SHELL);
  try {
    const response = await fetch(request);
    if (response.status === 200) {
      // Awaited and caught: an unhandled rejection (cache full, storage cleared) must not break a
      // page load whose network fetch succeeded, and the write must finish before the worker idles.
      try {
        await cache.put(request, response.clone());
      } catch (_) {
        // The fetched response still belongs to the caller.
      }
    }
    return response;
  } catch (offline) {
    const hit = await cache.match(request, { ignoreSearch: true });
    if (hit) return hit;
    // A navigation to any path inside the app falls back to the app itself.
    if (request.mode === 'navigate') {
      const shell = await cache.match('index.html');
      if (shell) return shell;
    }
    throw offline;
  }
}

self.addEventListener('fetch', (event) => {
  const request = event.request;
  const url = new URL(request.url);
  // Cache just the approved on-demand depth model across sessions. Other cross-origin requests
  // are never intercepted; background isolation and normal web traffic are unchanged.
  const depthModel = url.hostname === 'huggingface.co' &&
    url.pathname === '/onnx-community/depth-anything-v2-small/resolve/f7421df0cc30f121782ab050d42f0a423291dcde/onnx/model_quantized.onnx';
  if (request.method !== 'GET') return;
  if (depthModel) {
    event.respondWith(cacheFirst(request));
  } else if (url.origin === self.location.origin) {
    event.respondWith(isHeavy(url) ? cacheFirst(request) : networkFirst(request));
  }
});
