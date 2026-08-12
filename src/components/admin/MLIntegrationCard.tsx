import { useEffect, useState, useCallback } from "react";
import { useServerFn } from "@tanstack/react-start";
import { Loader2, RefreshCw, Plug, CheckCircle2, AlertTriangle, XCircle, Clock } from "lucide-react";
import { Button } from "@/components/ui/button";
import { toast } from "sonner";
import {
  mlGetStatus,
  mlExchangeCode,
  mlRefreshNow,
  mlDisconnect,
} from "@/lib/server-functions";
import { buildMLAuthUrl, takeOAuthState, takeVerifier } from "@/lib/ml-pkce";

type Status = "loading" | "disconnected" | "authenticating" | "connected" | "expiring" | "expired" | "error";

export function MLIntegrationCard() {
  const getStatus = useServerFn(mlGetStatus);
  const exchange = useServerFn(mlExchangeCode);
  const refreshNow = useServerFn(mlRefreshNow);
  const disconnect = useServerFn(mlDisconnect);

  const [status, setStatus] = useState<Status>("loading");
  const [info, setInfo] = useState<any>(null);
  const [busy, setBusy] = useState(false);

  const load = useCallback(async () => {
    try {
      const r = await getStatus();
      setInfo(r);
      setStatus(r.status as Status);
    } catch (e: any) {
      toast.error(e.message);
      setStatus("error");
    }
  }, [getStatus]);

  // Detect ?code= on mount and auto-exchange. O state vincula o callback
  // à sessão que iniciou o PKCE e evita aceitar respostas OAuth injetadas.
  useEffect(() => {
    const url = new URL(window.location.href);
    const code = url.searchParams.get("code");
    const returnedState = url.searchParams.get("state");
    const verifier = code ? takeVerifier() : null;
    const expectedState = code ? takeOAuthState() : null;
    const validCallback = Boolean(code && verifier && returnedState && expectedState === returnedState);

    if (validCallback && code && verifier) {
      setStatus("authenticating");
      (async () => {
        try {
          const res = await exchange({ data: { code, code_verifier: verifier } });
          if (res.ok) {
            toast.success(`✅ Conectado${res.nickname ? ` como ${res.nickname}` : ""}!`);
          } else {
            toast.error(res.error || "Falha ao autenticar");
          }
        } catch (e: any) {
          toast.error(e.message);
        } finally {
          // clean URL
          url.searchParams.delete("code");
          url.searchParams.delete("state");
          window.history.replaceState({}, "", url.toString());
          load();
        }
      })();
    } else {
      if (code) {
        toast.error("Retorno OAuth inválido ou expirado. Inicie a conexão novamente.");
        url.searchParams.delete("code");
        url.searchParams.delete("state");
        window.history.replaceState({}, "", url.toString());
      }
      load();
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const handleConnect = async () => {
    if (!info?.client_id || !info?.redirect_uri) {
      toast.error("Configuração ML ausente no servidor");
      return;
    }
    setBusy(true);
    try {
      const url = await buildMLAuthUrl(info.client_id, info.redirect_uri);
      window.location.href = url;
    } catch (e: any) {
      toast.error(e.message);
      setBusy(false);
    }
  };

  const handleRefresh = async () => {
    setBusy(true);
    try {
      const r = await refreshNow();
      if (r.ok) toast.success("Token renovado");
      else toast.error(r.error || "Falha ao renovar");
      load();
    } catch (e: any) {
      toast.error(e.message);
    } finally {
      setBusy(false);
    }
  };

  const handleDisconnect = async () => {
    if (!confirm("Desconectar do Mercado Livre?")) return;
    setBusy(true);
    try {
      await disconnect();
      toast.success("Desconectado");
      load();
    } catch (e: any) {
      toast.error(e.message);
    } finally {
      setBusy(false);
    }
  };

  // Visual variants
  const variants: Record<Status, { bg: string; border: string; text: string; icon: any; title: string; subtitle: string }> = {
    loading: {
      bg: "bg-muted/40", border: "border-border", text: "text-foreground",
      icon: Loader2, title: "Carregando...", subtitle: "",
    },
    disconnected: {
      bg: "bg-red-50 dark:bg-red-950/30", border: "border-red-200 dark:border-red-900", text: "text-red-700 dark:text-red-300",
      icon: Plug, title: "Desconectado", subtitle: "Clique para conectar sua conta do Mercado Livre",
    },
    authenticating: {
      bg: "bg-yellow-50 dark:bg-yellow-950/30", border: "border-yellow-200 dark:border-yellow-900", text: "text-yellow-700 dark:text-yellow-300",
      icon: Loader2, title: "Autenticando...", subtitle: "Trocando código por token",
    },
    connected: {
      bg: "bg-green-50 dark:bg-green-950/30", border: "border-green-200 dark:border-green-900", text: "text-green-700 dark:text-green-300",
      icon: CheckCircle2, title: "Conectado com sucesso ✅", subtitle: "",
    },
    expiring: {
      bg: "bg-blue-50 dark:bg-blue-950/30", border: "border-blue-200 dark:border-blue-900", text: "text-blue-700 dark:text-blue-300",
      icon: Clock, title: "Token expirando em breve", subtitle: "Renovando automaticamente",
    },
    expired: {
      bg: "bg-red-50 dark:bg-red-950/30", border: "border-red-200 dark:border-red-900", text: "text-red-700 dark:text-red-300",
      icon: AlertTriangle, title: "Sessão expirada", subtitle: "Reconexão necessária",
    },
    error: {
      bg: "bg-red-50 dark:bg-red-950/30", border: "border-red-200 dark:border-red-900", text: "text-red-700 dark:text-red-300",
      icon: XCircle, title: "Erro na integração", subtitle: info?.last_error || "Tente reconectar",
    },
  };

  const v = variants[status];
  const Icon = v.icon;
  const spinning = status === "loading" || status === "authenticating";

  return (
    <div className={`rounded-2xl border-2 ${v.border} ${v.bg} p-6 space-y-4`}>
      <div className="flex items-start gap-4">
        <div className={`shrink-0 ${v.text}`}>
          <Icon className={`h-10 w-10 ${spinning ? "animate-spin" : ""}`} />
        </div>
        <div className="flex-1 min-w-0">
          <h3 className={`font-display font-black text-lg ${v.text}`}>{v.title}</h3>
          {v.subtitle && <p className={`text-sm mt-0.5 ${v.text} opacity-90`}>{v.subtitle}</p>}
          {status === "connected" && info?.connected_at && (
            <p className="text-xs mt-2 text-muted-foreground">
              {info.nickname && <>Conta: <span className="font-bold">{info.nickname}</span> · </>}
              Última atualização: {new Date(info.connected_at).toLocaleString("pt-BR")}
            </p>
          )}
          {(status === "connected" || status === "expiring") && info?.expires_at && (
            <p className="text-xs mt-1 text-muted-foreground">
              Token expira em: {new Date(info.expires_at).toLocaleString("pt-BR")}
            </p>
          )}
        </div>
      </div>

      <div className="flex flex-wrap gap-2">
        {(status === "disconnected" || status === "expired" || status === "error") && (
          <Button
            onClick={handleConnect}
            disabled={busy}
            className="rounded-full bg-[hsl(var(--primary))] text-primary-foreground"
          >
            {busy && <Loader2 className="h-4 w-4 mr-2 animate-spin" />}
            <Plug className="h-4 w-4 mr-2" />
            {status === "disconnected" ? "Conectar com Mercado Livre" : "Reconectar"}
          </Button>
        )}
        {(status === "connected" || status === "expiring") && (
          <>
            <Button onClick={handleRefresh} disabled={busy} variant="outline" className="rounded-full">
              {busy ? <Loader2 className="h-4 w-4 mr-2 animate-spin" /> : <RefreshCw className="h-4 w-4 mr-2" />}
              Renovar agora
            </Button>
            <Button onClick={handleDisconnect} disabled={busy} variant="ghost" className="rounded-full text-red-600 hover:text-red-700">
              Desconectar
            </Button>
          </>
        )}
      </div>
    </div>
  );
}
