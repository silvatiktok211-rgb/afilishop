import { useEffect, useState } from "react";
import { Dialog, DialogContent, DialogTitle } from "@/components/ui/dialog";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { Skeleton } from "@/components/ui/skeleton";
import { Star, Truck, ShieldCheck, MessageSquare } from "lucide-react";
import { formatPrice } from "@/lib/format";
import { BuyButton } from "@/components/BuyButton";
import { getPublicMLDetail } from "@/lib/ml-detail.functions";

type Detail = Awaited<ReturnType<typeof getPublicMLDetail>>;

export type MLPreviewSeed = {
  mlItemId: string;
  title?: string | null;
  thumbnail?: string | null;
  price?: number | null;
  originalPrice?: number | null;
  discount?: number | null;
  buyUrl: string;
  productId?: string;
};

export function MLProductPreviewDialog({
  seed,
  open,
  onOpenChange,
}: {
  seed: MLPreviewSeed | null;
  open: boolean;
  onOpenChange: (v: boolean) => void;
}) {
  const [detail, setDetail] = useState<Extract<Detail, { ok: true }> | null>(null);
  const [loading, setLoading] = useState(false);
  const [active, setActive] = useState(0);

  useEffect(() => {
    if (!open || !seed?.mlItemId) return;
    setDetail(null);
    setActive(0);
    setLoading(true);
    getPublicMLDetail({ data: { productId: seed.mlItemId } })
      .then((res) => {
        if (res && (res as any).ok) setDetail(res as any);
      })
      .catch(() => undefined)
      .finally(() => setLoading(false));
  }, [open, seed?.mlItemId]);

  if (!seed) return null;

  const images = detail?.images?.length ? detail.images : seed.thumbnail ? [seed.thumbnail] : [];
  const title = detail?.title || seed.title || "Produto";
  const price = detail?.price || seed.price || 0;
  const original = detail?.original_price ?? seed.originalPrice ?? null;
  const discount = detail?.discount || seed.discount || 0;

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-[440px] p-0 gap-0 overflow-hidden rounded-3xl max-h-[92vh] flex flex-col">
        <div className="relative bg-white dark:bg-zinc-900">
          <div className="relative aspect-square w-full bg-white">
            {images[active] ? (
              <img
                src={images[active]}
                alt={title}
                className="h-full w-full object-contain p-4"
              />
            ) : (
              <Skeleton className="h-full w-full" />
            )}
            {discount > 0 && (
              <span className="absolute left-3 top-3 rounded-full bg-destructive px-2 py-0.5 text-[11px] font-black text-white">
                -{discount}%
              </span>
            )}
          </div>
          {images.length > 1 && (
            <div className="flex gap-2 overflow-x-auto no-scrollbar px-3 pb-3">
              {images.slice(0, 12).map((img, i) => (
                <button
                  key={img + i}
                  onClick={() => setActive(i)}
                  className={`h-14 w-14 shrink-0 overflow-hidden rounded-xl border bg-white ${
                    i === active ? "border-primary ring-2 ring-primary/30" : "border-border"
                  }`}
                >
                  <img src={img} alt="" className="h-full w-full object-contain p-1" />
                </button>
              ))}
            </div>
          )}
        </div>

        <div className="flex-1 overflow-y-auto px-4 pb-4">
          <DialogTitle className="text-[15px] font-semibold leading-snug text-foreground">
            {title}
          </DialogTitle>

          {price > 0 ? (
            <div className="mt-2">
              {original && original > price ? (
                <span className="block text-xs text-muted-foreground line-through">
                  {formatPrice(original, "BRL")}
                </span>
              ) : null}
              <span className="text-2xl font-black text-primary">{formatPrice(price, "BRL")}</span>
            </div>
          ) : (
            <p className="mt-2 text-sm font-semibold text-muted-foreground">
              Preço atualizado no Mercado Livre
            </p>
          )}

          <div className="mt-2 flex flex-wrap items-center gap-2 text-[11px]">
            {detail?.rating_average ? (
              <span className="inline-flex items-center gap-1 font-semibold text-amber-500">
                <Star className="h-3 w-3 fill-amber-400 text-amber-400" />
                {detail.rating_average.toFixed(1)}
                {detail.rating_count ? (
                  <span className="text-muted-foreground">({detail.rating_count})</span>
                ) : null}
              </span>
            ) : null}
            {detail?.free_shipping && (
              <span className="inline-flex items-center gap-1 rounded-full bg-emerald-50 px-2 py-0.5 font-bold text-emerald-600 dark:bg-emerald-500/10">
                <Truck className="h-3 w-3" /> Frete grátis
              </span>
            )}
            <span className="inline-flex items-center gap-1 rounded-full bg-secondary px-2 py-0.5 font-semibold text-muted-foreground">
              <ShieldCheck className="h-3 w-3" /> Compra segura
            </span>
          </div>

          <Tabs defaultValue="desc" className="mt-4">
            <TabsList className="w-full">
              <TabsTrigger value="desc" className="flex-1 text-xs">
                Descrição
              </TabsTrigger>
              <TabsTrigger value="specs" className="flex-1 text-xs">
                Ficha
              </TabsTrigger>
              <TabsTrigger value="reviews" className="flex-1 text-xs">
                Comentários
              </TabsTrigger>
            </TabsList>

            <TabsContent value="desc" className="mt-3">
              {loading && !detail ? (
                <div className="space-y-2">
                  <Skeleton className="h-3 w-full" />
                  <Skeleton className="h-3 w-5/6" />
                  <Skeleton className="h-3 w-4/6" />
                </div>
              ) : detail?.description ? (
                <p className="whitespace-pre-line text-[13px] leading-relaxed text-muted-foreground">
                  {detail.description.slice(0, 2000)}
                </p>
              ) : (
                <p className="text-[13px] text-muted-foreground">Descrição não disponível.</p>
              )}
            </TabsContent>

            <TabsContent value="specs" className="mt-3">
              {detail?.attributes?.length ? (
                <ul className="divide-y divide-border rounded-xl border border-border">
                  {detail.attributes.map((a) => (
                    <li key={a.name} className="flex justify-between gap-3 px-3 py-2 text-[12px]">
                      <span className="text-muted-foreground">{a.name}</span>
                      <span className="font-semibold text-foreground text-right">{a.value}</span>
                    </li>
                  ))}
                </ul>
              ) : (
                <p className="text-[13px] text-muted-foreground">Ficha técnica indisponível.</p>
              )}
            </TabsContent>

            <TabsContent value="reviews" className="mt-3 space-y-3">
              {loading && !detail ? (
                <Skeleton className="h-16 w-full rounded-xl" />
              ) : detail?.reviews?.length ? (
                detail.reviews.map((r) => (
                  <div key={r.id} className="rounded-xl border border-border p-3">
                    <div className="flex items-center gap-1">
                      {Array.from({ length: 5 }).map((_, i) => (
                        <Star
                          key={i}
                          className={`h-3 w-3 ${
                            i < r.rating ? "fill-amber-400 text-amber-400" : "text-zinc-300"
                          }`}
                        />
                      ))}
                    </div>
                    {r.title && <p className="mt-1 text-[13px] font-semibold">{r.title}</p>}
                    <p className="mt-0.5 text-[12px] leading-relaxed text-muted-foreground">
                      {r.content}
                    </p>
                  </div>
                ))
              ) : (
                <div className="flex flex-col items-center gap-2 py-6 text-center text-muted-foreground">
                  <MessageSquare className="h-6 w-6" />
                  <p className="text-[13px]">Ainda não há comentários para este produto.</p>
                </div>
              )}
            </TabsContent>
          </Tabs>
        </div>

        <div className="border-t border-border bg-background p-3">
          <BuyButton href={seed.buyUrl} label="Comprar agora" productId={seed.productId} />
        </div>
      </DialogContent>
    </Dialog>
  );
}
