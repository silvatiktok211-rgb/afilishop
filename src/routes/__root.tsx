import { Outlet, Link, createRootRoute, HeadContent, Scripts } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { AuthProvider } from "@/hooks/useAuth";
import { Toaster } from "@/components/ui/sonner";
import { SplashScreen } from "@/components/SplashScreen";

function makeQueryClient() {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 1000 * 60 * 5,
        gcTime: 1000 * 60 * 30,
        retry: 1,
        refetchOnWindowFocus: false,
        refetchOnReconnect: true,
      },
    },
  });
}


import appCss from "../styles.css?url";

function NotFoundComponent() {
  return (
    <div className="flex min-h-screen items-center justify-center bg-background px-4">
      <div className="max-w-md text-center">
        <h1 className="text-7xl font-display font-bold text-foreground">404</h1>
        <h2 className="mt-4 text-xl font-semibold text-foreground">Página não encontrada</h2>
        <p className="mt-2 text-sm text-muted-foreground">
          A página que você procura não existe ou foi movida.
        </p>
        <div className="mt-6">
          <Link
            to="/"
            className="inline-flex items-center justify-center rounded-full bg-primary px-5 py-2.5 text-sm font-semibold text-primary-foreground transition-opacity hover:opacity-90"
          >
            Ir para o início
          </Link>
        </div>
      </div>
    </div>
  );
}

export const Route = createRootRoute({
  head: () => ({
    meta: [
      { charSet: "utf-8" },
      { name: "viewport", content: "width=device-width, initial-scale=1, viewport-fit=cover" },
      { name: "theme-color", content: "#f37335" },
      { title: "AfiliShop" },
      { name: "description", content: "Descubra produtos selecionados com os melhores preços e ofertas." },
      { property: "og:title", content: "AfiliShop" },
      { property: "og:description", content: "Descubra produtos selecionados com os melhores preços e ofertas." },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
      { name: "application-name", content: "Afilishop" },
      { name: "apple-mobile-web-app-capable", content: "yes" },
      { name: "apple-mobile-web-app-status-bar-style", content: "black-translucent" },
      { name: "apple-mobile-web-app-title", content: "Afilishop" },
      { name: "mobile-web-app-capable", content: "yes" },
      { name: "msapplication-TileColor", content: "#f37335" },
      { name: "msapplication-TileImage", content: "/icons/icon-144x144.png" },
      { name: "msapplication-config", content: "/browserconfig.xml" },
      { name: "twitter:title", content: "AfiliShop" },
      { name: "twitter:description", content: "Descubra produtos selecionados com os melhores preços e ofertas." },
      { property: "og:image", content: "https://pub-bb2e103a32db4e198524a2e9ed8f35b4.r2.dev/d66fb5ec-d621-4254-94c9-6308f2b3f570/id-preview-27ae7de2--b92a42d1-b635-4475-ae65-af655ceeada6.lovable.app-1778092966103.png" },
      { name: "twitter:image", content: "https://pub-bb2e103a32db4e198524a2e9ed8f35b4.r2.dev/d66fb5ec-d621-4254-94c9-6308f2b3f570/id-preview-27ae7de2--b92a42d1-b635-4475-ae65-af655ceeada6.lovable.app-1778092966103.png" },
    ],
    links: [
      { rel: "stylesheet", href: appCss },
      { rel: "manifest", href: "/manifest.json" },
      { rel: "icon", type: "image/png", sizes: "16x16", href: "/icons/icon-16x16.png" },
      { rel: "icon", type: "image/png", sizes: "32x32", href: "/icons/icon-32x32.png" },
      { rel: "icon", type: "image/png", sizes: "192x192", href: "/icons/icon-192x192.png" },
      { rel: "apple-touch-icon", sizes: "152x152", href: "/icons/icon-152x152.png" },
      { rel: "apple-touch-icon", sizes: "180x180", href: "/icons/icon-192x192.png" },

      { rel: "preconnect", href: "https://fonts.googleapis.com" },
      { rel: "preconnect", href: "https://fonts.gstatic.com", crossOrigin: "anonymous" },
      { rel: "stylesheet", href: "https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&family=Poppins:wght@500;600;700;800&display=swap" },
    ],
  }),
  shellComponent: RootShell,
  component: RootComponent,
  notFoundComponent: NotFoundComponent,
});

function RootShell({ children }: { children: React.ReactNode }) {
  return (
    <html lang="pt-BR">
      <head>
        <HeadContent />
      </head>
      <body>
        {children}
        <Scripts />
      </body>
    </html>
  );
}

function RootComponent() {
  const [showSplash, setShowSplash] = useState(false);
  console.log("RootComponent: Rendering on", typeof window === 'undefined' ? 'server' : 'client');


  useEffect(() => {
    if (typeof window === "undefined") return;

    // Mercado Livre OAuth callback handler: redirect ?code=TG- on root to admin page
    const url = new URL(window.location.href);
    const code = url.searchParams.get("code");
    const onRoot = url.pathname === "/" || url.pathname === "";
    if (code && code.startsWith("TG-") && onRoot && localStorage.getItem("ml_pkce_verifier")) {
      window.location.replace(`/admin/integracoes/ml?code=${encodeURIComponent(code)}`);
      return;
    }

    if (!sessionStorage.getItem("afilishop_splash_seen")) {
      setShowSplash(true);
      sessionStorage.setItem("afilishop_splash_seen", "1");
    }

    // PWA service worker registration — only in production, outside iframes/preview
    if ("serviceWorker" in navigator) {
      const inIframe = (() => { try { return window.self !== window.top; } catch { return true; } })();
      const host = window.location.hostname;
      const isPreview = host.includes("id-preview--") || host.includes("lovableproject.com") || host === "localhost";
      if (inIframe || isPreview) {
        navigator.serviceWorker.getRegistrations()
          .then((rs) => rs.forEach((r) => {
            if (!r.scope.includes("firebase-cloud-messaging-push-scope")) r.unregister();
          }))
          .catch(() => {});
      } else {
        window.addEventListener("load", () => {
          navigator.serviceWorker.register("/service-worker.js").catch((e) => console.warn("SW register failed:", e));
        });
      }
    }
  }, []);

  return (
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        {showSplash && <SplashScreen onDone={() => setShowSplash(false)} />}
        <Outlet />
        <Toaster position="top-center" />
      </AuthProvider>
    </QueryClientProvider>
  );
}
