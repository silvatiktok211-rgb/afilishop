import { useEffect } from "react";
import { useAuth } from "@/hooks/useAuth";
import { saveFcmToken } from "@/lib/push-token.functions";

const NATIVE_SHELL_KEY = "afilishop_native_shell";

export function NativeAndroidPushBridge() {
  const { user } = useAuth();

  useEffect(() => {
    if (typeof window === "undefined") return;

    const url = new URL(window.location.href);
    const nativeShell = url.searchParams.get("native_shell") === "1";
    const token = url.searchParams.get("native_push_token");

    if (nativeShell) {
      try {
        window.localStorage.setItem(NATIVE_SHELL_KEY, "1");
      } catch {}
    }

    if (!nativeShell && !token) return;

    const cleanUrl = () => {
      url.searchParams.delete("native_shell");
      url.searchParams.delete("native_push_token");
      window.history.replaceState({}, "", `${url.pathname}${url.search}${url.hash}`);
    };

    if (!token) {
      cleanUrl();
      return;
    }

    // Mantém o token na URL somente enquanto não houver usuário autenticado.
    // Assim, após login, o mesmo componente consegue associar o dispositivo à conta.
    if (!user?.id) return;

    let cancelled = false;
    void saveFcmToken({ data: { token, platform: "android" } })
      .then(() => {
        if (cancelled) return;
        try {
          window.localStorage.setItem(`afilishop_native_fcm_${user.id}`, token);
        } catch {}
        cleanUrl();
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
