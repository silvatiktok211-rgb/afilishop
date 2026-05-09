import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useState, useMemo } from "react";
import { supabase } from "@/integrations/supabase/client";
import { ProductCard, type ProductCardData } from "@/components/ProductCard";
import { Skeleton } from "@/components/ui/skeleton";
import { HomeCarousel } from "@/components/HomeCarousel";
import { MapPin, Search, Sparkles, ChevronRight } from "lucide-react";
import { Input } from "@/components/ui/input";
import { motion, AnimatePresence } from "framer-motion";
import { useAuth } from "@/hooks/useAuth";

import { Button } from "@/components/ui/button";

type Category = { id: string; name: string; slug: string };

export const Route = createFileRoute("/_app/")({
  head: () => ({
    meta: [
      { title: "AfiliShop — Ofertas e produtos selecionados" },
      { name: "description", content: "Encontre produtos com as melhores ofertas de marketplaces parceiros." },
    ],
  }),
  component: HomePage,
});

function HomePage() {
  const [categories, setCategories] = useState<Category[]>([]);
  const [products, setProducts] = useState<ProductCardData[] | null>(null);
  const [flashDeals, setFlashDeals] = useState<ProductCardData[]>([]);
  const [recommended, setRecommended] = useState<ProductCardData[]>([]);
  const [recentProducts, setRecentProducts] = useState<ProductCardData[]>([]);
  const [cep, setCep] = useState("");
  const [isEditingCep, setIsEditingCep] = useState(false);
  const { user } = useAuth();

  useEffect(() => {
    (async () => {
      const [{ data: c }, { data: p }] = await Promise.all([
        supabase.from("categories").select("id,name,slug").order("name"),
        supabase.from("products").select("id,title,price,currency,image_url,free_shipping").order("created_at", { ascending: false }).limit(60),
      ]);
      setCategories(c ?? []);
      
      const allProducts = (p as any[] | null)?.map(item => {
        // Simulate Mercado Livre style discounts for some products
        const hasDiscount = Math.random() > 0.6;
        const discountPercentage = hasDiscount ? Math.floor(Math.random() * 30) + 5 : undefined;
        const oldPrice = discountPercentage ? Number(item.price) * (1 + discountPercentage/100) : null;
        
        return { 
          ...item, 
          free_shipping: !!item.free_shipping,
          old_price: oldPrice,
          discount_percentage: discountPercentage
        };
      }) ?? [];

      setProducts(allProducts);
      setFlashDeals(allProducts.slice(0, 6)); // First 6 as flash deals
      setRecommended(allProducts.slice(10, 20)); // Another set as recommended

      // Load CEP from local storage or profile
      const storedCep = localStorage.getItem("user_cep");
      if (storedCep) setCep(storedCep);
      else if (user) {
         const { data: prof } = await supabase.from("profiles").select("cep").eq("id", user.id).maybeSingle();
         if (prof?.cep) {
           setCep(prof.cep);
           localStorage.setItem("user_cep", prof.cep);
         }
      }

      // Load recent products from cache
      const recentIdsRaw = localStorage.getItem("recent_views");
      if (recentIdsRaw) {
        try {
          const ids = JSON.parse(recentIdsRaw) as string[];
          if (ids.length > 0) {
            const { data: rp } = await supabase.from("products").select("id,title,price,currency,image_url,free_shipping").in("id", ids.slice(0, 10));
            if (rp) {
              // Sort to match the order of IDs (most recent first)
              const sorted = ids.map(id => rp.find(r => r.id === id)).filter(Boolean).map((item: any) => ({ ...item, free_shipping: !!item.free_shipping })) as ProductCardData[];
              setRecentProducts(sorted);
            }
          }
        } catch { /* ignore */ }
      }
    })();
  }, [user]);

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
    <div className="px-4 py-4 space-y-6">
      {/* Brand Animation */}
      <motion.div 
        initial={{ opacity: 0, scale: 0.9 }}
        animate={{ opacity: 1, scale: 1 }}
        transition={{ duration: 0.8, ease: "easeOut" }}
        className="text-center pt-2"
      >
        <h1 className="text-3xl font-display font-black tracking-tighter">
          AFILE<span className="text-primary">SHOP</span>
        </h1>
        <p className="text-[10px] uppercase tracking-[0.2em] text-muted-foreground font-bold mt-1">Conexão Segura • Ofertas Reais</p>
      </motion.div>

      {/* Search & Location Bar */}
      <div className="flex flex-col gap-3">
        <motion.div 
          initial={{ opacity: 0, y: -10 }} 
          animate={{ opacity: 1, y: 0 }}
          className="flex items-center gap-2 px-1"
        >
          <div className="flex items-center gap-1.5 text-xs text-muted-foreground bg-secondary/50 px-3 py-1.5 rounded-full cursor-pointer hover:bg-secondary transition-colors"
               onClick={() => setIsEditingCep(true)}>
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
                <Button type="submit" size="sm" className="rounded-full px-5">Ok</Button>
              </div>
            </motion.form>
          )}
        </AnimatePresence>

        <Link to="/busca" className="relative block group">
          <Search className="absolute left-4 top-1/2 -translate-y-1/2 h-4 w-4 text-muted-foreground group-hover:text-primary transition-colors" />
          <div className="w-full h-12 bg-white dark:bg-zinc-900 border border-border rounded-2xl flex items-center pl-11 text-sm text-muted-foreground shadow-sm transition-all hover:border-primary/50">
            O que você está procurando?
          </div>
        </Link>
      </div>

      <HomeCarousel />

      {!user && (
        <motion.div 
          initial={{ opacity: 0, scale: 0.95 }}
          animate={{ opacity: 1, scale: 1 }}
          className="relative overflow-hidden rounded-[32px] bg-zinc-950 p-6 text-white"
        >
          <div className="relative z-10">
            <h3 className="text-xl font-display font-bold">Bem-vindo à Afile Shop!</h3>
            <p className="mt-2 text-sm text-zinc-400 max-w-[200px]">Crie sua conta agora para salvar favoritos e ganhar pontos.</p>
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

      {/* Recommended Section (Recent Views) */}
      {recentProducts.length > 0 && (
        <section>
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-lg font-display font-bold flex items-center gap-2">
              <Sparkles className="h-4 w-4 text-orange-500 fill-orange-500" />
              Baseado no que você viu
            </h2>
            <button className="text-xs font-semibold text-primary flex items-center gap-0.5">
              Ver tudo <ChevronRight className="h-3 w-3" />
            </button>
          </div>
          <div className="flex gap-3 overflow-x-auto no-scrollbar -mx-4 px-4 pb-2">
            {recentProducts.map((p) => (
              <div key={p.id} className="w-[160px] shrink-0">
                <ProductCard product={p} />
              </div>
            ))}
          </div>
        </section>
      )}

      {categories.length > 0 && (
        <section className="mb-5">
          <div className="mb-2 flex items-center justify-between">
            <h2 className="text-lg font-display font-semibold">Categorias</h2>
          </div>
          <div className="flex gap-2 overflow-x-auto no-scrollbar -mx-4 px-4 pb-1">
            {categories.map((c) => (
              <Link
                key={c.id}
                to="/categoria/$slug"
                params={{ slug: c.slug }}
                className="shrink-0 rounded-full border border-border bg-card px-4 py-2 text-sm font-medium hover:bg-secondary"
              >
                {c.name}
              </Link>
            ))}
          </div>
        </section>
      )}

      <section>
        <div className="mb-2 flex items-center justify-between">
          <h2 className="text-lg font-display font-semibold">Produtos</h2>
        </div>
        {products === null ? (
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4">
            {Array.from({ length: 8 }).map((_, i) => (
              <Skeleton key={i} className="aspect-[3/4] rounded-2xl" />
            ))}
          </div>
        ) : products.length === 0 ? (
          <EmptyState />
        ) : (
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4">
            {products.map((p) => <ProductCard key={p.id} product={p} />)}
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
        Nenhum produto cadastrado ainda. Faça login como administrador para adicionar o primeiro link de afiliado.
      </p>
    </div>
  );
}
