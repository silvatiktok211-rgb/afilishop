import { useState } from "react";
import { motion } from "framer-motion";
import { Link } from "@tanstack/react-router";
import { ChevronRight, Eye, ShoppingBag, Star } from "lucide-react";
import { Sheet, SheetContent, SheetHeader, SheetTitle } from "@/components/ui/sheet";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { BuyButton } from "@/components/BuyButton";
import { ProductSocial } from "@/components/product/ProductSocial";

export type VideoProduct = {
  image?: string | null;
  title?: string | null;
  price?: number | null;
  oldPrice?: number | null;
  rating?: number | null;
  sales?: number | null;
  url?: string | null;
  productId?: string | null;
  description?: string | null;
};

type VideoProductCardProps = VideoProduct & {
  mode?: "expanded" | "compact";
};

const brl = (n: number) => `R$ ${Number(n).toFixed(2).replace(".", ",")}`;

/**
 * A chamada do produto aparece brevemente no feed e depois recolhe para uma
 * ação discreta. O toque sempre abre os mesmos detalhes completos.
 */
export function VideoProductCard({ mode = "expanded", ...product }: VideoProductCardProps) {
  const [open, setOpen] = useState(false);
  const { image, title, price, oldPrice, rating, sales, url, productId, description } = product;

  if (!title && !url && !productId) return null;

  const href = productId ? `/produto/${productId}` : url || "#";
  const isExternal = !productId && Boolean(url);
  const discount =
    price != null && oldPrice != null && oldPrice > price
      ? Math.round(((oldPrice - price) / oldPrice) * 100)
      : null;

  return (
    <>
      <motion.button
        layout
        type="button"
        whileTap={{ scale: 0.97 }}
        onClick={() => setOpen(true)}
        aria-label={`Ver produto: ${title || "produto do vídeo"}`}
        className={
          mode === "compact"
            ? "inline-flex h-8 max-w-full items-center gap-1.5 text-left text-xs font-bold text-white [text-shadow:0_1px_3px_rgba(0,0,0,0.9)] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
            : "flex w-full max-w-[320px] items-center gap-2.5 rounded-lg border-l-2 border-primary bg-black/90 p-2 text-left shadow-[0_4px_18px_rgba(0,0,0,0.38)] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
        }
      >
        {mode === "compact" ? (
          <>
            <ShoppingBag className="h-4 w-4 shrink-0 text-primary" strokeWidth={2.5} />
            <span className="truncate">Ver produto</span>
            {price != null && <span className="shrink-0 text-primary">{brl(price)}</span>}
            <ChevronRight className="h-3.5 w-3.5 shrink-0" />
          </>
        ) : (
          <>
            <div className="grid h-11 w-11 shrink-0 place-items-center overflow-hidden rounded-md bg-zinc-900">
              {image ? (
                <img src={image} alt={title || ""} loading="lazy" className="h-full w-full object-cover" />
              ) : (
                <ShoppingBag className="h-5 w-5 text-primary" />
              )}
            </div>

            <div className="min-w-0 flex-1">
              <p className="truncate text-xs font-bold leading-tight text-white">{title || "Produto"}</p>
              <p className="mt-1 flex items-baseline gap-1.5">
                {price != null && <span className="text-sm font-black text-primary">{brl(price)}</span>}
                {oldPrice != null && (
                  <span className="text-[10px] text-white/55 line-through">{brl(oldPrice)}</span>
                )}
                {discount != null && (
                  <span className="text-[10px] font-bold text-white/70">-{discount}%</span>
                )}
              </p>
            </div>

            <ChevronRight className="h-5 w-5 shrink-0 text-white/80" />
          </>
        )}
      </motion.button>

      <Sheet open={open} onOpenChange={setOpen}>
        <SheetContent side="bottom" className="max-h-[88dvh] overflow-y-auto rounded-t-3xl p-0">
          <SheetHeader className="sr-only">
            <SheetTitle>{title || "Detalhes do produto"}</SheetTitle>
          </SheetHeader>
          <div className="p-4">
            <div className="flex gap-3">
              <div className="grid h-24 w-24 shrink-0 place-items-center overflow-hidden rounded-2xl bg-muted">
                {image ? (
                  <img src={image} alt={title || ""} className="h-full w-full object-contain" />
                ) : (
                  <ShoppingBag className="h-8 w-8 text-muted-foreground" />
                )}
              </div>
              <div className="min-w-0 flex-1">
                <h2 className="font-display text-base font-bold leading-tight">{title || "Produto"}</h2>
                <p className="mt-1 flex items-baseline gap-2">
                  {price != null && <span className="text-xl font-black text-primary">{brl(price)}</span>}
                  {oldPrice != null && (
                    <span className="text-xs text-muted-foreground line-through">{brl(oldPrice)}</span>
                  )}
                  {discount != null && (
                    <span className="rounded-full bg-primary/10 px-2 py-0.5 text-[10px] font-black text-primary">
                      -{discount}%
                    </span>
                  )}
                </p>
                {(rating != null || sales != null) && (
                  <p className="mt-1 flex items-center gap-1 text-xs text-muted-foreground">
                    {rating != null && <Star className="h-3 w-3 fill-primary text-primary" />}
                    {rating != null && rating.toFixed(1)}
                    {sales != null && <span>· {sales} vendas</span>}
                  </p>
                )}
              </div>
            </div>

            <Tabs defaultValue="desc" className="mt-4">
              <TabsList className="w-full justify-start overflow-x-auto scrollbar-hide">
                <TabsTrigger value="desc">Descrição</TabsTrigger>
                <TabsTrigger value="specs">Especificações</TabsTrigger>
                <TabsTrigger value="social">Avaliações</TabsTrigger>
                <TabsTrigger value="rel">Relacionados</TabsTrigger>
              </TabsList>

              <TabsContent value="desc" className="pt-3 text-sm text-muted-foreground">
                {description || "Confira os detalhes completos na página do produto."}
              </TabsContent>

              <TabsContent value="specs" className="pt-3">
                <dl className="divide-y divide-border rounded-2xl border border-border text-sm">
                  <div className="flex justify-between gap-4 p-3">
                    <dt className="text-muted-foreground">Produto</dt>
                    <dd className="truncate font-semibold">{title || "—"}</dd>
                  </div>
                  <div className="flex justify-between gap-4 p-3">
                    <dt className="text-muted-foreground">Preço</dt>
                    <dd className="font-semibold">{price != null ? brl(price) : "—"}</dd>
                  </div>
                  <div className="flex justify-between gap-4 p-3">
                    <dt className="text-muted-foreground">Vendas</dt>
                    <dd className="font-semibold">{sales ?? "—"}</dd>
                  </div>
                </dl>
              </TabsContent>

              <TabsContent value="social" className="pt-3">
                {productId ? (
                  <div className="-mx-4">
                    <ProductSocial productId={productId} />
                  </div>
                ) : (
                  <p className="text-sm text-muted-foreground">
                    Avaliações disponíveis na página do produto.
                  </p>
                )}
              </TabsContent>

              <TabsContent value="rel" className="pt-3">
                <Link
                  to="/busca"
                  search={{ q: title || "" }}
                  className="flex items-center gap-2 rounded-2xl border border-border p-3 text-sm font-semibold"
                >
                  <Eye className="h-4 w-4 text-primary" /> Ver produtos relacionados
                </Link>
              </TabsContent>
            </Tabs>

            <div className="mt-4 flex gap-2 pb-[env(safe-area-inset-bottom)]">
              <a
                href={href}
                target={isExternal ? "_blank" : undefined}
                rel={isExternal ? "noopener noreferrer" : undefined}
                className="flex flex-1 items-center justify-center rounded-full border border-border py-2.5 text-sm font-bold"
              >
                Ver produto
              </a>
              {url ? (
                <div className="flex-1">
                  <BuyButton href={url} productId={productId ?? undefined} />
                </div>
              ) : null}
            </div>
          </div>
        </SheetContent>
      </Sheet>
    </>
  );
}
