// The service worker makes the app installable and keeps it working offline (see sw.js).
// Registered after load so it never competes with the app's own first download. This is a file, not
// an inline script, so the page's Content-Security-Policy needs no script hash or nonce.
if ('serviceWorker' in navigator) {
    window.addEventListener('load', () => {
        navigator.serviceWorker.register('sw.js').catch(() => {});
        // Once a worker is running, hand it the files this visit fetched without it, so they work offline.
        navigator.serviceWorker.ready.then((registration) => {
            const loaded = performance.getEntriesByType('resource').map((entry) => entry.name);
            registration.active.postMessage({ keep: loaded });
        }).catch(() => {});
    });
}
