import { initializeApp, getApps, getApp } from "firebase/app";
import { getMessaging, getToken, onMessage, isSupported } from "firebase/messaging";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { firebaseConfig, VAPID_PUBLIC_KEY } from "./firebase-config";

function getFirebaseApp() {
  return getApps().length ? getApp() : initializeApp(firebaseConfig);
}

async function registerSW(): Promise<ServiceWorkerRegistration | null> {
  if (!("serviceWorker" in navigator)) return null;
  try {
    const existing = await navigator.serviceWorker.getRegistration("/firebase-messaging-sw.js");
    if (existing) return existing;
    return await navigator.serviceWorker.register("/firebase-messaging-sw.js");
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

    const { error: updErr, data: updData } = await supabase
      .from("profiles")
      .update({ fcm_token: token })
      .eq("id", userId)
      .select("id");
    if (updErr) {
      console.error("[fcm] failed to save token to profile:", updErr);
      toast.error("Token gerado mas não foi salvo. Verifique permissões.");
    } else if (!updData || updData.length === 0) {
      console.warn("[fcm] token update returned 0 rows (RLS blocked update)");
      toast.error("Token gerado mas bloqueado pelo banco (RLS).");
    } else {
      console.log("[fcm] token saved to profile:", userId);
    }

    // Foreground messages
    onMessage(messaging, (payload) => {
      const title = payload.notification?.title || "Afilishop";
      const body = payload.notification?.body || "";
      toast(title, { description: body });
    });

    return token;
  } catch (e) {
    console.warn("requestPushPermissionAndSaveToken error:", e);
    return null;
  }
}
