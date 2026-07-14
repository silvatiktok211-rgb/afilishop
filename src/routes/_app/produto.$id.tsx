import { createFileRoute, Link, notFound } from "@tanstack/react-router";
import { Heart, ImageIcon, ExternalLink, ShieldCheck, Star, ThumbsUp, Trash2, Pin, CreditCard, Package, CheckCircle2, Send, Maximize2 } from "lucide-react";
import { UserPickerDialog } from "@/components/chat/UserPickerDialog";
import { useEffect, useMemo, useState } from "react";
import { useServerFn } from "@tanstack/react-start";
import { supabase } from "@/integrations/supabase/client";
import { Button } from "@/components/ui/button";
import { formatPrice } from "@/lib/format";
import { useFavorites } from "@/hooks/useFavorites";
import { useAuth } from "@/hooks/useAuth";
import { TrustBadges } from "@/components/TrustBadges";
import { BuyButton } from "@/components/BuyButton";
import { PriceBadge, computeTrend } from "@/components/PriceBadge";
import { detectStore } from "@/lib/store-detector";
import { ProductGalleryDialog, type GalleryMedia } from "@/components/ProductGalleryDialog";
import {
  trackProductDetailView,
  getProductMLEnrichment,
  addProductComment,
  listProductComments,
  promoteProductComment,
  deleteProductComment,
} from "@/lib/product-detail.functions";
import { Avatar, AvatarFallback, AvatarImage } from "@/components/ui/avatar";
import { Textarea } from "@/components/ui/textarea";
import { toast } from "sonner";
import { format } from "date-fns";
import { ptBR } from "date-fns/locale";

type Offer = { id: string; store: string; url: string; price: number | null; currency: string };

type Product = {
  id: string; title: string; description: string | null; price: number | null;
  currency: string; image_url: string | null; images: string[]; affiliate_url: string;
  category: { name: string; slug: string } | null;
  old_price: number | null;
  discount_percentage: number | null;
  free_shipping: boolean;
};

export const Route = createFileRoute("/_app/produto/$id")({
  loader: async ({ params: { id } }) => {
    const isUuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(id);
    if (!isUuid) return { seo: null };
    try {
      const { data } = await supabase
        .from("products")
        .select("id,title,description,price,currency,image_url")
        .eq("id", id)
        .maybeSingle();
      return { seo: data };
    } catch {
      return { seo: null };
    }
  },
  head: ({ params, loaderData }) => {
    const p: any = loaderData?.seo;
    const url = `https://afilishop.lovable.app/produto/${params.id}`;
    if (!p) {
      return {
        meta: [
          { title: "Produto — AfiliShop" },
          { property: "og:url", content: url },
        ],
        links: [{ rel: "canonical", href: url }],
      };
    }
    const title = `${p.title} — AfiliShop`;
    const desc = (p.description ? String(p.description).replace(/\s+/g, " ").slice(0, 155) : `Confira ${p.title} com as melhores ofertas na AfiliShop.`);
    const meta: any[] = [
      { title },
      { name: "description", content: desc },
      { property: "og:title", content: p.title },
      { property: "og:description", content: desc },
      { property: "og:type", content: "product" },
      { property: "og:url", content: url },
    ];
    if (p.image_url) {
      meta.push({ property: "og:image", content: p.image_url });
      meta.push({ name: "twitter:image", content: p.image_url });
    }
    const ld: any = {
      "@context": "https://schema.org",
      "@type": "Product",
      name: p.title,
      description: desc,
      image: p.image_url ? [p.image_url] : undefined,
    };
    if (p.price) {
      ld.offers = {
        "@type": "Offer",
        price: Number(p.price),
        priceCurrency: p.currency || "BRL",
        availability: "https://schema.org/InStock",
        url,
      };
    }
    return {
      meta,
      links: [{ rel: "canonical", href: url }],
      scripts: [{ type: "application/ld+json", children: JSON.stringify(ld) }],
    };
  },
  component: ProductPage,
});

function ProductPage() {
  const { id } = Route.useParams();
  const [product, setProduct] = useState<Product | null | undefined>(undefined);
  const [offers, setOffers] = useState<Offer[]>([]);
  const [history, setHistory] = useState<number[]>([]);
  const [selectedImage, setSelectedImage] = useState<string | null>(null);
  const [comments, setComments] = useState<any[]>([]);
  const [commentText, setCommentText] = useState("");
  const [rating, setRating] = useState(5);
  const [submitting, setSubmitting] = useState(false);
  const [shareOpen, setShareOpen] = useState(false);
  const [galleryOpen, setGalleryOpen] = useState(false);
  const [galleryIndex, setGalleryIndex] = useState(0);
  
  const { isFavorite, toggle } = useFavorites();
  const { user, isAdmin } = useAuth();
  const track = useServerFn(trackProductDetailView);
  const enrichFn = useServerFn(getProductMLEnrichment);
  const submitComment = useServerFn(addProductComment);
  const fetchComments = useServerFn(listProductComments);
  const pinComment = useServerFn(promoteProductComment);
  const removeComment = useServerFn(deleteProductComment);
  const [enrich, setEnrich] = useState<any | null>(null);

  const isUuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(id);

  const loadComments = async () => {
    if (!isUuid) return;
    try {
      const res = await fetchComments({ data: { productId: id } });
      setComments(res.comments || []);
    } catch (err) {
      console.error(err);
    }
  };

  useEffect(() => {
    loadComments();
  }, [id]);

  const handleCommentSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!user) {
      toast.error("Faça login para comentar");
      return;
    }
    if (!commentText.trim()) return;
    setSubmitting(true);
    try {
      await submitComment({ data: { productId: id, content: commentText, rating } });
      setCommentText("");
      setRating(5);
      loadComments();
      toast.success("Comentário enviado");
    } catch (err) {
      toast.error(err instanceof Error ? err.message : "Erro ao enviar");
    } finally {
      setSubmitting(false);
    }
  };

  const handlePromote = async (commentId: string, currentStatus: boolean) => {
    try {
      await pinComment({ data: { commentId, promote: !currentStatus } });
      loadComments();
      toast.success(currentStatus ? "Destaque removido" : "Comentário destacado");
    } catch (err) {
      toast.error("Erro ao alterar destaque");
    }
  };

  const handleDeleteComment = async (commentId: string) => {
    if (!confirm("Deseja apagar este comentário?")) return;
    try {
      await removeComment({ data: { commentId } });
      loadComments();
      toast.success("Comentário apagado");
    } catch (err) {
      toast.error("Erro ao apagar");
    }
  };

	  useEffect(() => {
	    if (!isUuid) { setProduct(null); return; }
	    (async () => {
	      const [{ data: p }, { data: o }, { data: h }, { data: ml }] = await Promise.all([
	        supabase.from("products").select("id,title,description,price,currency,image_url,images,affiliate_url,old_price,discount_percentage,free_shipping,category:categories(name,slug)").eq("id", id).maybeSingle(),
	        supabase.from("product_offers").select("id,store,url,price,currency").eq("product_id", id),
	        supabase.from("price_history").select("price").eq("product_id", id).order("recorded_at", { ascending: false }).limit(10),
	        supabase.from("ml_products").select("affiliate_link").eq("id", id).maybeSingle(),
	      ]);
	      const prod = p as Product | null;
	      if (prod && ml?.affiliate_link) {
	        prod.affiliate_url = ml.affiliate_link;
	      }
	      setProduct(prod ?? null);
      if (prod?.image_url) setSelectedImage(prod.image_url);
      setOffers((o as Offer[]) ?? []);
      setHistory(((h as { price: number }[]) ?? []).map((r) => Number(r.price)));
    })();
  }, [id]);

  // ML enrichment: detect MLB id from affiliate/source URL and fetch extras
  useEffect(() => {
    if (!product) return;
    const candidate = `${product.affiliate_url || ""} ${product.id}`;
    const hasML = /meli\.la|mercadoliv|mercadolibre|MLB-?\d+/i.test(candidate);
    if (!hasML) return;
    const url = (product.affiliate_url || "").trim();
    if (!url || url.length < 3) return;
    enrichFn({ data: { input: url } })
      .then((r: any) => { if (r?.ok) setEnrich(r); })
      .catch(() => {});
  }, [product, enrichFn]);

  // Track view (debounced once per mount, only if logged in)
  useEffect(() => {
    if (!user || !product) return;
    const t = setTimeout(() => {
      track({ data: { productId: product.id } }).catch(() => {});
    }, 1500);
    return () => clearTimeout(t);
  }, [user, product, track]);

  // Update recent views cache
  useEffect(() => {
    if (!product) return;
    const recent = localStorage.getItem("recent_views");
    let ids: string[] = recent ? JSON.parse(recent) : [];
    ids = [product.id, ...ids.filter(i => i !== product.id)].slice(0, 15);
    localStorage.setItem("recent_views", JSON.stringify(ids));
  }, [product]);

  const gallery = useMemo(() => {
    const fromML = Array.isArray(enrich?.pictures) ? enrich.pictures : [];
    const fromDB = Array.isArray(product?.images) ? product.images : [];
    const all = [...(product?.image_url ? [product.image_url] : []), ...fromDB, ...fromML];
    return Array.from(new Set(all.filter((img): img is string => typeof img === "string" && img.length > 0)));
  }, [enrich, product]);

  useEffect(() => {
    if (!product || gallery.length === 0) return;
    if (!selectedImage || !gallery.includes(selectedImage)) {
      setSelectedImage(gallery[0]);
    }
  }, [gallery, product, selectedImage]);

  if (product === undefined) {
    return (
      <div className="px-4 py-4 md:grid md:grid-cols-2 md:gap-8">
        <div className="aspect-square rounded-3xl bg-muted animate-pulse" />
        <div className="mt-4 space-y-3 md:mt-0">
          <div className="h-6 w-1/3 rounded bg-muted animate-pulse" />
          <div className="h-8 w-3/4 rounded bg-muted animate-pulse" />
          <div className="h-10 w-1/2 rounded bg-muted animate-pulse" />
        </div>
      </div>
    );
  }
  if (!product) throw notFound();

  const fav = isFavorite(product.id);

  return (
    <>
      <article className="px-4 py-4 md:grid md:grid-cols-2 md:gap-8">
        <div className="flex flex-col gap-3">
          <button
            type="button"
            onClick={() => {
              const i = gallery.findIndex((g) => g === selectedImage);
              setGalleryIndex(i >= 0 ? i : 0);
              setGalleryOpen(true);
            }}
            className="relative overflow-hidden rounded-3xl bg-white aspect-square flex items-center justify-center shadow-sm border border-border group"
            aria-label="Ampliar galeria"
          >
            {selectedImage ? (
              <img src={selectedImage} alt={product.title} className="h-full w-full object-contain p-4" />
            ) : (
              <ImageIcon className="h-16 w-16 text-muted-foreground" />
            )}
            <span className="absolute bottom-3 right-3 flex items-center gap-1 rounded-full bg-black/70 px-2.5 py-1 text-[11px] font-semibold text-white opacity-0 group-hover:opacity-100 transition-opacity">
              <Maximize2 className="h-3 w-3" /> Ver galeria
            </span>
          </button>

          {gallery.length > 1 && (
            <div className="flex gap-2 overflow-x-auto pb-2 scrollbar-hide">
              {gallery.map((img, i) => (
                <button
                  key={i}
                  onClick={() => setSelectedImage(img)}
                  className={`relative h-20 w-20 shrink-0 overflow-hidden rounded-xl border-2 transition-all ${
                    selectedImage === img ? "border-primary shadow-md" : "border-transparent bg-muted/50"
                  }`}
                >
                  <img src={img} alt={`${product.title} ${i + 1}`} className="h-full w-full object-cover" />
                </button>
              ))}
            </div>
          )}
        </div>

        <div className="mt-4 md:mt-0">
          {product.category && (
            <Link to="/categoria/$slug" params={{ slug: product.category.slug }} className="text-xs font-semibold uppercase tracking-wider text-primary">
              {product.category.name}
            </Link>
          )}
          <h1 className="mt-1 text-2xl font-display font-bold leading-tight">{product.title}</h1>
          <div className="mt-3 flex items-center gap-3 flex-wrap">
            <div className="flex flex-col">
              {product.old_price && (
                <span className="text-sm text-muted-foreground line-through decoration-destructive/50">
                  {formatPrice(product.old_price, product.currency)}
                </span>
              )}
              <div className="flex items-center gap-2">
                <span className="text-3xl font-display font-black text-primary">{formatPrice(product.price, product.currency)}</span>
                {product.discount_percentage && (
                  <span className="bg-green-100 text-green-700 px-2 py-0.5 rounded-lg text-xs font-bold">
                    {product.discount_percentage}% OFF
                  </span>
                )}
              </div>
            </div>
            <PriceBadge trend={computeTrend(product.price, history)} />
            {product.free_shipping && (
              <div className="bg-success/10 text-success text-[10px] font-bold uppercase px-2 py-1 rounded-full flex items-center gap-1">
                <ShieldCheck className="h-3 w-3" /> Frete Grátis
              </div>
            )}
          </div>

          <div className="mt-4">
            <TrustBadges />
          </div>

          {offers.length > 0 && (
            <div className="mt-5 rounded-2xl border border-border bg-card p-3">
              <p className="mb-2 text-xs font-semibold uppercase tracking-wider text-muted-foreground flex items-center gap-1">
                <ShieldCheck className="h-3 w-3 text-success" /> Comparador de preços
              </p>
              <div className="space-y-1.5">
                {offers
                  .slice()
                  .sort((a, b) => (a.price ?? Infinity) - (b.price ?? Infinity))
                  .map((o, i) => {
                    const s = detectStore(o.url);
                    return (
                      <a
                        key={o.id}
                        href={o.url}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="flex items-center justify-between gap-2 rounded-xl border border-border px-3 py-2 hover:bg-secondary transition-colors"
                      >
                        <span className="flex items-center gap-2 min-w-0">
                          <span className="h-6 w-6 shrink-0 rounded-md flex items-center justify-center text-[10px] font-bold text-white" style={{ background: s.color }}>
                            {s.name.slice(0, 2).toUpperCase()}
                          </span>
                          <span className="text-sm font-medium truncate">{s.name}</span>
                          {i === 0 && <PriceBadge trend="best" label="Melhor" />}
                        </span>
                        <span className="flex items-center gap-1 text-sm price-text shrink-0">
                          {formatPrice(o.price, o.currency)}
                          <ExternalLink className="h-3 w-3 text-muted-foreground" />
                        </span>
                      </a>
                    );
                  })}
              </div>
            </div>
          )}

          {enrich && (
            <div className="mt-5 space-y-3">
              {enrich.installments && (
                <div className="rounded-2xl border border-border bg-card p-3 flex items-center gap-3">
                  <CreditCard className="h-5 w-5 text-primary shrink-0" />
                  <div className="text-sm">
                    <span className="font-bold">{enrich.installments.quantity}x de {formatPrice(enrich.installments.amount, enrich.currency)}</span>
                    <span className="text-muted-foreground"> {enrich.installments.rate === 0 ? "sem juros" : `com juros`}</span>
                  </div>
                </div>
              )}
              {(enrich.sold_quantity > 0 || enrich.available_quantity > 0) && (
                <div className="flex flex-wrap gap-2 text-xs">
                  {enrich.sold_quantity > 0 && (
                    <span className="inline-flex items-center gap-1 rounded-full bg-secondary px-3 py-1 font-semibold text-secondary-foreground">
                      <CheckCircle2 className="h-3 w-3" /> +{enrich.sold_quantity} vendidos
                    </span>
                  )}
                  {enrich.available_quantity > 0 && (
                    <span className="inline-flex items-center gap-1 rounded-full bg-success/10 px-3 py-1 font-semibold text-success">
                      <Package className="h-3 w-3" /> {enrich.available_quantity} em estoque
                    </span>
                  )}
                  {enrich.condition && (
                    <span className="inline-flex items-center gap-1 rounded-full bg-muted px-3 py-1 font-semibold text-muted-foreground capitalize">
                      {enrich.condition === "new" ? "Novo" : enrich.condition === "used" ? "Usado" : enrich.condition}
                    </span>
                  )}
                </div>
              )}
            </div>
          )}

          {(enrich?.description || product.description) && (
            <div className="mt-5">
              <h2 className="text-lg font-display font-bold mb-2">Descrição do produto</h2>
              <p className="whitespace-pre-line text-sm leading-relaxed text-muted-foreground">
                {enrich?.description || product.description}
              </p>
            </div>
          )}

          {enrich?.attributes?.length > 0 && (
            <div className="mt-5">
              <h2 className="text-lg font-display font-bold mb-2">Características</h2>
              <dl className="rounded-2xl border border-border bg-card divide-y divide-border overflow-hidden">
                {enrich.attributes.map((a: any, i: number) => (
                  <div key={i} className="flex justify-between gap-4 px-3 py-2 text-sm">
                    <dt className="text-muted-foreground">{a.name}</dt>
                    <dd className="font-medium text-right">{a.value}</dd>
                  </div>
                ))}
              </dl>
            </div>
          )}


          <div className="mt-6 flex gap-2 items-stretch">
            <BuyButton href={product.affiliate_url} productId={product.id} />
            <Button
              variant="outline"
              size="lg"
              className="rounded-full h-12 w-12 p-0 shrink-0"
              onClick={() => user ? toggle(product.id) : null}
              asChild={!user}
            >
              {user ? <Heart className={`h-5 w-5 ${fav ? "fill-primary text-primary" : ""}`} /> : (
                <Link to="/login"><Heart className="h-5 w-5" /></Link>
              )}
            </Button>
            {user && (
              <Button
                variant="outline"
                size="lg"
                className="rounded-full h-12 w-12 p-0 shrink-0 border-[#FF6B00] text-[#FF6B00] hover:bg-[#FFF1E6]"
                onClick={() => setShareOpen(true)}
                aria-label="Enviar para um amigo"
              >
                <Send className="h-5 w-5" />
              </Button>
            )}
          </div>

          <p className="mt-3 text-xs text-muted-foreground text-center">
            Você será redirecionado para o site oficial da loja para finalizar a compra.
          </p>
        </div>
      </article>

      <ProductGalleryDialog
        open={galleryOpen}
        onOpenChange={setGalleryOpen}
        startIndex={galleryIndex}
        media={gallery.map<GalleryMedia>((src) => ({
          type: /\.(mp4|webm|mov)(\?|$)/i.test(src) ? "video" : "image",
          src,
        }))}
      />
      
      <section className="px-4 py-8 border-t border-border mt-8 max-w-4xl mx-auto">
        <h2 className="text-xl font-display font-bold mb-6 flex items-center gap-2">
          Comentários e Avaliações
          <span className="text-sm font-normal text-muted-foreground bg-muted px-2 py-0.5 rounded-full">
            {comments.length}
          </span>
        </h2>

        {user ? (
          <form onSubmit={handleCommentSubmit} className="mb-10 bg-muted/30 p-4 rounded-2xl border border-border">
            <div className="flex items-center gap-2 mb-3">
              <span className="text-sm font-medium">Sua nota:</span>
              <div className="flex gap-1">
                {[1, 2, 3, 4, 5].map((s) => (
                  <button
                    key={s}
                    type="button"
                    onClick={() => setRating(s)}
                    className="transition-transform active:scale-90"
                  >
                    <Star className={`h-5 w-5 ${s <= rating ? "fill-primary text-primary" : "text-muted-foreground/30"}`} />
                  </button>
                ))}
              </div>
            </div>
            <Textarea
              value={commentText}
              onChange={(e) => setCommentText(e.target.value)}
              placeholder="O que você achou deste produto?"
              className="min-h-[100px] rounded-xl border-border bg-background focus:ring-primary/20"
            />
            <div className="mt-3 flex justify-end">
              <Button type="submit" disabled={submitting} className="rounded-full px-6">
                {submitting ? "Enviando..." : "Enviar Comentário"}
              </Button>
            </div>
          </form>
        ) : (
          <div className="mb-10 p-6 text-center border-2 border-dashed border-border rounded-2xl">
            <p className="text-muted-foreground mb-4">Você precisa estar logado para avaliar este produto.</p>
            <Button asChild variant="outline" className="rounded-full">
              <Link to="/login">Entrar na minha conta</Link>
            </Button>
          </div>
        )}

        <div className="space-y-6">
          {comments.length === 0 ? (
            <p className="text-center text-muted-foreground py-10 italic">Seja o primeiro a comentar!</p>
          ) : (
            comments.map((comment) => (
              <div 
                key={comment.id} 
                className={`p-5 rounded-2xl border transition-all ${comment.is_promoted ? "border-primary/30 bg-primary/5 shadow-sm" : "border-border bg-card"}`}
              >
                <div className="flex items-start justify-between gap-4">
                  <div className="flex items-center gap-3">
                    <Avatar className="h-10 w-10 border border-border">
                      <AvatarImage src={comment.profile?.avatar_url} />
                      <AvatarFallback className="bg-primary/10 text-primary font-bold">
                        {comment.profile?.display_name?.slice(0, 2).toUpperCase() || "U"}
                      </AvatarFallback>
                    </Avatar>
                    <div>
                      <div className="flex items-center gap-2">
                        <p className="font-bold text-sm">{comment.profile?.display_name || "Usuário"}</p>
                        {comment.is_promoted && (
                          <span className="inline-flex items-center gap-0.5 px-2 py-0.5 rounded-full bg-primary/20 text-[10px] font-bold text-primary uppercase tracking-tighter">
                            <Pin className="h-2 w-2" /> Destaque
                          </span>
                        )}
                      </div>
                      <div className="flex items-center gap-1.5 mt-0.5">
                        <div className="flex gap-0.5">
                          {[1, 2, 3, 4, 5].map((s) => (
                            <Star key={s} className={`h-3 w-3 ${s <= comment.rating ? "fill-primary text-primary" : "text-muted-foreground/20"}`} />
                          ))}
                        </div>
                        <span className="text-[10px] text-muted-foreground">•</span>
                        <time className="text-[10px] text-muted-foreground">
                          {format(new Date(comment.created_at), "dd 'de' MMMM", { locale: ptBR })}
                        </time>
                      </div>
                    </div>
                  </div>

                  {(isAdmin || comment.user_id === user?.id) && (
                    <div className="flex gap-1">
                      {isAdmin && (
                        <Button 
                          variant="ghost" 
                          size="icon" 
                          className={`h-8 w-8 rounded-full ${comment.is_promoted ? "text-primary bg-primary/10" : "text-muted-foreground"}`}
                          onClick={() => handlePromote(comment.id, comment.is_promoted)}
                        >
                          <Pin className="h-4 w-4" />
                        </Button>
                      )}
                      <Button 
                        variant="ghost" 
                        size="icon" 
                        className="h-8 w-8 rounded-full text-muted-foreground hover:text-destructive"
                        onClick={() => handleDeleteComment(comment.id)}
                      >
                        <Trash2 className="h-4 w-4" />
                      </Button>
                    </div>
                  )}
                </div>
                
                <div className="mt-3 text-sm text-foreground/90 leading-relaxed pl-1">
                  {comment.content}
                </div>

                <div className="mt-4 flex items-center gap-4 border-t border-border/40 pt-3">
                  <button className="flex items-center gap-1.5 text-xs font-medium text-muted-foreground hover:text-primary transition-colors">
                    <ThumbsUp className="h-3.5 w-3.5" />
                    Útil ({comment.likes_count || 0})
                  </button>
                </div>
              </div>
            ))
          )}
        </div>
      </section>

      {/* Spacer so content isn't hidden behind fixed buy bar */}
      <div className="h-24" />

      {/* Fixed bottom buy bar */}
      <div className="fixed bottom-0 left-0 right-0 z-40 border-t border-border bg-background/95 backdrop-blur supports-[backdrop-filter]:bg-background/80">
        <div className="mx-auto flex max-w-4xl items-center gap-3 px-4 py-3">
          <div className="flex-1 min-w-0">
            <p className="text-[10px] uppercase tracking-wider text-muted-foreground">Preço final</p>
            <p className="text-lg font-display font-black text-primary truncate">{formatPrice(product.price, product.currency)}</p>
          </div>
          <div className="flex-1">
            <BuyButton href={product.affiliate_url} productId={product.id} label="Comprar agora" />
          </div>
        </div>
      </div>

      <UserPickerDialog
        open={shareOpen}
        onOpenChange={setShareOpen}
        title="Enviar produto para…"
        onPick={async (conversationId, target) => {
          if (!user) return;
          const { error } = await supabase.from("messages").insert({
            conversation_id: conversationId,
            sender_id: user.id,
            content: "",
            attachment_type: "product",
            attachment_url: product.id,
          });
          if (error) toast.error(error.message);
          else toast.success(`Produto enviado para ${target.display_name || "usuário"}`);
        }}
      />
    </>
  );
}
