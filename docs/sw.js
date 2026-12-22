/* Cache the static application shell only. Product lookups and translations always use the network. */
'use strict';

const CACHE_NAME = 'gidanaliz-shell-v3';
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
      .then((keys) => Promise.all(keys
        .filter((key) => key.startsWith('gidanaliz-shell-') && key !== CACHE_NAME)
        .map((key) => caches.delete(key))))
      .then(() => self.clients.claim())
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
