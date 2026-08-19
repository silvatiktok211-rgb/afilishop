import { useEffect } from "react";
import { useAuth } from "@/hooks/useAuth";
import { saveFcmToken } from "@/lib/push-token.functions";

const NATIVE_SHELL_KEY = "afilishop_native_shell";
const PENDING_NATIVE_TOKEN_KEY = "afilishop_pending_native_fcm";

export function NativeAndroidPushBridge() {
  const { user } = useAuth();

  useEffect(() => {
    if (typeof window === "undefined") return;

    const url = new URL(window.location.href);
    const nativeShell = url.searchParams.get("native_shell") === "1";
    const tokenFromUrl = url.searchParams.get("native_push_token");

    try {
      if (nativeShell) window.localStorage.setItem(NATIVE_SHELL_KEY, "1");
      if (tokenFromUrl) window.localStorage.setItem(PENDING_NATIVE_TOKEN_KEY, tokenFromUrl);
    } catch {}

    if (nativeShell || tokenFromUrl) {
      url.searchParams.delete("native_shell");
      url.searchParams.delete("native_push_token");
      window.history.replaceState({}, "", `${url.pathname}${url.search}${url.hash}`);
    }

    if (!user?.id) return;

    let token: string | null = tokenFromUrl;
    try {
      token = token || window.localStorage.getItem(PENDING_NATIVE_TOKEN_KEY);
    } catch {}
    if (!token) return;

    let cancelled = false;
    void saveFcmToken({ data: { token, platform: "android" } })
      .then(() => {
        if (cancelled) return;
        try {
          window.localStorage.setItem(`afilishop_native_fcm_${user.id}`, token!);
          window.localStorage.removeItem(PENDING_NATIVE_TOKEN_KEY);
        } catch {}
      })
      .catch((error) => {
        console.warn("Native Android push token registration failed:", error);
      });

    return () => {
      cancelled = true;
    };
  }, [user?.id]);

  return null;
}
