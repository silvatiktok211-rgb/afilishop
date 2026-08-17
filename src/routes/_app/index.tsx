import { createFileRoute, Link } from "@tanstack/react-router";
import { lazy, Suspense, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { supabase } from "@/integrations/supabase/client";
import { ProductCard, type ProductCardData } from "@/components/ProductCard";
import { Skeleton } from "@/components/ui/skeleton";
import { PremiumHeroCarousel } from "@/components/PremiumHeroCarousel";
import {
  AlertCircle,
  Info,
  ShoppingBag,
  Shirt,
  Gamepad2,
  Home as HomeIcon,
  Dumbbell,
  Briefcase,
  Sparkles,
  Smartphone,
  Footprints,
  Palette,
  BookOpen,
  MoreHorizontal,
  Flame,
  Star,
  Truck,
  ShieldCheck,
} from "lucide-react";
import { motion } from "framer-motion";
import { useAuth } from "@/hooks/useAuth";
import { Button } from "@/components/ui/button";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";

const PremiumProductsSection = lazy(() =>
  import("@/components/PremiumProductsSection").then((module) => ({
    default: module.PremiumProductsSection,
  })),
);
const PremiumVideosSection = lazy(() =>
  import("@/components/PremiumVideosSection").then((module) => ({
    default: module.PremiumVideosSection,
  })),
);

type Category = { id: string; name: string; slug: string; icon: string | null };

const CATEGORY_ICONS = [
  { value: "icon:shopping-bag", Icon: ShoppingBag },
  { value: "icon:shirt", Icon: Shirt },
  { value: "icon:gamepad", Icon: Gamepad2 },
  { value: "icon:home", Icon: HomeIcon },
  { value: "icon:dumbbell", Icon: Dumbbell },
  { value: "icon:briefcase", Icon: Briefcase },
  { value: "icon:sparkles", Icon: Sparkles },
  { value: "icon:smartphone", Icon: Smartphone },
  { value: "icon:footprints", Icon: Footprints },
  { value: "icon:palette", Icon: Palette },
  { value: "icon:book", Icon: BookOpen },
];

const CATEGORY_ARTWORK_BY_SLUG: Record<string, string> = {
  automotivo: "/categories/automotivo.webp",
  bebes: "/categories/bebes-infantil.webp",
  "beleza-e-cuidados": "/categories/beleza-cuidados.webp",
  brinquedos: "/categories/brinquedos.webp",
  calcados: "/categories/moda.webp",
  "casa-e-cozinha": "/categories/casa-cozinha.webp",
  "casa-e-decoracao": "/categories/casa-decoracao.webp",
  eletronicos: "/categories/eletronicos.webp",
  esportes: "/categories/esportes.webp",
  ferramentas: "/categories/ferramentas.webp",
  games: "/categories/games.webp",
  informatica: "/categories/informatica.webp",
  livros: "/categories/livros.webp",
  "malas-e-bolsas": "/categories/moda.webp",
  "material-escolar": "/categories/material-escolar.webp",
  "moda-bebes-e-infantil": "/categories/bebes-infantil.webp",
  "moda-feminina": "/categories/moda.webp",
  "moda-masculina": "/categories/moda.webp",
  "ofertas-do-dia": "/categories/promocoes-ofertas.webp",
  outros: "/categories/outros.webp",
  perfumaria: "/categories/beleza-cuidados.webp",
  "pet-shop": "/categories/pet-shop.webp",
  promocoes: "/categories/promocoes-ofertas.webp",
  saude: "/categories/saude.webp",
  smartphones: "/categories/smartphones.webp",
  "video-gamer": "/categories/games.webp",
};

const isCategoryImage = (value?: string | null) =>
  !!value && /^(?:https?:\/\/|\/)/i.test(value);

function CategoryVisual({ category }: { category: Category }) {
  const visual = CATEGORY_ARTWORK_BY_SLUG[category.slug] ?? category.icon;

  if (isCategoryImage(visual)) {
    return (
      <img
        src={visual!}
        alt={category.name}
        className="h-full w-full object-contain p-1"
        loading="lazy"
        decoding="async"
      />
    );
  }
  const option = CATEGORY_ICONS.find((item) => item.value === visual);
  if (option) return <option.Icon className="h-6 w-6 text-primary" />;
  return <span className="text-lg">{visual || category.name.slice(0, 1)}</span>;
}


const PRODUCT_BATCH_SIZE = 24;

function SectionFallback({ label, video = false }: { label: string; video?: boolean }) {
  return (
    <section aria-label={label} aria-busy="true">
      <Skeleton className="mb-3 h-6 w-40 rounded-full" />
      <div className="flex gap-3 overflow-hidden">
        {Array.from({ length: 4 }).map((_, index) => (
          <Skeleton
            key={index}
            className={
              video
                ? "aspect-[9/14] w-[130px] shrink-0 rounded-2xl"
                : "h-[290px] w-[168px] shrink-0 rounded-2xl"
            }
          />
        ))}
      </div>
    </section>
  );
}

function DeferredSection({
  children,
  fallback,
  rootMargin = "480px 0px",
}: {
  children: ReactNode;
  fallback: ReactNode;
  rootMargin?: string;
}) {
  const [ready, setReady] = useState(false);
  const targetRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (ready) return;
    const target = targetRef.current;
    if (!target || !("IntersectionObserver" in window)) {
      setReady(true);
      return;
    }

    const observer = new IntersectionObserver(
      ([entry]) => {
        if (!entry.isIntersecting) return;
        setReady(true);
        observer.disconnect();
      },
      { rootMargin },
    );

    observer.observe(target);
    return () => observer.disconnect();
  }, [ready, rootMargin]);

  return <div ref={targetRef}>{ready ? children : fallback}</div>;
}

function ProgressiveProductGrid({ products }: { products: ProductCardData[] }) {
  const [visibleCount, setVisibleCount] = useState(() =>
    Math.min(PRODUCT_BATCH_SIZE, products.length),
  );
  const sentinelRef = useRef<HTMLDivElement>(null);
  const visibleProducts = products.slice(0, visibleCount);

  useEffect(() => {
    if (visibleCount >= products.length) return;
    const sentinel = sentinelRef.current;
    if (!sentinel || !("IntersectionObserver" in window)) {
      setVisibleCount(products.length);
      return;
    }

    const observer = new IntersectionObserver(
      ([entry]) => {
        if (!entry.isIntersecting) return;
        setVisibleCount((current) =>
          Math.min(current + PRODUCT_BATCH_SIZE, products.length),
        );
      },
      { rootMargin: "700px 0px" },
    );

    observer.observe(sentinel);
    return () => observer.disconnect();
  }, [products.length, visibleCount]);

  return (
    <>
      <div className="grid grid-cols-2 gap-2 min-[390px]:grid-cols-3 sm:grid-cols-4 md:grid-cols-5 lg:grid-cols-6">
        {visibleProducts.map((product) => (
          <ProductCard key={product.id} product={product} compact />
        ))}
      </div>
      {visibleCount < products.length && (
        <div
          ref={sentinelRef}
          className="flex h-16 items-center justify-center gap-2 text-xs text-muted-foreground"
          role="status"
        >
          <span className="h-4 w-4 animate-spin rounded-full border-2 border-primary/25 border-t-primary" />
          Carregando mais produtos…
        </div>
      )}
    </>
  );
}

const SHORTCUTS = [
  { icon: Flame, title: "Mais vendidos", subtitle: "pelos Premium", to: "/busca", tint: "bg-orange-100 text-orange-600 dark:bg-orange-950/40 dark:text-orange-400" },
  { icon: Star, title: "Destaques da", subtitle: "comunidade", to: "/ranking", tint: "bg-yellow-100 text-yellow-600 dark:bg-yellow-950/40 dark:text-yellow-400" },
  { icon: Truck, title: "Frete grátis", subtitle: "em produtos selecionados", to: "/busca", tint: "bg-emerald-100 text-emerald-600 dark:bg-emerald-950/40 dark:text-emerald-400" },
  { icon: ShieldCheck, title: "Afiliados", subtitle: "Verificados", to: "/dashboard-vip", tint: "bg-violet-100 text-violet-600 dark:bg-violet-950/40 dark:text-violet-400" },
] as const;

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

export const Route = createFileRoute("/_app/")({
  head: () => ({
    meta: [
      { title: "AfiliShop — Vitrine dos Afiliados Premium" },
      { name: "description", content: "Descubra os melhores produtos publicados pelos nossos criadores verificados. Ofertas, cupons e frete grátis todos os dias." },
      { property: "og:title", content: "AfiliShop — Vitrine dos Afiliados Premium" },
      { property: "og:description", content: "Descubra os melhores produtos publicados pelos nossos criadores verificados." },
      { property: "og:url", content: "https://afilishop.lovable.app/" },
      { property: "og:type", content: "website" },
    ],
    links: [{ rel: "canonical", href: "https://afilishop.lovable.app/" }],
  }),
  loader: async () => {
    try {
      const [pRes, cRes, contentRes, bRes, boostRes] = await Promise.all([
        supabase
          .from("products")
          .select(
            "id,title,price,currency,image_url,free_shipping,old_price,discount_percentage,affiliate_url,original_affiliate_url,priority_tier,category_id",
          )
          .order("priority_tier", { ascending: false })
          .order("created_at", { ascending: false })
          .limit(120),
        supabase.from("categories").select("id,name,slug,icon").order("name"),
        supabase.from("content_settings").select("key,value"),
        supabase
          .from("banners")
          .select("id,type,media_url,title,subtitle,link_url")
          .eq("is_active", true)
          .order("sort_order", { ascending: true }),
        supabase
          .from("product_boosts")
          .select("product_id,weight")
          .gt("ends_at", new Date().toISOString()),
      ]);

      const content: Record<string, any> = {};
      if (contentRes.data) contentRes.data.forEach((item) => { content[item.key] = item.value; });

      // Boost real: soma peso à prioridade de exposição do produto.
      const boostWeight = new Map<string, number>();
      for (const b of (boostRes.data ?? []) as any[]) {
        boostWeight.set(
          b.product_id,
          Math.max(boostWeight.get(b.product_id) ?? 0, Number(b.weight ?? 0)),
        );
      }

      const products = (pRes.data ?? []).map((item: any) => ({
        ...item,
        free_shipping: !!item.free_shipping,
        price: item.price ? Number(item.price) : 0,
        old_price: item.old_price ? Number(item.old_price) : null,
        priority_tier: (item.priority_tier ?? 0) + (boostWeight.get(item.id) ?? 0),
      })) as (ProductCardData & { category_id?: string | null })[];


      return {
        products,
        categories: cRes.data ?? [],
        content,
        banners: bRes.data ?? [],
      };
    } catch (err) {
      console.error("HomePage loader error:", err);
      return { products: [], categories: [], content: {}, banners: [] };
    }
  },
  component: HomePage,
});

function HomePage() {
  const data = Route.useLoaderData();
  const categories = data.categories || [];
  const content = data.content || {};
  const rawProducts = (data.products || []) as (ProductCardData & { category_id?: string | null })[];

  const [sessionSeed, setSessionSeed] = useState(1);
  const { user, loading: authLoading } = useAuth();

  useEffect(() => { setSessionSeed(getSessionSeed()); }, []);

  const shuffledProducts = useMemo(() => {
    const byTier = new Map<number, ProductCardData[]>();
    for (const p of rawProducts) {
      const t = p.priority_tier ?? 0;
      if (!byTier.has(t)) byTier.set(t, []);
      byTier.get(t)!.push(p);
    }
    const tiers = Array.from(byTier.keys()).sort((a, b) => b - a);
    const out: ProductCardData[] = [];
    for (const t of tiers) out.push(...seededShuffle(byTier.get(t)!, sessionSeed + t));
    return out;
  }, [rawProducts, sessionSeed]);

  const topCategories = categories.slice(0, 12);
  const hasMoreCategories = categories.length > 12;


  return (
    <div className="px-3 py-3 space-y-6 max-w-7xl mx-auto pb-10 sm:px-4 sm:py-4">
      <h1 className="sr-only">AfiliShop — Vitrine dos Afiliados Premium</h1>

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

      {/* Premium Hero Carousel */}
      <PremiumHeroCarousel banners={data.banners} />

      {/* Categorias */}
      {categories.length > 0 && (
        <section>
          <div className="flex items-end justify-between mb-2.5">
            <h2 className="text-base sm:text-lg font-display font-black text-zinc-900 dark:text-zinc-100">Categorias</h2>
            <Link to="/busca" className="text-xs font-bold text-primary hover:underline">Ver todas</Link>
          </div>
          <div className="flex gap-3 overflow-x-auto no-scrollbar -mx-3 px-3 pb-1 snap-x">
            {topCategories.map((c: Category) => (
              <Link
                key={c.id}
                to="/categoria/$slug"
                params={{ slug: c.slug }}
                className="group flex w-[68px] shrink-0 snap-start flex-col items-center gap-1.5"
              >
                <div className="h-14 w-14 grid place-items-center overflow-hidden rounded-full bg-primary/5 ring-1 ring-border/60 group-hover:ring-primary/40 group-active:scale-95 transition-all">
                  <CategoryVisual category={c} />
                </div>
                <span className="text-[10.5px] font-semibold text-center leading-tight line-clamp-2 text-zinc-700 dark:text-zinc-300">
                  {c.name}
                </span>
              </Link>
            ))}
            {hasMoreCategories && (
              <Link to="/busca" className="flex w-[68px] shrink-0 snap-start flex-col items-center gap-1.5">
                <div className="h-14 w-14 grid place-items-center rounded-full bg-primary/5 ring-1 ring-border/60">
                  <MoreHorizontal className="h-6 w-6 text-primary" />
                </div>
                <span className="text-[10.5px] font-semibold text-center leading-tight text-zinc-700 dark:text-zinc-300">
                  Ver mais
                </span>
              </Link>
            )}
          </div>
        </section>
      )}


      {/* Shortcuts */}
      <section>
        <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-4">
          {SHORTCUTS.map((s, i) => (
            <motion.div
              key={s.title}
              initial={{ opacity: 0, y: 10 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ delay: i * 0.05 }}
            >
              <Link
                to={s.to}
                className="flex items-center gap-2.5 rounded-2xl bg-card border border-border/60 shadow-sm hover:shadow-md hover:-translate-y-0.5 active:scale-[.98] transition-all p-3"
              >
                <div className={`h-10 w-10 rounded-xl grid place-items-center ${s.tint} shrink-0`}>
                  <s.icon className="h-5 w-5" />
                </div>
                <div className="min-w-0">
                  <p className="text-[13px] font-black leading-tight text-zinc-900 dark:text-zinc-100">{s.title}</p>
                  <p className="text-[10px] font-medium text-muted-foreground leading-tight truncate">{s.subtitle}</p>
                </div>
              </Link>
            </motion.div>
          ))}
        </div>
      </section>

      {/* Seções abaixo da dobra: carregam apenas quando o usuário se aproxima. */}
      <DeferredSection fallback={<SectionFallback label="Produtos Premium" />}>
        <Suspense fallback={<SectionFallback label="Produtos Premium" />}>
          <PremiumProductsSection />
        </Suspense>
      </DeferredSection>

      <DeferredSection fallback={<SectionFallback label="Vídeos dos Premium" video />}>
        <Suspense fallback={<SectionFallback label="Vídeos dos Premium" video />}>
          <PremiumVideosSection />
        </Suspense>
      </DeferredSection>

      {/* Welcome banner for logged-out users */}
      {!authLoading && !user && (
        <motion.div
          initial={{ opacity: 0, scale: 0.95 }}
          animate={{ opacity: 1, scale: 1 }}
          className="relative overflow-hidden rounded-[24px] bg-zinc-950 p-5 text-white"
        >
          <div className="relative z-10">
            <h2 className="text-lg font-display font-bold">
              {content.welcome_message?.title || "Bem-vindo à AfiliShop!"}
            </h2>
            <p className="mt-1 text-sm text-zinc-400 max-w-[240px]">
              {content.welcome_message?.subtitle || "Crie sua conta agora para salvar favoritos e ganhar pontos."}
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

      {/* Main Grid */}
      <section>
        <h2 className="text-base sm:text-lg font-display font-black text-zinc-900 dark:text-zinc-100 mb-3">
          Para você
        </h2>
        {!shuffledProducts.length ? (
          <div className="grid grid-cols-2 gap-2 min-[390px]:grid-cols-3 sm:grid-cols-4 md:grid-cols-5 lg:grid-cols-6">
            {Array.from({ length: 12 }).map((_, i) => (
              <Skeleton key={i} className="aspect-[3/5] rounded-xl" />
            ))}
          </div>
        ) : (
          <ProgressiveProductGrid
            key={`home-products-${sessionSeed}-${shuffledProducts.length}`}
            products={shuffledProducts}
          />
        )}
      </section>
    </div>
  );
}

