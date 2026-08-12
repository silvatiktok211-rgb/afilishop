import { firebaseConfig, VAPID_PUBLIC_KEY } from "./firebase-config";
import { saveFcmToken } from "@/lib/push-token.functions";

export const FCM_SW_SCOPE = "/firebase-cloud-messaging-push-scope/";

async function loadFirebaseMessaging() {
  const [{ initializeApp, getApps, getApp }, { getMessaging, getToken, onMessage, isSupported }] = await Promise.all([
    import("firebase/app"),
    import("firebase/messaging"),
  ]);
  const app = getApps().length ? getApp() : initializeApp(firebaseConfig);
  return { messaging: getMessaging(app), getToken, onMessage, isSupported };
}

async function registerSW(): Promise<ServiceWorkerRegistration | null> {
  if (!("serviceWorker" in navigator)) return null;
  try {
    const existing = await navigator.serviceWorker.getRegistration(FCM_SW_SCOPE);
    if (existing) return existing;
    return await navigator.serviceWorker.register("/firebase-messaging-sw.js", { scope: FCM_SW_SCOPE });
  } catch (error) {
    console.warn("FCM SW register failed:", error);
    return null;
  }
}

/**
 * Solicita permissão e salva o token FCM no perfil. O SDK do Firebase é
 * importado apenas quando o usuário ativa notificações.
 */
export async function requestPushPermissionAndSaveToken(userId: string): Promise<string | null> {
  try {
    if (typeof window === "undefined" || !("Notification" in window)) return null;
    const { messaging, getToken, onMessage, isSupported } = await loadFirebaseMessaging();
    if (!(await isSupported())) return null;

    let permission = Notification.permission;
    if (permission === "default") permission = await Notification.requestPermission();
    if (permission !== "granted") return null;

    const swReg = await registerSW();
    if (!swReg) return null;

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

    // A assinatura realtime já exibe a notificação dentro do aplicativo.
    onMessage(messaging, () => {
      /* handled by realtime notifications */
    });
    return token;
  } catch (error) {
    console.warn("requestPushPermissionAndSaveToken error:", error);
    return null;
  }
}
