import { Outlet, Link, createRootRoute, HeadContent, Scripts } from "@tanstack/react-router";
import { Suspense, useEffect, useState } from "react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { AuthProvider } from "@/hooks/useAuth";
import { Toaster } from "@/components/ui/sonner";
import { ProgressiveAgeGate } from "@/components/ProgressiveAgeGate";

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
      { title: "AfiliShop — Ofertas e produtos selecionados" },
      { name: "description", content: "Vitrine de produtos afiliados com as melhores ofertas do Mercado Livre e principais lojas. Descontos, cupons e frete grátis todos os dias." },
      { property: "og:site_name", content: "AfiliShop" },
      { property: "og:title", content: "AfiliShop — Ofertas e produtos selecionados" },
      { property: "og:description", content: "Vitrine de produtos afiliados com as melhores ofertas do Mercado Livre e principais lojas." },
      { property: "og:type", content: "website" },
      { property: "og:locale", content: "pt_BR" },
      { name: "twitter:card", content: "summary_large_image" },
      { name: "application-name", content: "Afilishop" },
      { name: "apple-mobile-web-app-capable", content: "yes" },
      { name: "apple-mobile-web-app-status-bar-style", content: "black-translucent" },
      { name: "apple-mobile-web-app-title", content: "Afilishop" },
      { name: "mobile-web-app-capable", content: "yes" },
      { name: "msapplication-TileColor", content: "#f37335" },
      { name: "msapplication-TileImage", content: "/icons/icon-144x144.png" },
      { name: "msapplication-config", content: "/browserconfig.xml" },
      { name: "twitter:title", content: "AfiliShop — Ofertas e produtos selecionados" },
      { name: "twitter:description", content: "Vitrine de produtos afiliados com as melhores ofertas do Mercado Livre e principais lojas." },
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
      // Abre as conexões críticas (backend e CDN de imagens) antes do primeiro fetch.
      { rel: "preconnect", href: "https://mdfmqslxlpwjczleyfjn.supabase.co", crossOrigin: "anonymous" },
      { rel: "preconnect", href: "https://http2.mlstatic.com", crossOrigin: "anonymous" },
      { rel: "dns-prefetch", href: "https://http2.mlstatic.com" },
      { rel: "stylesheet", href: "https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&family=Poppins:wght@500;600;700;800&family=TikTok+Sans:wght@400;600;800&display=swap" },

    ],
    scripts: [
      {
        type: "application/ld+json",
        children: JSON.stringify({
          "@context": "https://schema.org",
          "@graph": [
            {
              "@type": "Organization",
              "@id": "https://afilishop.lovable.app/#organization",
              name: "AfiliShop",
              url: "https://afilishop.lovable.app",
              logo: "https://afilishop.lovable.app/icons/icon-512x512.png",
            },
            {
              "@type": "WebSite",
              "@id": "https://afilishop.lovable.app/#website",
              url: "https://afilishop.lovable.app",
              name: "AfiliShop",
              description: "Vitrine de produtos afiliados com as melhores ofertas.",
              inLanguage: "pt-BR",
              publisher: { "@id": "https://afilishop.lovable.app/#organization" },
              potentialAction: {
                "@type": "SearchAction",
                target: "https://afilishop.lovable.app/busca?q={search_term_string}",
                "query-input": "required name=search_term_string",
              },
            },
          ],
        }),
      },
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
  const [queryClient] = useState(() => makeQueryClient());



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
        <ProgressiveAgeGate><Outlet /></ProgressiveAgeGate>
        <Toaster position="top-center" />
      </AuthProvider>
    </QueryClientProvider>
  );
}

