import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { motion, AnimatePresence } from "framer-motion";
import { useState, type FormEvent, useEffect, useRef } from "react";
import { Loader2, AlertCircle, Mail, Lock, Eye, EyeOff } from "lucide-react";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { z } from "zod";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { useLoginConfig } from "@/hooks/useVisualConfig";

function safeNext(value: unknown): string | undefined {
  if (typeof value !== "string") return undefined;
  // only same-origin relative paths
  if (!value.startsWith("/") || value.startsWith("//")) return undefined;
  return value;
}

const MOBILE_OAUTH_STORAGE_KEY = "afilishop_mobile_oauth_v1";
const MOBILE_OAUTH_STATE_PATTERN = /^[A-Za-z0-9_-]{32,128}$/;
const MOBILE_APP_PACKAGES = new Set(["com.afilishop.app", "com.afilishop.app.debug"]);

type LoginSearch = {
  next?: string;
  mobile_oauth?: "google";
  oauth_state?: string;
  app_package?: string;
};

export const Route = createFileRoute("/login")({
  validateSearch: (s: Record<string, unknown>): LoginSearch => {
    const next = safeNext(s.next);
    const oauthState = typeof s.oauth_state === "string" ? s.oauth_state : undefined;
    const appPackage = typeof s.app_package === "string" ? s.app_package : undefined;
    const validMobileRequest =
      s.mobile_oauth === "google" &&
      !!oauthState &&
      MOBILE_OAUTH_STATE_PATTERN.test(oauthState) &&
      !!appPackage &&
      MOBILE_APP_PACKAGES.has(appPackage);

    return {
      ...(next ? { next } : {}),
      ...(validMobileRequest
        ? {
            mobile_oauth: "google" as const,
            oauth_state: oauthState,
            app_package: appPackage,
          }
        : {}),
    };
  },
  head: () => {
    const url = typeof window !== "undefined" ? `${window.location.origin}/login` : "/login";
    const title = "Entrar — AfiliShop";
    const desc = "Acesse sua conta AfiliShop para salvar favoritos, acompanhar ofertas, publicar vídeos e gerenciar seus links de afiliado.";
    return {
      meta: [
        { title },
        { name: "description", content: desc },
        { property: "og:title", content: title },
        { property: "og:description", content: desc },
        { property: "og:type", content: "website" },
        { property: "og:url", content: url },
        { name: "twitter:title", content: title },
        { name: "twitter:description", content: desc },
      ],
      links: [{ rel: "canonical", href: url }],
    };
  },

  component: LoginPage,
});

const schema = z.object({
  email: z.string().trim().email("Email inválido").max(255),
  password: z.string().min(6, "Mínimo 6 caracteres").max(72),
});

function LoginPage() {
  const navigate = useNavigate();
  const { next, mobile_oauth, oauth_state, app_package } = Route.useSearch();
  const { config } = useLoginConfig();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [showPwd, setShowPwd] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const mobileOAuthStarted = useRef(false);

  const { user, profile, session, loading: authLoading, getDashboardRoute } = useAuth() as any;
  const isMobileOAuth =
    mobile_oauth === "google" &&
    !!oauth_state &&
    !!app_package &&
    MOBILE_OAUTH_STATE_PATTERN.test(oauth_state) &&
    MOBILE_APP_PACKAGES.has(app_package);

  useEffect(() => {
    if (!isMobileOAuth && !authLoading && user && profile) {
      if (next) {
        window.location.href = next;
        return;
      }
      navigate({ to: getDashboardRoute() });
    }
  }, [user, profile, authLoading, getDashboardRoute, navigate, next, isMobileOAuth]);

  // O APK usa exatamente o mesmo login do site. A página guarda apenas o
  // estado do retorno Android; o Supabase autentica e o cliente do site
  // restaura a sessão antes de enviá-la de volta ao aplicativo.
  useEffect(() => {
    if (!isMobileOAuth || authLoading || mobileOAuthStarted.current) return;
    if (!oauth_state || !app_package) return;

    mobileOAuthStarted.current = true;
    setError(null);
    setLoading(true);

    const mobileRequest = {
      state: oauth_state,
      appPackage: app_package,
      createdAt: Date.now(),
    };

    const returnToAndroid = (activeSession: NonNullable<typeof session>) => {
      const callback = new URL("/mobile-oauth-callback.html", window.location.origin);
      callback.searchParams.set("oauth_state", oauth_state);
      callback.searchParams.set("app_package", app_package);

      const tokens = new URLSearchParams();
      tokens.set("access_token", activeSession.access_token);
      if (activeSession.refresh_token) tokens.set("refresh_token", activeSession.refresh_token);
      tokens.set("token_type", activeSession.token_type || "bearer");
      if (activeSession.expires_in) tokens.set("expires_in", String(activeSession.expires_in));
      callback.hash = tokens.toString();

      window.localStorage.removeItem(MOBILE_OAUTH_STORAGE_KEY);
      window.location.replace(callback.toString());
    };

    try {
      window.localStorage.setItem(MOBILE_OAUTH_STORAGE_KEY, JSON.stringify(mobileRequest));
    } catch {
      setError("O navegador bloqueou o retorno seguro ao aplicativo. Libere cookies e tente novamente.");
      setLoading(false);
      return;
    }

    if (session?.access_token) {
      returnToAndroid(session);
      return;
    }

    const startGoogle = async () => {
      const redirectTo = new URL("/", window.location.origin);
      redirectTo.searchParams.set("mobile_oauth", "complete");

      const result = await supabase.auth.signInWithOAuth({ provider: "google", options: {
        redirectTo: redirectTo.toString(), queryParams: { prompt: "select_account" },
      } });
      if (result.error) throw result.error;
      if (result.data.url) { window.location.assign(result.data.url); return; }

      // Em navegadores incorporados a biblioteca pode concluir sem navegação.
      // Nesse caso ela já chamou supabase.auth.setSession; devolva a sessão real.
      const {
        data: { session: completedSession },
      } = await supabase.auth.getSession();
      if (!completedSession?.access_token) {
        throw new Error("O Supabase não devolveu uma sessão válida.");
      }
      returnToAndroid(completedSession);
    };

    void startGoogle().catch((err: any) => {
      window.localStorage.removeItem(MOBILE_OAUTH_STORAGE_KEY);
      setError(err?.message || "Não foi possível concluir o login com Google.");
      setLoading(false);
    });
  }, [
    app_package,
    authLoading,
    isMobileOAuth,
    oauth_state,
    session?.access_token,
    session?.refresh_token,
    session?.token_type,
    session?.expires_in,
  ]);

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    const parsed = schema.safeParse({ email, password });
    if (!parsed.success) {
      toast.error(parsed.error.issues[0].message);
      return;
    }
    setLoading(true);
    try {
      const { error: authErr } = await supabase.auth.signInWithPassword(parsed.data);
      if (authErr) throw authErr;
      toast.success("Bem-vindo de volta!");
    } catch (err: any) {
      setError(err.message || "Credenciais inválidas");
      setLoading(false);
    }
  };

  const oauth = async (provider: "google" | "facebook") => {
    setError(null);
    setLoading(true);
    try {
      let redirectTo = next
        ? new URL(next, window.location.origin).toString()
        : `${window.location.origin}/`;

      if (provider === "google" && isMobileOAuth && oauth_state && app_package) {
        window.localStorage.setItem(
          MOBILE_OAUTH_STORAGE_KEY,
          JSON.stringify({
            state: oauth_state,
            appPackage: app_package,
            createdAt: Date.now(),
          }),
        );
        const mobileReturn = new URL("/", window.location.origin);
        mobileReturn.searchParams.set("mobile_oauth", "complete");
        redirectTo = mobileReturn.toString();
      }

      if (provider === "google") {
        const result = await supabase.auth.signInWithOAuth({ provider: "google", options: {
          redirectTo, queryParams: { prompt: "select_account" },
        } });
        if (result.error) throw result.error;
        if (result.data.url) window.location.assign(result.data.url);
        return;
      }

      const { data, error: oauthError } = await supabase.auth.signInWithOAuth({
        provider: "facebook",
        options: { redirectTo },
      });

      if (oauthError) throw oauthError;
      if (!data.url) {
        throw new Error("Não foi possível abrir a autenticação. Tente novamente.");
      }
      window.location.assign(data.url);
    } catch (err: any) {
      setError(err?.message || `Erro ao entrar com ${provider}`);
      setLoading(false);
    }
  };

  const isFullBg = config.mode === "full" && !!config.background_url;

  const containerClass = isFullBg
    ? "relative min-h-screen w-full bg-cover bg-center"
    : "relative min-h-screen w-full bg-gradient-to-b from-orange-50 via-white to-white";

  const cardClass = isFullBg
    ? "backdrop-blur-xl bg-white/85 dark:bg-black/60 shadow-2xl border border-white/40 rounded-3xl p-7"
    : "bg-transparent p-2";

  return (
    <div
      className={containerClass}
      style={isFullBg ? { backgroundImage: `url(${config.background_url})` } : undefined}
    >
      {isFullBg && <div className="absolute inset-0 bg-black/20" />}

      <div className="relative mx-auto flex min-h-screen max-w-md flex-col justify-center px-5 py-10">
        {!isFullBg && (
          <motion.div
            initial={{ scale: 0.85, opacity: 0 }}
            animate={{ scale: 1, opacity: 1 }}
            className="mb-10 flex flex-col items-center"
          >
            <div className="flex h-16 w-16 items-center justify-center rounded-3xl bg-primary text-primary-foreground shadow-xl shadow-primary/30 mb-3 text-xl font-black">
              A
            </div>
          </motion.div>
        )}

        <div className={cardClass}>
          <div className="mb-7">
            <h1 className="text-3xl font-bold tracking-tight">Bem-vindo 👋</h1>
            <p className="mt-1.5 text-sm text-muted-foreground">Faça login para continuar</p>
          </div>

          <AnimatePresence>
            {error && (
              <motion.div initial={{ opacity: 0, y: -8 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0 }} className="mb-4">
                <Alert variant="destructive" className="rounded-xl">
                  <AlertCircle className="h-4 w-4" />
                  <AlertTitle>Erro ao entrar</AlertTitle>
                  <AlertDescription className="text-xs">{error}</AlertDescription>
                </Alert>
              </motion.div>
            )}
          </AnimatePresence>

          <form onSubmit={onSubmit} className="space-y-4">
            <div className="relative">
              <Mail className="absolute left-4 top-1/2 -translate-y-1/2 h-5 w-5 text-muted-foreground" />
              <Input
                type="email"
                placeholder="Email ou telefone"
                className="rounded-2xl h-14 pl-12 text-base bg-background/80 border-border"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                required
              />
            </div>
            <div className="relative">
              <Lock className="absolute left-4 top-1/2 -translate-y-1/2 h-5 w-5 text-muted-foreground" />
              <Input
                type={showPwd ? "text" : "password"}
                placeholder="Senha"
                className="rounded-2xl h-14 pl-12 pr-12 text-base bg-background/80 border-border"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                required
              />
              <button
                type="button"
                onClick={() => setShowPwd((s) => !s)}
                className="absolute right-4 top-1/2 -translate-y-1/2 text-muted-foreground"
                aria-label="Mostrar senha"
              >
                {showPwd ? <EyeOff className="h-5 w-5" /> : <Eye className="h-5 w-5" />}
              </button>
            </div>

            <div className="flex justify-end">
              <Link to="/recuperar-senha" className="text-sm font-semibold text-primary hover:underline">
                Esqueceu sua senha?
              </Link>
            </div>

            <Button
              type="submit"
              disabled={loading}
              className="w-full rounded-2xl h-14 font-bold text-base bg-primary hover:bg-primary/90 shadow-lg shadow-primary/30 transition-all active:scale-[0.98]"
            >
              {loading ? <Loader2 className="h-5 w-5 animate-spin" /> : "Entrar"}
            </Button>
          </form>

          <div className="my-6 flex items-center gap-3">
            <div className="h-px flex-1 bg-border" />
            <span className="text-xs text-muted-foreground">ou continue com</span>
            <div className="h-px flex-1 bg-border" />
          </div>

          <div className="space-y-3">
            <button
              type="button"
              onClick={() => oauth("google")}
              disabled={loading}
              className="w-full flex items-center justify-center gap-3 h-14 rounded-2xl border border-border bg-background/90 font-semibold hover:bg-secondary/50 transition-all"
            >
              <svg viewBox="0 0 24 24" className="h-5 w-5">
                <path d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z" fill="#4285F4" />
                <path d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z" fill="#34A853" />
                <path d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.07H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.93l3.66-2.84z" fill="#FBBC05" />
                <path d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.07l3.66 2.84c.87-2.6 3.3-4.53 6.16-4.53z" fill="#EA4335" />
              </svg>
              Google
            </button>
            <button
              type="button"
              onClick={() => oauth("facebook")}
              disabled={loading}
              className="w-full flex items-center justify-center gap-3 h-14 rounded-2xl border border-border bg-background/90 font-semibold hover:bg-secondary/50 transition-all"
            >
              <svg viewBox="0 0 24 24" className="h-5 w-5">
                <path d="M24 12c0-6.63-5.37-12-12-12S0 5.37 0 12c0 5.99 4.39 10.95 10.13 11.85V15.47H7.08V12h3.05V9.36c0-3.01 1.79-4.67 4.53-4.67 1.31 0 2.69.23 2.69.23v2.96H15.83c-1.49 0-1.96.93-1.96 1.87V12h3.33l-.53 3.47h-2.8v8.38C19.61 22.95 24 17.99 24 12z" fill="#1877F2" />
              </svg>
              Facebook
            </button>
          </div>

          <p className="mt-7 text-center text-sm text-muted-foreground">
            Ainda não tem conta?{" "}
            <Link to="/cadastro" className="font-bold text-primary hover:underline">
              Criar conta
            </Link>
          </p>
        </div>
      </div>
    </div>
  );
}
