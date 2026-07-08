import { useEffect, useMemo, useRef, useState } from "react";
import { Crown, Loader2, Search, Check, X, Trash2, PlayCircle, Plus, Minus, MessageCircle, Package, Sparkles, ShoppingBag, Link as LinkIcon, ArrowRight, ChevronLeft, Star, Truck, Copy } from "lucide-react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { useSubscription } from "@/hooks/useSubscription";
import { useServerFn } from "@tanstack/react-start";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
import { Dialog, DialogContent, DialogHeader, DialogTitle, DialogFooter, DialogDescription } from "@/components/ui/dialog";
import { toast } from "sonner";
import {
  fetchMLProduct,
  saveMLProduct,
  deleteMLProduct,
  listMyMLProducts,
  markPremiumTutorialDone,
  requestExtraSlots,
  getPremiumSettings,
  searchMLProducts,
  getMLProductDetail,
} from "@/lib/server-functions";
import { formatPrice } from "@/lib/format";

type ML = any;

const CAROUSEL_SLIDES: { title: string; body: string; icon: any; tint: string }[] = [
  { title: "Vendeu mais que ontem?", body: "Produtos com foto + preço bom convertem até 3× mais.", icon: Sparkles, tint: "from-orange-400 to-pink-500" },
  { title: "Dica do dia", body: "Atualize seus links toda semana — links quebrados perdem comissão.", icon: ShoppingBag, tint: "from-yellow-400 to-orange-500" },
  { title: "Benefício Premium", body: "Seus produtos ganham destaque na home de todos os usuários.", icon: Crown, tint: "from-amber-400 to-yellow-600" },
  { title: "Novidade", body: "Agora você pode pedir slots extras a qualquer momento.", icon: Plus, tint: "from-emerald-400 to-teal-500" },
];

export function VipAffiliateLinks() {
  const { user, profile } = useAuth();
  const { sub, plan, loading: subLoading, reload } = useSubscription();

  // server fns
  const fetchML = useServerFn(fetchMLProduct);
  const saveML = useServerFn(saveMLProduct);
  const deleteML = useServerFn(deleteMLProduct);
  const listML = useServerFn(listMyMLProducts);
  const markDone = useServerFn(markPremiumTutorialDone);
  const reqSlots = useServerFn(requestExtraSlots);
  const getSettings = useServerFn(getPremiumSettings);
  const searchML = useServerFn(searchMLProducts);
  const getMLDetail = useServerFn(getMLProductDetail);

  const [loading, setLoading] = useState(true);
  const [tutorialDone, setTutorialDone] = useState(false);
  const [settings, setSettings] = useState<{ videoUrl: string; whatsapp: string; slotPrice: number }>({ videoUrl: "", whatsapp: "", slotPrice: 4.9 });

  // tutorial flow
  const [understood, setUnderstood] = useState(false);
  const [showConfirm, setShowConfirm] = useState(false);
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const [videoEnded, setVideoEnded] = useState(false);

  // products
  const [products, setProducts] = useState<ML[]>([]);
  const [showList, setShowList] = useState(false);

  // form
  const [shareLink, setShareLink] = useState("");
  const [affLink, setAffLink] = useState("");
  const [preview, setPreview] = useState<ML | null>(null);
  const [busy, setBusy] = useState(false);

  // extra slots
  const [showExtras, setShowExtras] = useState(false);
  const [extraQty, setExtraQty] = useState(1);
  const [payMethod, setPayMethod] = useState<"pix" | "google_play">("pix");
  const [submitting, setSubmitting] = useState(false);

  // carousel
  const [slide, setSlide] = useState(0);

  // ML search (in-app visitor navigation)
  const [searchQuery, setSearchQuery] = useState("");
  const [searching, setSearching] = useState(false);
  const [searchResults, setSearchResults] = useState<any[] | null>(null);
  const [selectedDetail, setSelectedDetail] = useState<any | null>(null);
  const [loadingDetail, setLoadingDetail] = useState(false);
  const [detailImgIdx, setDetailImgIdx] = useState(0);

  const baseSlots = sub?.slots_total ?? 0;
  const extras = (sub as any)?.extra_slots ?? 0;
  const totalSlots = baseSlots + extras;
  const used = products.length;
  const remaining = Math.max(totalSlots - used, 0);
  const noSlots = totalSlots > 0 && remaining === 0;

  useEffect(() => {
    if (!user) return;
    (async () => {
      setLoading(true);
      const [{ data: prof }, { products: list }, cfg] = await Promise.all([
        supabase.from("profiles").select("premium_tutorial_done").eq("id", user.id).maybeSingle(),
        listML().catch(() => ({ products: [] as any[] })),
        getSettings().catch(() => ({ videoUrl: "", whatsapp: "", slotPrice: 4.9 })),
      ]);
      setTutorialDone(!!(prof as any)?.premium_tutorial_done);
      setProducts(list || []);
      setSettings(cfg);
      setLoading(false);
    })();
  }, [user]);

  // carousel autoplay
  useEffect(() => {
    if (!tutorialDone) return;
    const t = setInterval(() => setSlide((s) => (s + 1) % CAROUSEL_SLIDES.length), 5000);
    return () => clearInterval(t);
  }, [tutorialDone]);

  if (subLoading || loading) {
    return (
      <div className="mt-6 rounded-2xl border bg-card p-6 flex items-center justify-center text-muted-foreground">
        <Loader2 className="h-4 w-4 animate-spin mr-2" /> Carregando…
      </div>
    );
  }

  if (!sub || baseSlots < 1) return null;

  const isYouTube = settings.videoUrl.includes("youtube.com") || settings.videoUrl.includes("youtu.be");

  // ---- ACTIONS ----
  const onFetch = async () => {
    if (!shareLink.trim()) { toast.error("Cole o link de compartilhamento"); return; }
    setBusy(true);
    try {
      const p = await fetchML({ data: { url: shareLink.trim() } });
      setPreview(p);
      toast.success("Produto encontrado! Agora cole seu link de afiliado.");
    } catch (e: any) {
      toast.error("❌ " + e.message);
    } finally { setBusy(false); }
  };

  const onSave = async () => {
    if (!preview) return;
    if (!affLink.trim()) { toast.error("Cole seu link de afiliado"); return; }
    setBusy(true);
    try {
      // pick next free slot
      const taken = new Set(products.map((p) => p.slot_number));
      let slot = 1;
      while (taken.has(slot)) slot++;
      const payload = { ...preview, affiliate_link: affLink.trim(), original_affiliate_url: affLink.trim(), slot_number: slot };
      await saveML({ data: payload });
      toast.success("Produto publicado!");
      // refresh list
      const { products: list } = await listML();
      setProducts(list || []);
      // clear
      setShareLink(""); setAffLink(""); setPreview(null);
    } catch (e: any) {
      toast.error(e.message);
    } finally { setBusy(false); }
  };

  const onRemove = async (slot: number) => {
    if (!confirm("Remover este produto?")) return;
    try {
      await deleteML({ data: { slot_number: slot } });
      setProducts((p) => p.filter((x) => x.slot_number !== slot));
      toast.success("Removido");
    } catch (e: any) { toast.error(e.message); }
  };

  const onConfirmYes = async () => {
    try {
      await markDone();
      setTutorialDone(true);
      setShowConfirm(false);
      toast.success("Tudo certo! Vamos começar.");
    } catch (e: any) { toast.error(e.message); }
  };

  const onConfirmNo = () => {
    setShowConfirm(false);
    setUnderstood(false);
    setVideoEnded(false);
    setTimeout(() => { videoRef.current?.play().catch(() => {}); }, 100);
  };

  const onRequestExtras = async () => {
    setSubmitting(true);
    try {
      await reqSlots({ data: { qty: extraQty, payment_method: payMethod } });
      toast.success("Pedido enviado! Liberamos seus slots após a confirmação do pagamento.");
      setShowExtras(false);
      setExtraQty(1);
    } catch (e: any) { toast.error(e.message); }
    finally { setSubmitting(false); }
  };

  const openWhatsapp = () => {
    const num = (settings.whatsapp || "").replace(/\D/g, "");
    if (!num) { toast.error("WhatsApp não configurado"); return; }
    const msg = encodeURIComponent(
      `Olá!\nMeu nome é ${profile?.display_name || "Usuário"}\nID: ${user?.id}\nPlano atual: ${plan?.name || "—"}\nGostaria de contratar um pacote personalizado de espaços para cadastrar produtos.`,
    );
    window.open(`https://wa.me/${num}?text=${msg}`, "_blank");
  };

  // ---- RENDER ----
  return (
    <div className="mt-6 rounded-2xl border border-yellow-300/60 bg-gradient-to-br from-yellow-50 via-white to-orange-50 dark:from-yellow-500/10 dark:via-card dark:to-orange-500/10 p-5 shadow-sm">
      <div className="flex items-center gap-2 mb-1">
        <Crown className="h-5 w-5 text-yellow-500" />
        <h2 className="text-lg font-display font-bold">Meus Links de Afiliado</h2>
      </div>
      <p className="text-xs text-muted-foreground mb-4">
        Plano <span className="font-bold">{plan?.name || "atual"}</span>
      </p>

      {!tutorialDone ? (
        <TutorialBlock
          videoUrl={settings.videoUrl}
          isYouTube={isYouTube}
          videoRef={videoRef}
          videoEnded={videoEnded}
          setVideoEnded={setVideoEnded}
          understood={understood}
          setUnderstood={setUnderstood}
          onContinue={() => setShowConfirm(true)}
        />
      ) : (
        <>
          {/* Carrossel reaproveita o espaço do vídeo */}
          <Carousel index={slide} setIndex={setSlide} />

          {/* Contador */}
          <div className="mt-4 rounded-xl bg-white dark:bg-card border border-orange-200 p-3 flex items-center justify-between">
            <div className="flex items-center gap-2">
              <Package className="h-4 w-4 text-[#FF6B00]" />
              <span className="text-sm font-medium">Produtos disponíveis</span>
            </div>
            <span className="text-base font-black text-[#FF6B00] tabular-nums">{remaining}/{totalSlots}</span>
          </div>

          {/* Busca no Mercado Livre (visitante) */}
          <MLSearchBlock
            query={searchQuery}
            setQuery={setSearchQuery}
            searching={searching}
            results={searchResults}
            onSearch={async () => {
              const q = searchQuery.trim();
              if (q.length < 2) { toast.error("Digite ao menos 2 caracteres"); return; }
              setSearching(true);
              try {
                const r = await searchML({ data: { q, limit: 20 } });
                setSearchResults(r.results || []);
                if (!r.results?.length) toast.info("Nenhum produto encontrado");
              } catch (e: any) {
                toast.error(e.message || "Falha na busca");
              } finally { setSearching(false); }
            }}
            onOpen={async (id: string) => {
              setLoadingDetail(true);
              setDetailImgIdx(0);
              setSelectedDetail({ __loading: true });
              try {
                const d = await getMLDetail({ data: { id } });
                setSelectedDetail(d);
              } catch (e: any) {
                toast.error(e.message || "Falha ao carregar produto");
                setSelectedDetail(null);
              } finally { setLoadingDetail(false); }
            }}
            onClear={() => { setSearchResults(null); setSearchQuery(""); }}
          />


          {/* Cadastro único */}
          {!noSlots ? (
            <div className="mt-4 rounded-2xl border-2 border-dashed border-orange-300 bg-white dark:bg-card p-4 space-y-3">
              <div>
                <Label className="text-xs font-bold flex items-center gap-1">
                  <LinkIcon className="h-3 w-3" /> Link de compartilhamento do produto
                </Label>
                <div className="flex gap-2 mt-1">
                  <Input
                    className="rounded-xl"
                    placeholder="Cole aqui o link do produto…"
                    value={shareLink}
                    onChange={(e) => setShareLink(e.target.value)}
                    disabled={busy || !!preview}
                  />
                  {!preview && (
                    <Button type="button" size="sm" className="rounded-xl shrink-0 bg-[#FF6B00] hover:bg-orange-600" onClick={onFetch} disabled={busy || !shareLink.trim()}>
                      {busy ? <Loader2 className="h-4 w-4 animate-spin" /> : <Search className="h-4 w-4" />}
                    </Button>
                  )}
                </div>
              </div>

              {preview && (
                <>
                  <div className="rounded-xl border bg-orange-50/40 p-3 flex gap-3">
                    {preview.thumbnail && <img src={preview.thumbnail} alt="" className="h-16 w-16 object-contain rounded-lg bg-white" />}
                    <div className="min-w-0 flex-1">
                      <p className="text-sm font-bold line-clamp-2">{preview.title}</p>
                      <p className="text-sm font-black text-[#FF6B00]">{formatPrice(preview.current_price, "BRL")}</p>
                    </div>
                  </div>
                  <div>
                    <Label className="text-xs font-bold flex items-center gap-1">
                      <ShoppingBag className="h-3 w-3" /> Link de afiliado
                    </Label>
                    <div className="flex gap-2 mt-1">
                      <Input
                        className="rounded-xl border-orange-300"
                        placeholder="Cole seu link de comissão…"
                        value={affLink}
                        onChange={(e) => setAffLink(e.target.value)}
                        autoFocus
                      />
                      <Button type="button" size="sm" className="rounded-xl shrink-0 bg-green-600 hover:bg-green-700" onClick={onSave} disabled={busy || !affLink.trim()}>
                        {busy ? <Loader2 className="h-4 w-4 animate-spin" /> : <Check className="h-4 w-4" />}
                      </Button>
                    </div>
                  </div>
                  <Button type="button" variant="ghost" size="sm" className="w-full text-muted-foreground" onClick={() => { setPreview(null); setShareLink(""); setAffLink(""); }}>
                    <X className="h-3 w-3 mr-1" /> Cancelar
                  </Button>
                </>
              )}
            </div>
          ) : (
            <ExtraSlotsBlock
              slotPrice={settings.slotPrice}
              qty={extraQty}
              setQty={setExtraQty}
              payMethod={payMethod}
              setPayMethod={setPayMethod}
              onSubmit={onRequestExtras}
              onWhatsapp={openWhatsapp}
              submitting={submitting}
            />
          )}

          {/* Botão "Produtos cadastrados" */}
          <Button variant="outline" className="mt-4 w-full rounded-full" onClick={() => setShowList(true)}>
            <Package className="h-4 w-4 mr-2" /> Produtos cadastrados ({used})
          </Button>

          {/* Botões secundários */}
          <div className="mt-3 grid grid-cols-2 gap-2">
            <Button variant="outline" size="sm" className="rounded-full" onClick={() => setShowExtras(true)}>
              <Plus className="h-3 w-3 mr-1" /> Mais espaços
            </Button>
            <Button variant="outline" size="sm" className="rounded-full" onClick={openWhatsapp}>
              <MessageCircle className="h-3 w-3 mr-1" /> Muitos espaços
            </Button>
          </div>
        </>
      )}

      {/* Dialog: confirmação dupla */}
      <Dialog open={showConfirm} onOpenChange={setShowConfirm}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Você realmente entendeu todo o processo?</DialogTitle>
            <DialogDescription>
              Se ainda tiver dúvidas, podemos rodar o vídeo de novo — sem problemas.
            </DialogDescription>
          </DialogHeader>
          <DialogFooter className="gap-2">
            <Button variant="outline" onClick={onConfirmNo}>Não, ver de novo</Button>
            <Button className="bg-[#FF6B00] hover:bg-orange-600" onClick={onConfirmYes}>Sim, entendi</Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Dialog: lista de produtos */}
      <Dialog open={showList} onOpenChange={setShowList}>
        <DialogContent className="max-h-[80vh] overflow-y-auto">
          <DialogHeader>
            <DialogTitle className="flex items-center gap-2">
              <Package className="h-4 w-4" /> Produtos cadastrados
            </DialogTitle>
          </DialogHeader>
          {products.length === 0 ? (
            <p className="text-sm text-muted-foreground py-8 text-center">Nenhum produto ainda. Cadastre o primeiro!</p>
          ) : (
            <div className="space-y-2">
              {products.map((p) => (
                <div key={p.slot_number} className="rounded-xl bg-green-50 border border-green-200 p-2 flex items-center gap-2">
                  {p.thumbnail && <img src={p.thumbnail} className="h-10 w-10 object-contain rounded bg-white" />}
                  <div className="flex-1 min-w-0">
                    <p className="text-xs font-bold line-clamp-1">{p.title}</p>
                    <p className="text-xs text-[#FF6B00] font-black">{formatPrice(p.current_price, "BRL")}</p>
                  </div>
                  <Button size="icon" variant="ghost" className="h-7 w-7" onClick={() => onRemove(p.slot_number)} aria-label="Remover">
                    <Trash2 className="h-3.5 w-3.5 text-destructive" />
                  </Button>
                </div>
              ))}
            </div>
          )}
        </DialogContent>
      </Dialog>

      {/* Dialog: comprar slots extras */}
      <Dialog open={showExtras} onOpenChange={setShowExtras}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Adicionar mais espaços</DialogTitle>
            <DialogDescription>R$ {settings.slotPrice.toFixed(2).replace(".", ",")} por slot adicional.</DialogDescription>
          </DialogHeader>
          <ExtraSlotsBlock
            slotPrice={settings.slotPrice}
            qty={extraQty}
            setQty={setExtraQty}
            payMethod={payMethod}
            setPayMethod={setPayMethod}
            onSubmit={onRequestExtras}
            onWhatsapp={openWhatsapp}
            submitting={submitting}
          />
        </DialogContent>
      </Dialog>
    </div>
  );
}

// ---------- subcomponents ----------

function TutorialBlock({
  videoUrl, isYouTube, videoRef, videoEnded, setVideoEnded, understood, setUnderstood, onContinue,
}: any) {
  return (
    <div className="space-y-3">
      <div className="rounded-2xl overflow-hidden bg-black aspect-video relative">
        {videoUrl ? (
          isYouTube ? (
            <iframe
              src={videoUrl + (videoUrl.includes("?") ? "&" : "?") + "rel=0"}
              className="absolute inset-0 w-full h-full"
              allow="autoplay; encrypted-media"
              allowFullScreen
              onLoad={() => {/* YouTube doesn't fire ended on iframe easily; allow manual confirm */}}
            />
          ) : (
            <video
              ref={videoRef}
              src={videoUrl}
              controls
              playsInline
              className="absolute inset-0 w-full h-full"
              onEnded={() => setVideoEnded(true)}
            />
          )
        ) : (
          <div className="absolute inset-0 grid place-items-center text-white/70 text-xs">
            <div className="flex flex-col items-center gap-2">
              <PlayCircle className="h-10 w-10" />
              <span>Vídeo será disponibilizado em breve.</span>
            </div>
          </div>
        )}
      </div>

      <div className="rounded-xl bg-yellow-100/60 dark:bg-yellow-500/10 border border-yellow-300 p-3 text-xs space-y-1">
        <p className="font-bold">📚 Antes de cadastrar, assista o vídeo:</p>
        <p>• Como pegar o link de compartilhamento</p>
        <p>• Como copiar corretamente</p>
        <p>• Como obter o link de afiliado</p>
        <p>• Como cadastrar — são <strong>2 links</strong></p>
      </div>

      <label className={`flex items-center gap-3 rounded-xl border-2 p-3 cursor-pointer transition ${understood ? "border-green-400 bg-green-50" : "border-border bg-card"} ${(!videoEnded && !isYouTube) ? "opacity-50 cursor-not-allowed" : ""}`}>
        <Checkbox
          checked={understood}
          onCheckedChange={(c) => setUnderstood(!!c)}
          disabled={!videoEnded && !isYouTube}
        />
        <span className="text-sm font-medium">Entendi o funcionamento.</span>
      </label>

      <Button
        className="w-full rounded-full bg-[#FF6B00] hover:bg-orange-600"
        disabled={!understood}
        onClick={onContinue}
      >
        Continuar <ArrowRight className="h-4 w-4 ml-1" />
      </Button>
      {!videoEnded && !isYouTube && (
        <p className="text-[11px] text-center text-muted-foreground">Assista o vídeo até o fim para liberar.</p>
      )}
    </div>
  );
}

function Carousel({ index, setIndex }: { index: number; setIndex: (n: number) => void }) {
  const s = CAROUSEL_SLIDES[index];
  const Icon = s.icon;
  return (
    <div className={`rounded-2xl p-4 bg-gradient-to-br ${s.tint} text-white relative overflow-hidden`}>
      <div className="flex items-start gap-3">
        <div className="rounded-xl bg-white/20 p-2"><Icon className="h-5 w-5" /></div>
        <div className="flex-1 min-w-0">
          <p className="font-bold text-sm">{s.title}</p>
          <p className="text-xs opacity-90 mt-0.5">{s.body}</p>
        </div>
      </div>
      <div className="flex gap-1 mt-3 justify-center">
        {CAROUSEL_SLIDES.map((_, i) => (
          <button
            key={i}
            onClick={() => setIndex(i)}
            className={`h-1.5 rounded-full transition-all ${i === index ? "w-6 bg-white" : "w-1.5 bg-white/50"}`}
            aria-label={`Slide ${i + 1}`}
          />
        ))}
      </div>
    </div>
  );
}

function ExtraSlotsBlock({ slotPrice, qty, setQty, payMethod, setPayMethod, onSubmit, onWhatsapp, submitting }: any) {
  const total = (slotPrice * qty).toFixed(2).replace(".", ",");
  return (
    <div className="mt-4 rounded-2xl border border-orange-300 bg-orange-50/50 dark:bg-orange-500/5 p-4 space-y-3">
      <p className="text-sm font-bold text-center">Você atingiu o limite do seu plano.</p>
      <p className="text-xs text-center text-muted-foreground">Adicione mais espaços para continuar.</p>

      <div className="flex items-center justify-center gap-3">
        <Button size="icon" variant="outline" className="rounded-full h-10 w-10" onClick={() => setQty(Math.max(1, qty - 1))}>
          <Minus className="h-4 w-4" />
        </Button>
        <div className="text-center min-w-[80px]">
          <div className="text-2xl font-black tabular-nums">+{qty}</div>
          <div className="text-[10px] text-muted-foreground">slot{qty > 1 ? "s" : ""}</div>
        </div>
        <Button size="icon" variant="outline" className="rounded-full h-10 w-10" onClick={() => setQty(Math.min(500, qty + 1))}>
          <Plus className="h-4 w-4" />
        </Button>
      </div>

      <div className="text-center text-lg font-black text-[#FF6B00]">R$ {total}</div>

      <div className="grid grid-cols-2 gap-2">
        <Button
          variant={payMethod === "pix" ? "default" : "outline"}
          size="sm" className="rounded-full"
          onClick={() => setPayMethod("pix")}
        >Pix</Button>
        <Button
          variant={payMethod === "google_play" ? "default" : "outline"}
          size="sm" className="rounded-full"
          onClick={() => setPayMethod("google_play")}
        >Google Play</Button>
      </div>

      <Button className="w-full rounded-full bg-[#FF6B00] hover:bg-orange-600" onClick={onSubmit} disabled={submitting}>
        {submitting ? <Loader2 className="h-4 w-4 animate-spin mr-2" /> : null}
        Confirmar pedido
      </Button>

      <Button variant="ghost" size="sm" className="w-full text-xs" onClick={onWhatsapp}>
        <MessageCircle className="h-3 w-3 mr-1" /> Preciso de muitos espaços
      </Button>
    </div>
  );
}
