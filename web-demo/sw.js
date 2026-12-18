/* ROADGUARD 360 offline app shell. */
const CACHE = 'roadguard360-web-v2';
const ROOT = self.location.href;
const url = (path) => new URL(path, ROOT).href;
const FALLBACK = url('./index.html');

const CORE = [
  url('./'),
  FALLBACK,
  url('./styles.css'),
  url('./app.js'),
  url('./i18n.js'),
  url('./favicon.svg'),
  url('./og-image.svg'),
  url('./manifest.webmanifest'),
  url('./icon-192.png'),
  url('./icon-512.png'),
  url('./robots.txt')
];

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE)
      .then((cache) => cache.addAll(CORE))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((key) => key !== CACHE).map((key) => caches.delete(key))))
      .then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', (event) => {
  const request = event.request;
  if (request.method !== 'GET') return;
  const requestUrl = new URL(request.url);
  if (requestUrl.origin !== self.location.origin) return;

  if (request.mode === 'navigate') {
    event.respondWith(
      fetch(request)
        .then((response) => {
          if (response && response.ok) {
            const copy = response.clone();
            caches.open(CACHE).then((cache) => cache.put(FALLBACK, copy));
          }
          return response;
        })
        .catch(() => caches.match(FALLBACK, { ignoreSearch: true }).then((cached) => cached || caches.match(url('./')) || Response.error()))
    );
    return;
  }

  event.respondWith(
    caches.match(request, { ignoreSearch: true }).then((cached) => {
      const network = fetch(request)
        .then((response) => {
          if (response && response.ok) {
            const copy = response.clone();
            caches.open(CACHE).then((cache) => cache.put(request, copy));
          }
          return response;
        })
        .catch(() => cached || Response.error());
      return cached || network;
    })
  );
});
