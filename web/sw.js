// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
//
// Offline support. The shell and the small catalogue files are pre-cached on
// install so the app opens with no network at all; word lists, definition shards
// and theme artwork are cached the first time they are used, because
// pre-caching all of them would mean a 3.7 MB download before the first round.
//
// CACHE is bumped by the deploy workflow, which is what retires an old build:
// anything not in the current cache name is deleted on activate.

const CACHE = 'word-study-v1';

const SHELL = [
  '.', 'index.html', 'app.js', 'game.js', 'styles.css',
  'manifest.webmanifest',
  'icons/icon-192.png', 'icons/icon-512.png',
  'data/lists.json', 'data/themes.json', 'data/meta.json',
];

self.addEventListener('install', (event) => {
  event.waitUntil((async () => {
    const cache = await caches.open(CACHE);
    // addAll fails the whole install if any single file 404s, which would leave
    // the app with no offline support at all; each is added on its own instead.
    await Promise.all(SHELL.map((url) =>
      cache.add(url).catch(() => console.warn('[sw] could not cache', url))));
    self.skipWaiting();
  })());
});

self.addEventListener('activate', (event) => {
  event.waitUntil((async () => {
    for (const key of await caches.keys()) {
      if (key !== CACHE) await caches.delete(key);
    }
    await self.clients.claim();
  })());
});

self.addEventListener('fetch', (event) => {
  const { request } = event;
  if (request.method !== 'GET') return;
  const url = new URL(request.url);
  if (url.origin !== self.location.origin) return;

  event.respondWith((async () => {
    const cached = await caches.match(request, { ignoreSearch: true });
    if (cached) {
      // Refresh in the background so a redeploy is picked up next time, without
      // making the user wait for the network now.
      event.waitUntil((async () => {
        try {
          const fresh = await fetch(request);
          if (fresh.ok) (await caches.open(CACHE)).put(request, fresh.clone());
        } catch { /* offline: the cached copy stands */ }
      })());
      return cached;
    }
    try {
      const response = await fetch(request);
      if (response.ok) (await caches.open(CACHE)).put(request, response.clone());
      return response;
    } catch {
      // A navigation with nothing cached still gets the app, not a browser error.
      if (request.mode === 'navigate') {
        const shell = await caches.match('index.html');
        if (shell) return shell;
      }
      throw new Error('offline and not cached');
    }
  })());
});
