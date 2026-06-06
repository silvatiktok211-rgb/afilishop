import { useEffect, useState } from "react";
import { BellRing, X } from "lucide-react";
import { Button } from "@/components/ui/button";
import { useAuth } from "@/hooks/useAuth";
import { FCM_SW_SCOPE, requestPushPermissionAndSaveToken } from "@/lib/push-notifications";
import { toast } from "sonner";

const DISMISS_KEY = "afilishop_push_prompt_dismissed_at";
const DISMISS_DAYS = 3;

export function PushPermissionPrompt() {
  const { user } = useAuth();
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!user) return;
    if (typeof window === "undefined" || !("Notification" in window)) return;
    if (Notification.permission === "granted") {
      const key = `afilishop_push_resync_${user.id}`;
      if (sessionStorage.getItem(key)) return;
      sessionStorage.setItem(key, "1");
      requestPushPermissionAndSaveToken(user.id).catch((e) => console.warn("[fcm] resync failed", e));
      return;
    }
    if (Notification.permission !== "default") return;
    try {
      const dismissed = Number(localStorage.getItem(DISMISS_KEY) || 0);
      if (dismissed && Date.now() - dismissed < DISMISS_DAYS * 86400_000) return;
    } catch {}
    const t = setTimeout(() => setOpen(true), 1200);
    return () => clearTimeout(t);
  }, [user]);

  if (!open || !user) return null;

  const allow = async () => {
    setBusy(true);
    const token = await requestPushPermissionAndSaveToken(user.id);
    setBusy(false);
    setOpen(false);
    if (token) {
      toast.success("Notificações ativadas! Enviando teste…");
      try {
        const reg = await navigator.serviceWorker.getRegistration(FCM_SW_SCOPE);
        await reg?.showNotification("Afilishop", {
          body: "Tudo certo! Você receberá notificações de promoções e novidades.",
          icon: "/icons/icon-192x192.png",
          badge: "/icons/icon-96x96.png",
          tag: "afilishop-welcome",
        });
      } catch {}
    } else if (Notification.permission === "denied") {
      toast.error("Permissão negada nas configurações do navegador.");
    }
  };

  const later = () => {
    try { localStorage.setItem(DISMISS_KEY, String(Date.now())); } catch {}
    setOpen(false);
  };

  return (
    <div className="fixed inset-x-0 bottom-20 z-50 mx-auto max-w-md px-4 md:bottom-6">
      <div className="rounded-2xl border border-primary/30 bg-card p-4 shadow-2xl">
        <div className="flex items-start gap-3">
          <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-[#F37335] text-white">
            <BellRing className="h-5 w-5" />
          </div>
          <div className="flex-1 min-w-0">
            <p className="text-sm font-bold">Deseja permitir notificações?</p>
            <p className="text-xs text-muted-foreground">
              Receba alertas de promoções, novos produtos e quedas de preço.
            </p>
          </div>
          <button onClick={later} className="text-muted-foreground hover:text-foreground">
            <X className="h-4 w-4" />
          </button>
        </div>
        <div className="mt-3 flex gap-2">
          <Button variant="outline" size="sm" className="flex-1 rounded-full" onClick={later}>
            Agora não
          </Button>
          <Button size="sm" className="flex-1 rounded-full bg-[#F37335] hover:bg-[#F37335]/90" disabled={busy} onClick={allow}>
            {busy ? "Ativando…" : "Sim, permitir"}
          </Button>
        </div>
      </div>
    </div>
  );
}
