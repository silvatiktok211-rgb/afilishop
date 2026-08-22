import {
  Link,
  Outlet,
  useNavigate,
  useRouterState,
} from "@tanstack/react-router";
import { motion } from "framer-motion";
import {
  Search,
  Home,
  User as UserIcon,
  ShieldCheck,
  LogOut,
  Crown,
  MessageCircle,
  Film,
  Plus,
  Zap,
  Settings,
} from "lucide-react";
import { lazy, Suspense, useState, useEffect, type FormEvent } from "react";
import { Input } from "@/components/ui/input";
import { useAuth } from "@/hooks/useAuth";
import { useSettings } from "@/hooks/useSettings";
import { supabase } from "@/integrations/supabase/client";
import { NotificationBell } from "@/components/NotificationBell";
import { OfflineBanner } from "@/components/OfflineBanner";
import { ThemeToggle } from "@/components/ThemeToggle";
import { FabMenu } from "@/components/FabMenu";
import { ExtraSearchCreditsDialog } from "@/components/vip/ExtraSearchCreditsDialog";
import afilishopDark from "@/assets/afilishop-dark.png.asset.json";
import afilishopLight from "@/assets/afilishop-light.png.asset.json";

const PushPermissionPrompt = lazy(() =>
  import("@/components/PushPermissionPrompt").then((module) => ({
    default: module.PushPermissionPrompt,
  })),
);

export function Layout() {
  const navigate = useNavigate();
  const { user, canManageProducts, signOut } = useAuth();
  const [q, setQ] = useState("");
  const [loadPushPrompt, setLoadPushPrompt] = useState(false);
  const [extraSearchOpen, setExtraSearchOpen] = useState(false);
  // Shared cache: one request for the whole app instead of one per component.
  const { settings, refresh: refreshSettings } = useSettings();
  const path = useRouterState({ select: (s) => s.location.pathname });
  const logo = settings.site_logo;
  const whatsapp = settings.whatsapp_config as
    { number?: string; enabled?: boolean } | undefined;

  useEffect(() => {
    const channel = supabase
      .channel("site_settings_changes")
      .on(
        "postgres_changes",
        { event: "*", schema: "public", table: "site_settings" },
        () => {
          void refreshSettings();
        },
      )
      .subscribe();

    return () => {
      supabase.removeChannel(channel);
    };
  }, [refreshSettings]);

  // Keep retention metrics truthful without writing on every navigation.
  useEffect(() => {
    if (!user) return;

    const touch = () => {
      void supabase.rpc("touch_last_seen").then(({ error }) => {
        if (error) console.warn("Could not update last seen", error);
      });
    };

    touch();
    const interval = window.setInterval(touch, 5 * 60 * 1000);
    const onVisibilityChange = () => {
      if (document.visibilityState === "visible") touch();
    };
    document.addEventListener("visibilitychange", onVisibilityChange);

    return () => {
      window.clearInterval(interval);
      document.removeEventListener("visibilitychange", onVisibilityChange);
    };
  }, [user?.id]);

  // Apply custom app icon (favicon / apple-touch-icon / manifest icons) at runtime
  useEffect(() => {
    const url = settings.app_icon_url as string | undefined;
    if (!url) return;
    const selectors = [
      "link[rel='icon']",
      "link[rel='shortcut icon']",
      "link[rel='apple-touch-icon']",
      "link[rel='apple-touch-icon-precomposed']",
      "link[rel='mask-icon']",
    ];
    selectors.forEach((sel) => {
      document.querySelectorAll<HTMLLinkElement>(sel).forEach((el) => {
        el.href = url;
      });
    });
    // Ensure at least one favicon exists
    if (!document.querySelector("link[rel='icon']")) {
      const link = document.createElement("link");
      link.rel = "icon";
      link.href = url;
      document.head.appendChild(link);
    }
  }, [settings.app_icon_url]);

  const onSearch = (e: FormEvent) => {
    e.preventDefault();
    if (q.trim()) navigate({ to: "/busca", search: { q: q.trim() } });
  };

  const navItem = (
    to: string,
    Icon: typeof Home,
    label: string,
    active: boolean,
    featured = false,
  ) => (
    <Link
      key={to}
      to={to}
      className={`group relative flex flex-1 flex-col items-center justify-end gap-1 pb-2 pt-1 text-[10px] font-semibold transition-all duration-200 active:scale-95 ${active ? "text-primary" : "text-muted-foreground"}`}
    >
      <span
        className={
          featured
            ? `-mt-6 flex h-14 w-14 items-center justify-center rounded-full bg-gradient-primary text-primary-foreground shadow-pop ring-4 ring-background transition-transform duration-200 ${active ? "animate-nav-pop scale-105" : "group-hover:-translate-y-0.5"}`
            : `flex h-8 w-11 items-center justify-center rounded-full transition-all duration-200 ${active ? "bg-primary/10 animate-nav-pop" : "group-hover:bg-secondary"}`
        }
      >
        <Icon
          className={featured ? "h-7 w-7" : "h-[22px] w-[22px]"}
          strokeWidth={active || featured ? 2.45 : 1.9}
          fill={active && !featured ? "currentColor" : "none"}
        />
      </span>
      <span
        className={`${featured ? "mt-0" : ""} ${active ? "font-black" : ""}`}
      >
        {label}
      </span>
      {active && !featured && (
        <span className="absolute top-1 h-1 w-1 rounded-full bg-primary" />
      )}
    </Link>
  );

  // WhatsApp flutuante: aparece se admin configurou número + habilitou
  const waNumber = whatsapp?.number?.replace(/\D/g, "");
  const waEnabled = whatsapp?.enabled !== false && !!waNumber;
  const waHref = waEnabled
    ? `https://wa.me/${waNumber}?text=${encodeURIComponent("Olá! Vim pelo AfiliShop.")}`
    : null;

  const isVideos = path.startsWith("/videos");
  const isChatDetail = /^\/mensagens\/[^/]+/.test(path);
  const isPostar = path.startsWith("/postar");
  const hideOverlays = isVideos || isChatDetail || isPostar;
  const showExtraSearchButton = Boolean(user) && path.startsWith("/planos") && !hideOverlays;

  // Push notifications pull Firebase into the browser. Load that optional chunk
  // only after the critical interface is interactive.
  useEffect(() => {
    if (!user || hideOverlays) {
      setLoadPushPrompt(false);
      return;
    }

    const idleWindow = window as Window & {
      requestIdleCallback?: (
        callback: () => void,
        options?: { timeout: number },
      ) => number;
      cancelIdleCallback?: (handle: number) => void;
    };
    let timeoutId: number | undefined;
    let idleId: number | undefined;

    if (idleWindow.requestIdleCallback) {
      idleId = idleWindow.requestIdleCallback(() => setLoadPushPrompt(true), {
        timeout: 2500,
      });
    } else {
      timeoutId = window.setTimeout(() => setLoadPushPrompt(true), 1800);
    }

    return () => {
      if (idleId !== undefined) idleWindow.cancelIdleCallback?.(idleId);
      if (timeoutId !== undefined) window.clearTimeout(timeoutId);
    };
  }, [user?.id, hideOverlays]);

  return (
    <div
      className={`min-h-screen min-w-0 overflow-x-clip bg-background ${isVideos || isChatDetail || isPostar ? "" : "pb-20 md:pb-0"}`}
    >
      {canManageProducts && !hideOverlays && (
        <div
          className={`fixed right-5 z-40 md:right-10 ${waHref ? "bottom-60 md:bottom-44" : "bottom-44 md:bottom-28"}`}
        >
          <Link
            to="/admin"
            aria-label="Admin"
            className="flex h-12 w-12 items-center justify-center rounded-full bg-zinc-900 text-white shadow-xl shadow-black/30 transition-all hover:scale-110 active:scale-95"
          >
            <ShieldCheck className="h-5 w-5" />
          </Link>
        </div>
      )}
      {!hideOverlays && <FabMenu />}

      {showExtraSearchButton && (
        <button
          type="button"
          onClick={() => setExtraSearchOpen(true)}
          className="fixed bottom-[88px] left-1/2 z-50 flex -translate-x-1/2 items-center gap-2 rounded-full border border-orange-300/40 bg-zinc-950 px-4 py-2.5 text-xs font-bold text-white shadow-xl shadow-orange-500/25 transition hover:scale-105 active:scale-95 md:bottom-6"
          aria-label="Comprar buscas extras"
        >
          <Zap className="h-4 w-4 text-orange-400" fill="currentColor" />
          <span>Comprar extras</span>
          <span className="rounded-full bg-orange-500/20 px-2 py-0.5 text-[10px] text-orange-300">
            R$ 3/busca
          </span>
        </button>
      )}

      <ExtraSearchCreditsDialog
        open={extraSearchOpen}
        onOpenChange={setExtraSearchOpen}
      />

      {waHref && !hideOverlays && (
        <a
          href={waHref}
          target="_blank"
          rel="noopener noreferrer"
          aria-label="Falar no WhatsApp"
          className={`fixed z-50 flex h-14 w-14 items-center justify-center rounded-full bg-[#25D366] text-white shadow-xl shadow-green-500/30 transition-all hover:scale-110 active:scale-95 ${canManageProducts ? "bottom-44 right-6 md:bottom-28 md:right-10" : "bottom-24 right-6 md:bottom-10 md:right-10"}`}
        >
          <MessageCircle className="h-7 w-7" fill="currentColor" />
        </a>
      )}

      {!hideOverlays && <OfflineBanner />}
      {!hideOverlays && (
        <header className="sticky top-0 z-40 border-b border-border/70 bg-card/90 backdrop-blur supports-[backdrop-filter]:bg-card/70">
          <div className="mx-auto flex w-full max-w-6xl items-center gap-2 px-3 py-2 sm:gap-3 sm:px-4 sm:py-2.5 xl:max-w-7xl 2xl:max-w-[1600px] min-[1920px]:max-w-[1800px]">
            <Link to="/" className="flex shrink-0 items-center gap-2">
              {logo?.type === "image" ? (
                <img
                  src={logo.content}
                  alt="AfiliShop Logo"
                  decoding="async"
                  className="h-8 w-auto max-w-[130px] object-contain"
                />
              ) : logo?.type === "video" ? (
                <video
                  src={logo.content}
                  autoPlay
                  muted
                  loop
                  playsInline
                  preload="metadata"
                  className="h-8 w-auto rounded-lg"
                />
              ) : (
                <>
                  <img
                    src={afilishopLight.url}
                    alt="Afilishop"
                    decoding="async"
                    className="h-8 w-8 rounded-full object-cover dark:hidden"
                  />
                  <img
                    src={afilishopDark.url}
                    alt="Afilishop"
                    decoding="async"
                    className="hidden h-8 w-8 rounded-full object-cover dark:block"
                  />
                  <motion.span
                    initial={{
                      opacity: 0,
                      y: 30,
                      letterSpacing: "-0.1em"
                    }}
                    animate={{
                      opacity: 1,
                      y: 0,
                      letterSpacing: "-0.02em"
                    }}
                    transition={{
                      duration: 0.7,
                      ease: "easeOut"
                    }}
                    className="hidden text-lg font-display font-black tracking-tighter sm:inline dark:text-white"
                    style={{
                      textShadow: "0 0 20px rgba(255, 106, 0, 0.3)"
                    }}
                  >
                    {logo?.full_name || "Afilishop"}
                  </motion.span>
                </>
              )}
            </Link>
            <form onSubmit={onSearch} className="relative min-w-0 flex-1">
              <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
              <Input
                value={q}
                onChange={(e) => setQ(e.target.value)}
                placeholder="Buscar produtos, categorias ou usuários..."
                className="h-9 rounded-full bg-secondary pl-9 border-0 text-sm focus-visible:ring-1 focus-visible:ring-primary"
              />
            </form>
            <nav className="flex shrink-0 items-center gap-0.5 sm:gap-1">
              <ThemeToggle />
              <NotificationBell />
              {user && (
                <Link
                  to="/conta/configuracoes"
                  className="inline-flex rounded-full p-2 text-foreground hover:bg-secondary"
                  aria-label="Configurações e privacidade"
                  title="Configurações e privacidade"
                  activeProps={{ className: "bg-secondary text-primary" }}
                >
                  <Settings className="h-5 w-5" />
                </Link>
              )}
              <Link
                to="/planos"
                className="hidden rounded-full p-2 hover:bg-secondary text-yellow-500 md:inline-flex"
                aria-label="VIP"
              >
                <Crown className="h-5 w-5" />
              </Link>
              {canManageProducts && (
                <Link
                  to="/admin"
                  className="hidden rounded-full p-2 hover:bg-secondary text-primary md:inline-flex"
                  activeProps={{ className: "bg-secondary" }}
                >
                  <ShieldCheck className="h-5 w-5" />
                </Link>
              )}
              {user ? (
                <div className="hidden items-center gap-2 md:flex">
                  <Link
                    to="/conta"
                    className="rounded-full bg-secondary px-3 py-1.5 text-sm font-medium hover:bg-accent"
                  >
                    Conta
                  </Link>
                  <button
                    onClick={() => signOut()}
                    className="inline-flex items-center gap-1.5 rounded-full border border-red-100 bg-red-50 px-3 py-1.5 text-sm font-semibold text-red-600 hover:bg-red-100 transition-colors"
                  >
                    <LogOut className="h-4 w-4" /> Sair
                  </button>
                </div>
              ) : (
                <Link
                  to="/login"
                  className="hidden rounded-full bg-primary px-4 py-1.5 text-sm font-semibold text-primary-foreground hover:opacity-90 md:inline-flex"
                >
                  Entrar
                </Link>
              )}
            </nav>
          </div>
        </header>
      )}

      <main
        className={
          isVideos
            ? "min-w-0"
            : "mx-auto w-full min-w-0 max-w-6xl xl:max-w-7xl 2xl:max-w-[1600px] min-[1920px]:max-w-[1800px]"
        }
      >
        <Outlet />
      </main>

      {!hideOverlays && loadPushPrompt && (
        <Suspense fallback={null}>
          <PushPermissionPrompt />
        </Suspense>
      )}

      {!hideOverlays && (
        <nav className="fixed bottom-0 left-0 right-0 z-40 flex min-h-[72px] items-end border-t border-border/70 bg-card/95 px-1 backdrop-blur-xl pb-[env(safe-area-inset-bottom)] shadow-[0_-10px_30px_-20px_oklch(0.18_0.02_260/0.35)] md:hidden">
          {navItem("/", Home, "Início", path === "/")}
          {navItem("/videos", Film, "Vídeos", path.startsWith("/videos"))}
          {navItem("/postar", Plus, "Postar", path.startsWith("/postar"), true)}
          {navItem("/planos", Crown, "VIP", path.startsWith("/planos"))}
          {navItem(
            user ? "/conta" : "/login",
            UserIcon,
            user ? "Conta" : "Entrar",
            path.startsWith("/conta") || path === "/login",
          )}
        </nav>
      )}
    </div>
  );
}
