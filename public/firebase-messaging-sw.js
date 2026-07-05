// Firebase Cloud Messaging Service Worker — Afilishop
importScripts("https://www.gstatic.com/firebasejs/10.13.2/firebase-app-compat.js");
importScripts("https://www.gstatic.com/firebasejs/10.13.2/firebase-messaging-compat.js");

firebase.initializeApp({
  apiKey: "AIzaSyCKMzYs8PbPPF6dXGRu8yTKPFywE9Gf5iA",
  authDomain: "afilishopp-b1569.firebaseapp.com",
  projectId: "afilishopp-b1569",
  storageBucket: "afilishopp-b1569.firebasestorage.app",
  messagingSenderId: "61259740700",
  appId: "1:61259740700:web:14bfd96ed76cf4279b11d9",
});

const messaging = firebase.messaging();

function uniqueTag(base) {
  return `${base || "afilishop"}-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
}

// Handles BOTH notification and data-only messages in background.
messaging.onBackgroundMessage((payload) => {
  const n = payload.notification || {};
  const data = payload.data || {};
  const title = n.title || data.title || "Afilishop";
  const body = n.body || data.body || "Você tem uma nova notificação";
  const tag = uniqueTag(data.tag); // ALWAYS unique → never overwrite

  self.registration.showNotification(title, {
    body,
    icon: "/icons/icon-192x192.png",
    badge: "/icons/icon-96x96.png",
    image: n.image || data.image,
    vibrate: [200, 100, 200],
    tag,
    renotify: true,
    requireInteraction: false,
    data: { url: data.url || "/", themeColor: "#F37335", tag, type: data.type || "admin" },
  });
});

// Some browsers route data-only messages through the raw 'push' event.
self.addEventListener("push", (event) => {
  if (!event.data) return;
  let payload = {};
  try { payload = event.data.json(); } catch { payload = { data: { body: event.data.text() } }; }
  // If FCM SDK already handled it via onBackgroundMessage, this is a no-op
  // because that listener also calls showNotification. To avoid duplicates we
  // only act here when there's NO 'from' field (non-FCM push) — FCM always sets it.
  if (payload && payload.from) return;
  const d = payload.data || payload || {};
  const title = d.title || "Afilishop";
  const tag = uniqueTag(d.tag);
  event.waitUntil(
    self.registration.showNotification(title, {
      body: d.body || "Você tem uma nova notificação",
      icon: "/icons/icon-192x192.png",
      badge: "/icons/icon-96x96.png",
      tag,
      renotify: true,
      data: { url: d.url || "/", tag },
    }),
  );
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const url = (event.notification.data && event.notification.data.url) || "/";
  event.waitUntil(
    self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((list) => {
      for (const c of list) {
        if ("focus" in c) {
          c.navigate(url);
          return c.focus();
        }
      }
      if (self.clients.openWindow) return self.clients.openWindow(url);
    }),
  );
});
