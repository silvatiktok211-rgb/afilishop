// Afilishop PWA Service Worker
const CACHE_NAME = "afilishop-v2";
const OFFLINE_URL = "/offline.html";
const PRECACHE_URLS = [
  "/",
  "/offline.html",
  "/manifest.json",
  "/icons/icon-192x192.png",
  "/icons/icon-512x512.png",
];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME)
      .then((cache) => cache.addAll(PRECACHE_URLS))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (event) => {
  const req = event.request;
  if (req.method !== "GET") return;
  const url = new URL(req.url);
  if (url.origin !== self.location.origin) return;

  // NetworkFirst for HTML navigation with offline fallback
  if (req.mode === "navigate") {
    event.respondWith(
      fetch(req)
        .then((res) => {
          const copy = res.clone();
          caches.open(CACHE_NAME).then((c) => c.put(req, copy)).catch(() => {});
          return res;
        })
        .catch(() => caches.match(req).then((r) => r || caches.match(OFFLINE_URL)))
    );
    return;
  }

  // CacheFirst for static assets
  event.respondWith(
    caches.match(req).then((cached) => {
      if (cached) return cached;
      return fetch(req).then((res) => {
        if (res.ok && ["image", "style", "script", "font"].includes(req.destination)) {
          const copy = res.clone();
          caches.open(CACHE_NAME).then((c) => c.put(req, copy)).catch(() => {});
        }
        return res;
      }).catch(() => cached);
    })
  );
});

// Push notifications — branded Afilishop appearance
self.addEventListener("push", (event) => {
  let payload = { body: "Você tem uma nova notificação" };
  try { if (event.data) payload = { ...payload, ...event.data.json() }; } catch { /* noop */ }
  const body = payload.body || payload.message || "Você tem uma nova notificação";
  const subtitle = payload.title && payload.title !== "Afilishop" ? payload.title : undefined;
  event.waitUntil(
    self.registration.showNotification("Afilishop", {
      body: subtitle ? `${subtitle}\n${body}` : body,
      icon: "/icons/icon-192x192.png",
      badge: "/icons/icon-96x96.png",
      image: payload.image,
      vibrate: [200, 100, 200],
      tag: payload.tag || "afilishop-notification",
      renotify: true,
      requireInteraction: false,
      data: { url: payload.url || "/", themeColor: "#F37335" },
      actions: [{ action: "open", title: "Abrir App" }],
    })
  );
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const targetUrl = (event.notification.data && event.notification.data.url) || "/";
  event.waitUntil(
    self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((clientList) => {
      for (const client of clientList) {
        if ("focus" in client) { client.navigate(targetUrl); return client.focus(); }
      }
      if (self.clients.openWindow) return self.clients.openWindow(targetUrl);
    })
  );
});

// Background sync
self.addEventListener("sync", (event) => {
  if (event.tag === "sync-data") {
    event.waitUntil(Promise.resolve());
  }
});
