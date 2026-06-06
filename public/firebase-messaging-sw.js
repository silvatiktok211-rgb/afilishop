// Firebase Cloud Messaging Service Worker — Afilishop
// Background push handler (foreground é tratado no app via onMessage)
importScripts("https://www.gstatic.com/firebasejs/10.13.2/firebase-app-compat.js");
importScripts("https://www.gstatic.com/firebasejs/10.13.2/firebase-messaging-compat.js");

firebase.initializeApp({
  apiKey: "AIzaSyAncGPwD4Rcbb9n3pWn2kJ3aKWiA69WScM",
  authDomain: "afileweb.firebaseapp.com",
  projectId: "afileweb",
  storageBucket: "afileweb.appspot.com",
  messagingSenderId: "905925231062",
  appId: "1:905925231062:web:REPLACE_ME",
});

const messaging = firebase.messaging();

messaging.onBackgroundMessage((payload) => {
  const n = payload.notification || {};
  const data = payload.data || {};
  const title = "Afilishop";
  const body = n.body || data.body || "Você tem uma nova notificação";
  const subtitle = n.title && n.title !== "Afilishop" ? n.title : undefined;

  self.registration.showNotification(title, {
    body: subtitle ? `${subtitle}\n${body}` : body,
    icon: "/icons/icon-192x192.png",
    badge: "/icons/icon-96x96.png",
    image: n.image || data.image,
    vibrate: [200, 100, 200],
    tag: data.tag || "afilishop-fcm",
    renotify: true,
    data: { url: data.url || "/", themeColor: "#F37335" },
  });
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
