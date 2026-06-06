import { initializeApp, getApps, getApp } from "firebase/app";
import { getMessaging, getToken, onMessage, isSupported } from "firebase/messaging";
import { toast } from "sonner";
import { firebaseConfig, VAPID_PUBLIC_KEY } from "./firebase-config";
import { saveFcmToken } from "@/lib/push-token.functions";

export const FCM_SW_SCOPE = "/firebase-cloud-messaging-push-scope/";

function getFirebaseApp() {
  return getApps().length ? getApp() : initializeApp(firebaseConfig);
}

async function registerSW(): Promise<ServiceWorkerRegistration | null> {
  if (!("serviceWorker" in navigator)) return null;
  try {
    const existing = await navigator.serviceWorker.getRegistration(FCM_SW_SCOPE);
    if (existing) return existing;
    return await navigator.serviceWorker.register("/firebase-messaging-sw.js", { scope: FCM_SW_SCOPE });
  } catch (e) {
    console.warn("FCM SW register failed:", e);
    return null;
  }
}

/**
 * Solicita permissão e salva o token FCM no perfil do usuário.
 * Retorna o token ou null.
 */
export async function requestPushPermissionAndSaveToken(userId: string): Promise<string | null> {
  try {
    if (typeof window === "undefined") return null;
    if (!(await isSupported())) return null;
    if (!("Notification" in window)) return null;

    let permission = Notification.permission;
    if (permission === "default") permission = await Notification.requestPermission();
    if (permission !== "granted") return null;

    const swReg = await registerSW();
    if (!swReg) return null;

    const messaging = getMessaging(getFirebaseApp());
    const token = await getToken(messaging, {
      vapidKey: VAPID_PUBLIC_KEY,
      serviceWorkerRegistration: swReg,
    });
    if (!token) return null;

    await saveFcmToken({ data: { token } });
    try {
      localStorage.setItem(`afilishop_push_enabled_${userId}`, "1");
      localStorage.setItem(`afilishop_fcm_token_${userId}`, token);
    } catch {}
    console.log("[fcm] token saved to profile:", userId);

    // Foreground messages
    onMessage(messaging, (payload) => {
      const data = payload.data ?? {};
      const title = payload.notification?.title || data.title || "Afilishop";
      const body = payload.notification?.body || data.body || "";
      toast(title, { description: body });
      if (Notification.permission === "granted") {
        registerSW()
          .then((reg) => reg?.showNotification(title, {
            body,
            icon: "/icons/icon-192x192.png",
            badge: "/icons/icon-96x96.png",
            image: payload.notification?.image || data.image,
            tag: data.tag || `afilishop-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
            renotify: true,
            data: { url: data.url || "/", type: data.type || "admin" },
          }))
          .catch((e) => console.warn("[fcm] foreground notification failed", e));
      }
    });

    return token;
  } catch (e) {
    console.warn("requestPushPermissionAndSaveToken error:", e);
    return null;
  }
}
