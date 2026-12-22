/* Cache the static application shell only. Product lookups and translations always use the network. */
'use strict';

const CACHE_NAME = 'gidanaliz-shell-v11';
const BASE_URL = new URL('./', self.location.href);
const INDEX_URL = new URL('index.html', BASE_URL).href;
const OFFLINE_URL = new URL('offline.html', BASE_URL).href;
const SHELL_FILES = [
  '',
  'index.html',
  'offline.html',
  'styles.css',
  'core.js',
  'app.js',
  'pwa.js',
  'manifest.webmanifest',
  'assets/ingredient_jar_overlay.png',
  'assets/nutrition-crystal-texture.jpg',
  'assets/nutrition-grain-texture.jpg',
  'assets/nutrition-liquid-texture.jpg',
  'assets/nutrition-sparkling-texture.jpg',
  'assets/nutrition-cola-texture.jpg',
  'assets/gidanaliz-icon.svg',
  'assets/pwa-icon-192.png',
  'assets/pwa-icon-512.png',
  'assets/apple-touch-icon.png'
].map((file) => new URL(file, BASE_URL).href);

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME)
      .then((cache) => cache.addAll(SHELL_FILES))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => {
        const hasPreviousShell = keys.some((key) => key.startsWith('gidanaliz-shell-') && key !== CACHE_NAME);
        return Promise.all(keys
          .filter((key) => key.startsWith('gidanaliz-shell-') && key !== CACHE_NAME)
          .map((key) => caches.delete(key)))
          .then(() => hasPreviousShell);
      })
      .then((hasPreviousShell) => self.clients.claim().then(() => hasPreviousShell))
      .then((hasPreviousShell) => {
        if (!hasPreviousShell) return undefined;
        return self.clients.matchAll({ type: 'window', includeUncontrolled: true })
          .then((clients) => Promise.all(clients.map((client) => {
            if (typeof client.navigate !== 'function') return undefined;
            return client.navigate(client.url).catch(() => undefined);
          })));
      })
  );
});

self.addEventListener('fetch', (event) => {
  const request = event.request;
  if (request.method !== 'GET') return;

  const url = new URL(request.url);
  if (url.origin !== BASE_URL.origin || !url.href.startsWith(BASE_URL.href)) return;

  if (request.mode === 'navigate') {
    event.respondWith((async () => {
      try {
        const response = await fetch(request);
        if (response && response.ok) {
          const cache = await caches.open(CACHE_NAME);
          cache.put(request, response.clone()).catch(() => {});
        }
        return response;
      } catch (_error) {
        const cache = await caches.open(CACHE_NAME);
        return await cache.match(request)
          || await cache.match(BASE_URL.href)
          || await cache.match(INDEX_URL)
          || await cache.match(OFFLINE_URL)
          || new Response('Çevrimdışısın. Uygulama ilk kez çevrimiçiyken açılmalı.', {
            status: 503,
            headers: { 'Content-Type': 'text/plain; charset=utf-8' }
          });
      }
    })());
    return;
  }

  event.respondWith((async () => {
    const cache = await caches.open(CACHE_NAME);
    const cached = await cache.match(request);
    if (cached) return cached;
    try {
      const response = await fetch(request);
      if (response && response.ok && response.type !== 'opaque') {
        cache.put(request, response.clone()).catch(() => {});
      }
      return response;
    } catch (_error) {
      return new Response('Bu kaynak çevrimdışı kullanılamıyor.', {
        status: 503,
        headers: { 'Content-Type': 'text/plain; charset=utf-8' }
      });
    }
  })());
});
