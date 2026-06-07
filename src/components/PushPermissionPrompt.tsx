import { useEffect, useState } from "react";
import { BellRing, X, Sparkles, ShieldCheck, Zap } from "lucide-react";
import { Button } from "@/components/ui/button";
import { useAuth } from "@/hooks/useAuth";
import { requestPushPermissionAndSaveToken } from "@/lib/push-notifications";
import { sendTestPushToSelf } from "@/lib/push-token.functions";
import { toast } from "sonner";

const DISMISS_KEY = "afilishop_push_prompt_dismissed_at";
const DISMISS_DAYS = 3;

export function PushPermissionPrompt() {
  const { user } = useAuth();
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [mounted, setMounted] = useState(false);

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
    const t = setTimeout(() => {
      setOpen(true);
      requestAnimationFrame(() => setMounted(true));
    }, 1200);
    return () => clearTimeout(t);
  }, [user]);

  if (!open || !user) return null;

  const close = () => {
    setMounted(false);
    setTimeout(() => setOpen(false), 220);
  };

  const allow = async () => {
    setBusy(true);
    const token = await requestPushPermissionAndSaveToken(user.id);
    if (!token) {
      setBusy(false);
      if (Notification.permission === "denied") {
        toast.error("Permissão negada", {
          description: "Libere notificações nas configurações do navegador.",
        });
      }
      return;
    }
    // Confirma com um push REAL via FCM (chega no Android mesmo com o app fechado).
    try {
      const res = await sendTestPushToSelf({ data: undefined as any });
      if ((res as any)?.skipped) {
        toast.success("Notificações ativadas!", {
          description: "Você receberá novidades e ofertas em breve.",
        });
      } else if ((res as any)?.sent > 0) {
        toast.success("Notificações ativadas!", {
          description: "Enviamos um aviso de teste — confira sua barra de notificações.",
        });
      } else {
        toast.success("Notificações ativadas!");
      }
    } catch (e: any) {
      toast.success("Notificações ativadas!", {
        description: "Você receberá novidades em breve.",
      });
      console.warn("[push] self test failed", e);
    }
    setBusy(false);
    close();
  };

  const later = () => {
    try { localStorage.setItem(DISMISS_KEY, String(Date.now())); } catch {}
    close();
  };

  return (
    <>
      {/* Backdrop */}
      <div
        onClick={later}
        className={`fixed inset-0 z-[60] bg-black/40 backdrop-blur-sm transition-opacity duration-300 ${mounted ? "opacity-100" : "opacity-0"}`}
        aria-hidden
      />
      {/* Card */}
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="push-prompt-title"
        className={`fixed inset-x-0 bottom-4 z-[61] mx-auto max-w-sm px-4 md:bottom-8 md:left-auto md:right-8 md:mx-0 md:max-w-[380px] transition-all duration-300 ease-out ${
          mounted ? "translate-y-0 opacity-100" : "translate-y-8 opacity-0"
        }`}
      >
        <div className="relative overflow-hidden rounded-3xl border border-white/10 bg-card shadow-[0_20px_60px_-15px_rgba(243,115,53,0.45)]">
          {/* Glow header */}
          <div className="relative h-24 bg-gradient-to-br from-[#F37335] via-[#FF5E3A] to-[#FDC830]">
            <div className="absolute -right-6 -top-6 h-32 w-32 rounded-full bg-white/20 blur-2xl" />
            <div className="absolute -left-4 bottom-0 h-20 w-20 rounded-full bg-white/15 blur-xl" />
            <button
              onClick={later}
              className="absolute right-3 top-3 flex h-8 w-8 items-center justify-center rounded-full bg-black/20 text-white backdrop-blur transition-colors hover:bg-black/30"
              aria-label="Fechar"
            >
              <X className="h-4 w-4" />
            </button>
            <div className="absolute -bottom-7 left-5 flex h-14 w-14 items-center justify-center rounded-2xl bg-card shadow-lg ring-4 ring-card">
              <div className="flex h-full w-full items-center justify-center rounded-2xl bg-gradient-to-br from-[#F37335] to-[#FF5E3A] text-white">
                <BellRing className="h-7 w-7" strokeWidth={2.4} />
              </div>
            </div>
          </div>

          {/* Body */}
          <div className="px-5 pb-5 pt-10">
            <h2 id="push-prompt-title" className="text-lg font-display font-bold tracking-tight">
              Ative as notificações
            </h2>
            <p className="mt-1 text-sm text-muted-foreground">
              Receba ofertas relâmpago, quedas de preço e novidades — direto na tela do seu celular.
            </p>

            <ul className="mt-4 space-y-2.5">
              <li className="flex items-start gap-2.5 text-xs">
                <span className="mt-0.5 flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-[#F37335]/10 text-[#F37335]">
                  <Zap className="h-3.5 w-3.5" />
                </span>
                <span className="text-foreground/80">
                  <strong className="font-semibold text-foreground">Ofertas em primeira mão</strong> antes de todo mundo.
                </span>
              </li>
              <li className="flex items-start gap-2.5 text-xs">
                <span className="mt-0.5 flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-[#F37335]/10 text-[#F37335]">
                  <Sparkles className="h-3.5 w-3.5" />
                </span>
                <span className="text-foreground/80">
                  <strong className="font-semibold text-foreground">Quedas de preço</strong> nos produtos que você ama.
                </span>
              </li>
              <li className="flex items-start gap-2.5 text-xs">
                <span className="mt-0.5 flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-[#F37335]/10 text-[#F37335]">
                  <ShieldCheck className="h-3.5 w-3.5" />
                </span>
                <span className="text-foreground/80">
                  <strong className="font-semibold text-foreground">Sem spam.</strong> Você pode desativar quando quiser.
                </span>
              </li>
            </ul>

            <div className="mt-5 flex gap-2">
              <Button
                variant="ghost"
                size="sm"
                className="flex-1 rounded-full text-muted-foreground hover:bg-muted"
                onClick={later}
                disabled={busy}
              >
                Agora não
              </Button>
              <Button
                size="sm"
                className="flex-[1.4] rounded-full bg-gradient-to-r from-[#F37335] to-[#FF5E3A] font-semibold text-white shadow-lg shadow-[#F37335]/30 hover:opacity-95 hover:shadow-[#F37335]/40"
                disabled={busy}
                onClick={allow}
              >
                {busy ? (
                  <span className="flex items-center gap-2">
                    <span className="h-3.5 w-3.5 animate-spin rounded-full border-2 border-white/40 border-t-white" />
                    Ativando…
                  </span>
                ) : (
                  "Sim, permitir"
                )}
              </Button>
            </div>
          </div>
        </div>
      </div>
    </>
  );
}
