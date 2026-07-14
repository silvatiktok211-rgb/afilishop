import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useState, useMemo } from "react";
import { supabase } from "@/integrations/supabase/client";
import { ProductCard, type ProductCardData } from "@/components/ProductCard";
import { Skeleton } from "@/components/ui/skeleton";
import { HomeCarousel } from "@/components/HomeCarousel";
import { MLProductsSection } from "@/components/MLProductsSection";
import {
  AlertCircle,
  Info,
  ShoppingBag,
  Shirt,
  Gamepad2,
  Home,
  Dumbbell,
  Briefcase,
  Sparkles,
  Smartphone,
  Footprints,
  Palette,
  BookOpen,
} from "lucide-react";
import { motion } from "framer-motion";
import { useAuth } from "@/hooks/useAuth";
import { Button } from "@/components/ui/button";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";

type Category = { id: string; name: string; slug: string; icon: string | null };

const CATEGORY_ICONS = [
  { value: "icon:shopping-bag", Icon: ShoppingBag },
  { value: "icon:shirt", Icon: Shirt },
  { value: "icon:gamepad", Icon: Gamepad2 },
  { value: "icon:home", Icon: Home },
  { value: "icon:dumbbell", Icon: Dumbbell },
  { value: "icon:briefcase", Icon: Briefcase },
  { value: "icon:sparkles", Icon: Sparkles },
  { value: "icon:smartphone", Icon: Smartphone },
  { value: "icon:footprints", Icon: Footprints },
  { value: "icon:palette", Icon: Palette },
  { value: "icon:book", Icon: BookOpen },
];

const isCategoryImage = (value?: string | null) => !!value && /^https?:\/\//i.test(value);

function CategoryVisual({ category }: { category: Category }) {
  if (isCategoryImage(category.icon)) {
    return (
      <img
        src={category.icon!}
        alt={category.name}
        className="h-full w-full object-cover"
        loading="lazy"
      />
    );
  }
  const option = CATEGORY_ICONS.find((item) => item.value === category.icon);
  if (option) return <option.Icon className="h-8 w-8 text-primary" />;
  return <span className="text-2xl font-bold text-primary">{(category.icon || category.name).slice(0, 1)}</span>;
}

// Deterministic shuffle using session seed — keeps ordering stable during nav but changes each visit
function seededShuffle<T>(arr: T[], seed: number): T[] {
  const a = arr.slice();
  let s = seed || 1;
  for (let i = a.length - 1; i > 0; i--) {
    s = (s * 9301 + 49297) % 233280;
    const j = Math.floor((s / 233280) * (i + 1));
    [a[i], a[j]] = [a[j], a[i]];
  }
  return a;
}

function getSessionSeed(): number {
  if (typeof window === "undefined") return 1;
  const key = "home_shuffle_seed";
  let seed = Number(sessionStorage.getItem(key));
  if (!seed) {
    seed = Math.floor(Math.random() * 1_000_000) + 1;
    sessionStorage.setItem(key, String(seed));
  }
  return seed;
}

function formatCountdown(diffMs: number) {
  if (diffMs <= 0) return "00:00:00";
  const h = Math.floor(diffMs / 3_600_000);
  const m = Math.floor((diffMs % 3_600_000) / 60_000);
  const s = Math.floor((diffMs % 60_000) / 1000);
  return `${String(h).padStart(2, "0")}:${String(m).padStart(2, "0")}:${String(s).padStart(2, "0")}`;
}

export const Route = createFileRoute("/_app/")({
  head: () => ({
    meta: [
      { title: "AfiliShop — Ofertas e produtos selecionados" },
      { name: "description", content: "Vitrine de produtos afiliados com as melhores ofertas do Mercado Livre e principais lojas. Descontos, cupons e frete grátis todos os dias." },
      { property: "og:title", content: "AfiliShop — Ofertas e produtos selecionados" },
      { property: "og:description", content: "Vitrine de produtos afiliados com as melhores ofertas do Mercado Livre e principais lojas." },
      { property: "og:url", content: "https://afilishop.lovable.app/" },
      { property: "og:type", content: "website" },
    ],
    links: [{ rel: "canonical", href: "https://afilishop.lovable.app/" }],
  }),
  loader: async () => {
    try {
      const [pRes, cRes, contentRes, bRes, sRes] = await Promise.all([
        supabase
          .from("products")
          .select(
            "id,title,price,currency,image_url,free_shipping,old_price,discount_percentage,affiliate_url,original_affiliate_url,priority_tier,category_id",
          )
          .order("priority_tier", { ascending: false })
          .order("created_at", { ascending: false })
          .limit(120),
        supabase.from("categories").select("id,name,slug,icon").order("name"),
        supabase.from("content_settings").select("*"),
        supabase
          .from("banners")
          .select("id,type,media_url,title,subtitle,link_url")
          .order("sort_order", { ascending: true }),
        supabase
          .from("home_slots")
          .select("*")
          .eq("is_active", true)
          .order("sort_order", { ascending: true }),
      ]);

      const content: Record<string, any> = {};
      if (contentRes.data) {
        contentRes.data.forEach((item) => {
          content[item.key] = item.value;
        });
      }

      const products = (pRes.data ?? []).map((item: any) => ({
        ...item,
        free_shipping: !!item.free_shipping,
        price: item.price ? Number(item.price) : 0,
        old_price: item.old_price ? Number(item.old_price) : null,
      })) as (ProductCardData & { category_id?: string | null })[];

      return {
        products,
        categories: cRes.data ?? [],
        content,
        banners: bRes.data ?? [],
        slots: sRes.data ?? [],
      };
    } catch (err) {
      console.error("HomePage loader error:", err);
      return { products: [], categories: [], content: {}, banners: [], slots: [] };
    }
  },
  component: HomePage,
});

const TABS = [
  { id: "para-voce", label: "Para você" },
  { id: "mais-vendidos", label: "Mais vendidos" },
  { id: "novidades", label: "Novidades" },
  { id: "casa", label: "Casa" },
] as const;

type TabId = (typeof TABS)[number]["id"];

function HomePage() {
  const data = Route.useLoaderData();
  const categories = data.categories || [];
  const content = data.content || {};
  const rawProducts = (data.products || []) as (ProductCardData & { category_id?: string | null })[];

  const [activeTab, setActiveTab] = useState<TabId>("para-voce");
  const [recentProducts, setRecentProducts] = useState<ProductCardData[]>([]);
  const [sessionSeed, setSessionSeed] = useState(1);
  const { user, loading: authLoading } = useAuth();

  useEffect(() => {
    setSessionSeed(getSessionSeed());
  }, []);

  // Diversified feed: keep tier priority, shuffle within tier with per-session seed
  const shuffledProducts = useMemo(() => {
    const byTier = new Map<number, ProductCardData[]>();
    for (const p of rawProducts) {
      const t = p.priority_tier ?? 0;
      if (!byTier.has(t)) byTier.set(t, []);
      byTier.get(t)!.push(p);
    }
    const tiers = Array.from(byTier.keys()).sort((a, b) => b - a);
    const out: ProductCardData[] = [];
    for (const t of tiers) {
      out.push(...seededShuffle(byTier.get(t)!, sessionSeed + t));
    }
    return out;
  }, [rawProducts, sessionSeed]);

  const casaCategoryId = useMemo(() => {
    const c = categories.find((c: Category) =>
      /casa|home|decor/i.test(`${c.slug} ${c.name}`),
    );
    return c?.id ?? null;
  }, [categories]);

  const feedProducts = useMemo(() => {
    switch (activeTab) {
      case "mais-vendidos":
        // Sort by priority_tier + discount as proxy for popularity
        return shuffledProducts
          .slice()
          .sort((a, b) => (b.discount_percentage ?? 0) - (a.discount_percentage ?? 0));
      case "novidades":
        // Loader already sorts by created_at desc within tier; use raw order
        return rawProducts;
      case "casa":
        if (!casaCategoryId) return shuffledProducts;
        return shuffledProducts.filter((p: any) => p.category_id === casaCategoryId);
      default:
        return shuffledProducts;
    }
  }, [activeTab, shuffledProducts, rawProducts, casaCategoryId]);

  const flashDeals = useMemo(() => shuffledProducts.slice(0, 8), [shuffledProducts]);
  const recommended = useMemo(() => shuffledProducts.slice(10, 22), [shuffledProducts]);

  // Dynamic flash-deal countdown from admin config
  const flashConfig = (content.flash_deal_config ?? {}) as {
    enabled?: boolean;
    mode?: "daily" | "until";
    until_iso?: string;
    label?: string;
  };
  const flashEnabled = flashConfig.enabled !== false; // default on
  const flashLabel = flashConfig.label || "Termina em";

  const computeEnd = () => {
    if (flashConfig.mode === "until" && flashConfig.until_iso) {
      return new Date(flashConfig.until_iso).getTime();
    }
    const end = new Date();
    end.setHours(23, 59, 59, 999);
    return end.getTime();
  };

  const [timeLeft, setTimeLeft] = useState("00:00:00");
  const [countdownExpired, setCountdownExpired] = useState(false);

  useEffect(() => {
    const tick = () => {
      const diff = computeEnd() - Date.now();
      setTimeLeft(formatCountdown(diff));
      setCountdownExpired(diff <= 0);
    };
    tick();
    const timer = setInterval(tick, 1000);
    return () => clearInterval(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [flashConfig.mode, flashConfig.until_iso]);

  const showFlashSection =
    flashEnabled && flashDeals.length > 0 && !(flashConfig.mode === "until" && countdownExpired);

  useEffect(() => {
    const loadRecent = async () => {
      const recent = localStorage.getItem("recent_views");
      if (!recent) return;
      try {
        const ids = JSON.parse(recent) as string[];
        if (ids.length === 0) return;
        const { data: recentData } = await supabase
          .from("products")
          .select(
            "id,title,price,currency,image_url,free_shipping,old_price,discount_percentage,affiliate_url,original_affiliate_url",
          )
          .in("id", ids.slice(0, 10));

        if (recentData) {
          const mapped = recentData.map((item: any) => ({
            ...item,
            free_shipping: !!item.free_shipping,
            price: Number(item.price),
            old_price: item.old_price ? Number(item.old_price) : null,
          })) as ProductCardData[];
          setRecentProducts(mapped);
        }
      } catch (e) {
        console.error("Error loading recent products:", e);
      }
    };
    loadRecent();
  }, []);

  return (
    <div className="px-3 py-3 space-y-5 max-w-7xl mx-auto pb-10 sm:px-4 sm:py-4">
      <h1 className="sr-only">AfiliShop — Ofertas e produtos selecionados</h1>
      {/* System Alert */}
      {content.system_alert?.enabled && (
        <Alert
          variant={content.system_alert.type === "destructive" ? "destructive" : "default"}
          className="rounded-2xl border-primary/20 bg-primary/5"
        >
          {content.system_alert.type === "destructive" ? (
            <AlertCircle className="h-4 w-4" />
          ) : (
            <Info className="h-4 w-4 text-primary" />
          )}
          <AlertTitle className="font-bold">Aviso do Sistema</AlertTitle>
          <AlertDescription>{content.system_alert.message}</AlertDescription>
        </Alert>
      )}

      {/* Feed Tabs */}
      <div className="flex items-center gap-5 px-1 overflow-x-auto no-scrollbar text-sm font-semibold">
        {TABS.map((t) => {
          const active = t.id === activeTab;
          return (
            <button
              key={t.id}
              onClick={() => setActiveTab(t.id)}
              className={`relative pb-1.5 whitespace-nowrap transition-colors ${
                active ? "text-foreground" : "text-muted-foreground hover:text-foreground"
              }`}
            >
              {t.label}
              {active && (
                <span className="absolute -bottom-0.5 left-1/2 -translate-x-1/2 h-0.5 w-6 rounded-full bg-primary" />
              )}
            </button>
          );
        })}
      </div>

      {/* Banners / slots */}
      <div className="relative overflow-hidden rounded-3xl p-4 bg-gradient-to-br from-orange-500 via-orange-400 to-amber-300 shadow-lg shadow-orange-500/20">
        <div className="absolute inset-0 opacity-20 [background-image:radial-gradient(circle_at_1px_1px,white_1px,transparent_0)] [background-size:18px_18px]" />
        {data.slots && data.slots.length > 0 && (
          <div className="relative grid grid-cols-2 md:grid-cols-4 gap-3 mb-5">
            {data.slots.map((s: any) => (
              <a
                key={s.id}
                href={s.link_url || "#"}
                target={s.link_url ? "_blank" : "_self"}
                rel="noopener noreferrer"
                className="aspect-video rounded-2xl overflow-hidden bg-black/10 ring-1 ring-white/40 shadow-sm hover:scale-[1.02] transition-transform active:scale-95"
              >
                {s.slot_type === "video" ? (
                  <video src={s.media_url} autoPlay muted loop playsInline className="w-full h-full object-cover" />
                ) : (
                  <img src={s.media_url} alt={s.title || ""} className="w-full h-full object-cover" />
                )}
              </a>
            ))}
          </div>
        )}
        <div className="relative">
          <HomeCarousel initialBanners={data.banners} />
        </div>
      </div>

      <MLProductsSection />

      {!authLoading && !user && (
        <motion.div
          initial={{ opacity: 0, scale: 0.95 }}
          animate={{ opacity: 1, scale: 1 }}
          className="relative overflow-hidden rounded-[28px] bg-zinc-950 p-5 text-white"
        >
          <div className="relative z-10">
            <h3 className="text-lg font-display font-bold">
              {content.welcome_message?.title || "Bem-vindo à Afile Shop!"}
            </h3>
            <p className="mt-1 text-sm text-zinc-400 max-w-[220px]">
              {content.welcome_message?.subtitle ||
                "Crie sua conta agora para salvar favoritos e ganhar pontos."}
            </p>
            <Link to="/cadastro">
              <Button className="mt-3 rounded-full bg-primary hover:bg-orange-600 text-white border-none px-6">
                Crie sua conta
              </Button>
            </Link>
          </div>
          <div className="absolute -right-4 -top-4 h-32 w-32 rounded-full bg-primary/20 blur-3xl" />
        </motion.div>
      )}

      {/* Flash Deals */}
      {showFlashSection && (
        <section className="bg-white dark:bg-zinc-900 rounded-2xl p-3 shadow-sm border border-border">
          <div className="mb-3 flex items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <h2 className="text-base font-display font-bold text-zinc-800 dark:text-zinc-100">
                Ofertas Relâmpago
              </h2>
              <span className="text-[10px] font-bold text-primary bg-primary/10 px-2 py-0.5 rounded-full whitespace-nowrap">
                {flashLabel} {timeLeft}
              </span>
            </div>
            <Link to="/busca" className="text-xs font-bold text-primary shrink-0 hover:underline">
              Ver todos
            </Link>
          </div>
          <div className="flex gap-3 overflow-x-auto no-scrollbar -mx-3 px-3 pb-1">
            {flashDeals.map((p) => (
              <div key={p.id} className="w-[140px] shrink-0">
                <ProductCard product={p} compact />
              </div>
            ))}
          </div>
        </section>
      )}

      {/* Recommended */}
      {recommended.length > 0 && (
        <section>
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-base font-display font-bold text-zinc-800 dark:text-zinc-100">
              Recomendados para você
            </h2>
            <Link to="/busca" className="text-xs font-bold text-primary hover:underline">
              Explorar mais
            </Link>
          </div>
          <div className="flex gap-3 overflow-x-auto no-scrollbar -mx-3 px-3 pb-1">
            {recommended.map((p) => (
              <div key={p.id} className="w-[140px] shrink-0">
                <ProductCard product={p} compact />
              </div>
            ))}
          </div>
        </section>
      )}

      {/* Recently Viewed */}
      {recentProducts.length > 0 && (
        <section>
          <h2 className="text-base font-display font-bold text-zinc-800 dark:text-zinc-100 mb-3">
            Visto recentemente
          </h2>
          <div className="flex gap-3 overflow-x-auto no-scrollbar -mx-3 px-3 pb-1">
            {recentProducts.map((p) => (
              <div key={p.id} className="w-[120px] shrink-0 opacity-90">
                <ProductCard product={p} compact />
              </div>
            ))}
          </div>
        </section>
      )}

      {/* Circular Categories */}
      {categories.length > 0 && (
        <section>
          <h2 className="text-base font-display font-bold text-zinc-800 dark:text-zinc-100 mb-3">
            Categorias em destaque
          </h2>
          <div className="flex gap-4 overflow-x-auto no-scrollbar -mx-3 px-3 pb-2">
            {categories.map((c: Category) => (
              <Link
                key={c.id}
                to="/categoria/$slug"
                params={{ slug: c.slug }}
                className="shrink-0 flex flex-col items-center gap-2 group w-[76px]"
              >
                <div className="relative h-[68px] w-[68px] rounded-full p-[2px] bg-gradient-to-br from-primary/70 via-orange-400 to-amber-300 transition-transform group-hover:scale-105 group-active:scale-95 shadow-md">
                  <div className="h-full w-full overflow-hidden rounded-full bg-white dark:bg-zinc-900 flex items-center justify-center">
                    <CategoryVisual category={c} />
                  </div>
                </div>
                <span className="text-[11px] font-medium text-center leading-tight line-clamp-2 text-zinc-700 dark:text-zinc-300">
                  {c.name}
                </span>
              </Link>
            ))}
          </div>
        </section>
      )}

      {/* Main Grid — compact cards, more per row */}
      <section>
        <h2 className="text-base font-display font-bold text-zinc-800 dark:text-zinc-100 mb-3">
          {activeTab === "novidades"
            ? "Novidades"
            : activeTab === "mais-vendidos"
            ? "Mais vendidos"
            : activeTab === "casa"
            ? "Casa"
            : "Para você"}
        </h2>
        {!feedProducts.length ? (
          <div className="grid grid-cols-3 gap-2 sm:grid-cols-4 md:grid-cols-5 lg:grid-cols-6">
            {Array.from({ length: 12 }).map((_, i) => (
              <Skeleton key={i} className="aspect-[3/5] rounded-xl" />
            ))}
          </div>
        ) : (
          <div className="grid grid-cols-3 gap-2 sm:grid-cols-4 md:grid-cols-5 lg:grid-cols-6">
            {feedProducts.map((p) => (
              <ProductCard key={p.id} product={p} compact />
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
