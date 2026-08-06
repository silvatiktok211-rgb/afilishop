import { useState } from "react";
import { motion } from "framer-motion";
import { Link } from "@tanstack/react-router";
import { ShoppingBag, Star, Eye } from "lucide-react";
import { Sheet, SheetContent } from "@/components/ui/sheet";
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

const brl = (n: number) => `R$ ${Number(n).toFixed(2).replace(".", ",")}`;

/**
 * Card fixo do produto (glassmorphism) exibido sobre o vídeo. Ao tocar abre um
 * bottom sheet com galeria, descrição, comentários, avaliações e especificações
 * — sem interromper a reprodução do vídeo.
 */
export function VideoProductCard(product: VideoProduct) {
  const [open, setOpen] = useState(false);
  const { image, title, price, oldPrice, rating, sales, url, productId, description } = product;

  if (!title && !url && !productId) return null;

  const href = productId ? `/produto/${productId}` : url || "#";
  const discount =
    price != null && oldPrice != null && oldPrice > price
      ? Math.round(((oldPrice - price) / oldPrice) * 100)
      : null;

  return (
    <>
      <motion.button
        type="button"
        whileTap={{ scale: 0.98 }}
        onClick={() => setOpen(true)}
        className="flex w-full items-center gap-3 rounded-2xl border border-white/20 bg-white/12 p-2.5 text-left shadow-[0_8px_30px_rgba(0,0,0,0.35)] backdrop-blur-xl"
      >
        <div className="grid h-14 w-14 shrink-0 place-items-center overflow-hidden rounded-xl bg-white/15">
          {image ? (
            <img src={image} alt={title || ""} loading="lazy" className="h-full w-full object-cover" />
          ) : (
            <ShoppingBag className="h-6 w-6 text-primary" />
          )}
        </div>

        <div className="min-w-0 flex-1">
          {discount != null && (
            <span className="mb-0.5 inline-block rounded-full bg-primary px-2 py-0.5 text-[10px] font-black text-primary-foreground">
              -{discount}%
            </span>
          )}
          <p className="truncate text-[13px] font-bold leading-tight text-white">{title || "Produto"}</p>
          {(rating != null || sales != null) && (
            <p className="mt-0.5 flex items-center gap-1 text-[11px] text-white/75">
              {rating != null && (
                <>
                  <Star className="h-3 w-3 fill-primary text-primary" />
                  {rating.toFixed(1)}
                </>
              )}
              {rating != null && sales != null && <span className="opacity-50">|</span>}
              {sales != null && <span>{sales} vendas</span>}
            </p>
          )}
          <p className="mt-0.5 flex items-baseline gap-1.5">
            {price != null && <span className="text-sm font-black text-primary">{brl(price)}</span>}
            {oldPrice != null && (
              <span className="text-[11px] text-white/50 line-through">{brl(oldPrice)}</span>
            )}
          </p>
        </div>

        <div className="flex shrink-0 flex-col gap-1.5">
          <span className="rounded-full border border-white/25 bg-white/10 px-3 py-1 text-[11px] font-bold text-white">
            Ver
          </span>
          <span className="rounded-full bg-gradient-primary px-3 py-1 text-[11px] font-black text-primary-foreground shadow-pop">
            Comprar
          </span>
        </div>
      </motion.button>

      <Sheet open={open} onOpenChange={setOpen}>
        <SheetContent side="bottom" className="max-h-[88dvh] overflow-y-auto rounded-t-3xl p-0">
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
                <h2 className="text-base font-display font-bold leading-tight">{title || "Produto"}</h2>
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
              <Link
                to={href}
                className="flex flex-1 items-center justify-center rounded-full border border-border py-2.5 text-sm font-bold"
              >
                Ver produto
              </Link>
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
