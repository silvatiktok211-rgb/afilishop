import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useState, useMemo } from "react";
import { supabase } from "@/integrations/supabase/client";
import { ProductCard, type ProductCardData } from "@/components/ProductCard";
import { toast } from "sonner";
import { Skeleton } from "@/components/ui/skeleton";
import { HomeCarousel } from "@/components/HomeCarousel";
import { MLProductsSection } from "@/components/MLProductsSection";
import {
  MapPin,
  Search,
  Zap,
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
import { Input } from "@/components/ui/input";
import { motion, AnimatePresence } from "framer-motion";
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
  if (option) return <option.Icon className="h-7 w-7 text-primary" />;
  return <span className="text-2xl">{category.icon || category.name.slice(0, 1)}</span>;
}

export const Route = createFileRoute("/_app/")({
  head: () => ({
    meta: [
      { title: "AfiliShop — Ofertas e produtos selecionados" },
      {
        name: "description",
        content: "Encontre produtos com as melhores ofertas de marketplaces parceiros.",
      },
    ],
  }),
  loader: async () => {
    try {
      const [pRes, cRes, contentRes, bRes, sRes] = await Promise.all([
        supabase
          .from("products")
          .select(
            "id,title,price,currency,image_url,free_shipping,old_price,discount_percentage,affiliate_url,original_affiliate_url,priority_tier",
          )
          .order("priority_tier", { ascending: false })
          .order("created_at", { ascending: false })
          .limit(60),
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
      })) as ProductCardData[];

      return {
        products,
        categories: cRes.data ?? [],
        content,
        banners: bRes.data ?? [],
        slots: sRes.data ?? [],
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
  const [categories, setCategories] = useState<Category[]>(data.categories || []);
  const [products, setProducts] = useState<ProductCardData[] | null>(data.products || null);
  const [content, setContent] = useState<Record<string, any>>(data.content);

  useEffect(() => {
    if (data.products?.length > 0) setProducts(data.products);
    if (data.categories?.length > 0) setCategories(data.categories);
    if (data.content) setContent(data.content);
  }, [data]);

  useEffect(() => {
    const fetchFresh = async () => {
      try {
        const { data: freshProducts } = await supabase
          .from("products")
          .select(
            "id,title,price,currency,image_url,free_shipping,old_price,discount_percentage,affiliate_url,original_affiliate_url,priority_tier",
          )
          .order("priority_tier", { ascending: false })
          .order("created_at", { ascending: false })
          .limit(60);

        if (freshProducts) {
          const mapped = freshProducts.map((item: any) => ({
            ...item,
            free_shipping: !!item.free_shipping,
            price: item.price ? Number(item.price) : 0,
            old_price: item.old_price ? Number(item.old_price) : null,
          })) as ProductCardData[];
          setProducts(mapped);
        }
      } catch (err) {
        console.error("Fetch fresh products error:", err);
      }
    };
    const sessionCheck = async () => {
      const {
        data: { session },
      } = await supabase.auth.getSession();
      if (!session) {
        // Se não há sessão, garante que o estado local esteja limpo
        // mas não forçamos logout para não entrar em loop se for um erro de rede temporário
      }
    };
    sessionCheck();
    fetchFresh();
  }, []);

  const flashDeals = useMemo(() => products?.slice(0, 6) || [], [products]);
  const recommended = useMemo(() => products?.slice(10, 20) || [], [products]);

  const [recentProducts, setRecentProducts] = useState<ProductCardData[]>([]);
  const [cep, setCep] = useState("");
  const [isEditingCep, setIsEditingCep] = useState(false);
  const [timeLeft, setTimeLeft] = useState("00:00:00");
  const { user, loading: authLoading, signOut } = useAuth();

  useEffect(() => {
    const timer = setInterval(() => {
      const now = new Date();
      const end = new Date();
      end.setHours(23, 59, 59, 999);
      const diff = end.getTime() - now.getTime();

      const h = Math.floor(diff / (1000 * 60 * 60));
      const m = Math.floor((diff % (1000 * 60 * 60)) / (1000 * 60));
      const s = Math.floor((diff % (1000 * 60)) / 1000);

      setTimeLeft(
        `${h.toString().padStart(2, "0")}:${m.toString().padStart(2, "0")}:${s.toString().padStart(2, "0")}`,
      );
    }, 1000);
    return () => clearInterval(timer);
  }, []);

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

    const savedCep = localStorage.getItem("user_cep");
    if (savedCep) setCep(savedCep);
  }, []);

  const handleCepSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (cep.length >= 8) {
      localStorage.setItem("user_cep", cep);
      setIsEditingCep(false);
      if (user) {
        await supabase.from("profiles").update({ cep }).eq("id", user.id);
      }
    }
  };

  return (
    <div className="px-4 py-4 space-y-6 max-w-7xl mx-auto pb-10">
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

      {/* Brand Hero */}
      <motion.div
        initial={{ opacity: 0, y: 8 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.6, ease: "easeOut" }}
        className="relative overflow-hidden rounded-3xl bg-gradient-to-br from-zinc-950 via-zinc-900 to-zinc-950 px-5 py-5 text-white shadow-lg shadow-orange-500/10 ring-1 ring-white/5"
      >
        <div className="absolute -top-10 -right-10 h-40 w-40 rounded-full bg-orange-500/30 blur-3xl" />
        <div className="absolute -bottom-12 -left-8 h-36 w-36 rounded-full bg-amber-400/20 blur-3xl" />
        <div className="relative">
          <span className="inline-flex items-center gap-1 rounded-full bg-white/5 px-2.5 py-0.5 text-[10px] font-bold uppercase tracking-[0.18em] text-amber-300 ring-1 ring-white/10">
            <Zap className="h-3 w-3" /> {content.home_branding?.subtitle || "Conexão Segura • Ofertas Reais"}
          </span>
          <h1 className="mt-2 text-3xl font-display font-black tracking-tighter leading-none">
            {content.home_branding?.title?.split("SHOP")[0] || "AFILE"}
            <span className="bg-gradient-to-r from-amber-300 via-orange-400 to-orange-600 bg-clip-text text-transparent">
              {content.home_branding?.title?.includes("SHOP") ? "SHOP" : content.home_branding?.title ? "" : "SHOP"}
            </span>
          </h1>
          <p className="mt-1 text-xs text-white/60">As ofertas mais quentes em um só lugar.</p>
        </div>
      </motion.div>

      {/* Search & Location Bar */}
      <div className="flex flex-col gap-3">
        <motion.div
          initial={{ opacity: 0, y: -10 }}
          animate={{ opacity: 1, y: 0 }}
          className="flex items-center gap-2 px-1"
        >
          <div
            className="flex items-center gap-1.5 text-xs text-muted-foreground bg-secondary/50 px-3 py-1.5 rounded-full cursor-pointer hover:bg-secondary transition-colors"
            onClick={() => setIsEditingCep(true)}
          >
            <MapPin className="h-3.5 w-3.5 text-primary" />
            <span>{cep ? `Enviar para ${cep}` : "Informe seu CEP"}</span>
          </div>
        </motion.div>

        <AnimatePresence>
          {isEditingCep && (
            <motion.form
              initial={{ height: 0, opacity: 0 }}
              animate={{ height: "auto", opacity: 1 }}
              exit={{ height: 0, opacity: 0 }}
              onSubmit={handleCepSubmit}
              className="overflow-hidden"
            >
              <div className="flex gap-2 p-1">
                <Input
                  placeholder="00000-000"
                  value={cep}
                  onChange={(e) => setCep(e.target.value)}
                  className="rounded-full h-10 text-sm"
                  autoFocus
                />
                <Button type="submit" size="sm" className="rounded-full px-5">
                  Ok
                </Button>
              </div>
            </motion.form>
          )}
        </AnimatePresence>

        <Link to="/busca" className="relative block group" aria-label="Explorar produtos">
          <Search className="absolute left-4 top-1/2 -translate-y-1/2 h-4 w-4 text-muted-foreground group-hover:text-primary transition-colors" />
          <div className="w-full h-12 bg-white dark:bg-zinc-900 border border-border rounded-2xl flex items-center pl-11 text-sm text-muted-foreground shadow-sm transition-all hover:border-primary/50 group-active:scale-[0.98]">
            Explorar ofertas e produtos...
          </div>
        </Link>

        {/* Feed Tabs estilo TikTok/Shopee */}
        <div className="flex items-center gap-5 px-1 overflow-x-auto no-scrollbar text-sm font-semibold">
          {[
            { id: "para-voce", label: "Para você", active: true },
            { id: "mais-vendidos", label: "Mais vendidos" },
            { id: "novidades", label: "Novidades" },
            { id: "casa", label: "Casa" },
          ].map((t) => (
            <button
              key={t.id}
              className={`relative pb-1.5 whitespace-nowrap transition-colors ${t.active ? "text-foreground" : "text-muted-foreground hover:text-foreground"}`}
            >
              {t.label}
              {t.active && (
                <span className="absolute -bottom-0.5 left-1/2 -translate-x-1/2 h-0.5 w-6 rounded-full bg-primary" />
              )}
            </button>
          ))}
        </div>
      </div>

      {/* Anatomy showcase removido da home conforme solicitação */}

      <div className="relative overflow-hidden rounded-3xl p-4 mb-4 bg-gradient-to-br from-orange-500 via-orange-400 to-amber-300 shadow-lg shadow-orange-500/20">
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
                  <video
                    src={s.media_url}
                    autoPlay
                    muted
                    loop
                    playsInline
                    className="w-full h-full object-cover"
                  />
                ) : (
                  <img
                    src={s.media_url}
                    alt={s.title || ""}
                    className="w-full h-full object-cover"
                  />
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
          className="relative overflow-hidden rounded-[32px] bg-zinc-950 p-6 text-white"
        >
          <div className="relative z-10">
            <h3 className="text-xl font-display font-bold">
              {content.welcome_message?.title || "Bem-vindo à Afile Shop!"}
            </h3>
            <p className="mt-2 text-sm text-zinc-400 max-w-[200px]">
              {content.welcome_message?.subtitle ||
                "Crie sua conta agora para salvar favoritos e ganhar pontos."}
            </p>
            <Link to="/cadastro">
              <Button className="mt-4 rounded-full bg-primary hover:bg-orange-600 text-white border-none px-6">
                Crie sua conta
              </Button>
            </Link>
          </div>
          <div className="absolute -right-4 -top-4 h-32 w-32 rounded-full bg-primary/20 blur-3xl" />
          <div className="absolute -bottom-8 right-8 h-24 w-24 rounded-full bg-orange-600/10 blur-2xl" />
        </motion.div>
      )}

      {/* Flash Deals Section */}
      {flashDeals.length > 0 && (
        <section className="bg-white dark:bg-zinc-900 rounded-2xl p-4 shadow-sm border border-border">
          <div className="mb-4 flex items-center justify-between gap-2">
            <div className="flex items-center gap-3">
              <h2 className="text-xl font-display font-bold text-zinc-800">Ofertas Relâmpago</h2>
              <span className="text-[10px] font-bold text-primary bg-primary/10 px-2 py-1 rounded-full whitespace-nowrap">
                Termina em {timeLeft}
              </span>
            </div>
            <Link to="/busca" className="text-sm font-bold text-primary shrink-0 hover:underline">
              Explorar todos
            </Link>
          </div>
          <div className="flex gap-4 overflow-x-auto no-scrollbar -mx-4 px-4 pb-2">
            {flashDeals.map((p) => (
              <div key={p.id} className="w-[180px] shrink-0">
                <ProductCard product={p} />
              </div>
            ))}
          </div>
        </section>
      )}

      {/* Recommended for You */}
      {recommended.length > 0 && (
        <section>
          <div className="mb-4 flex items-center justify-between">
            <Link to="/busca" className="text-sm font-bold text-primary hover:underline">
              Explorar mais
            </Link>
          </div>
          <div className="flex gap-4 overflow-x-auto no-scrollbar -mx-4 px-4 pb-2">
            {recommended.map((p) => (
              <div key={p.id} className="w-[180px] shrink-0">
                <ProductCard product={p} />
              </div>
            ))}
          </div>
        </section>
      )}

      {/* Recently Viewed */}
      {recentProducts.length > 0 && (
        <section>
          <div className="mb-4">
            <h2 className="text-lg font-display font-bold text-zinc-800">Visto recentemente</h2>
          </div>
          <div className="flex gap-4 overflow-x-auto no-scrollbar -mx-4 px-4 pb-2">
            {recentProducts.map((p) => (
              <div
                key={p.id}
                className="w-[140px] shrink-0 grayscale-[0.5] opacity-80 hover:grayscale-0 hover:opacity-100 transition-all"
              >
                <ProductCard product={p} />
              </div>
            ))}
          </div>
        </section>
      )}

      {/* Category List */}
      {categories.length > 0 && (
        <section>
          <div className="mb-4">
            <h2 className="text-lg font-display font-bold text-zinc-800">Categorias em destaque</h2>
          </div>
          <div className="flex gap-2 overflow-x-auto no-scrollbar -mx-4 px-4 pb-2">
            {categories.map((c) => (
              <Link
                key={c.id}
                to="/categoria/$slug"
                params={{ slug: c.slug }}
                className="shrink-0 flex flex-col items-center gap-2 group"
              >
                <div className="h-16 w-16 overflow-hidden rounded-full bg-white border border-border flex items-center justify-center group-hover:border-primary transition-colors shadow-sm">
                  <CategoryVisual category={c} />
                </div>
                <span className="text-[11px] font-medium text-zinc-600 text-center max-w-[80px] line-clamp-1">
                  {c.name}
                </span>
              </Link>
            ))}
          </div>
        </section>
      )}

      {/* Main Grid */}
      <section>
        <div className="mb-4">
          <h2 className="text-lg font-display font-bold text-zinc-800">Mais produtos para você</h2>
        </div>
        {!products ? (
          <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
            {Array.from({ length: 10 }).map((_, i) => (
              <Skeleton key={i} className="aspect-[3/5] rounded-xl" />
            ))}
          </div>
        ) : products.length === 0 ? (
          <EmptyState />
        ) : (
          <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
            {products.map((p) => (
              <div key={p.id}>
                <ProductCard product={p} />
              </div>
            ))}
          </div>
        )}
      </section>
    </div>
  );
}

function EmptyState() {
  return (
    <div className="rounded-2xl border border-dashed border-border bg-card/50 p-8 text-center">
      <p className="text-sm text-muted-foreground">
        Nenhum produto cadastrado ainda. Faça login como administrador para adicionar o primeiro
        link de afiliado.
      </p>
    </div>
  );
}
