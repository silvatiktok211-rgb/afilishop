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
import { Switch } from "@/components/ui/switch";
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
  const [helpPanelEnabled, setHelpPanelEnabled] = useState(true);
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

  // Wizard passo-a-passo (fluxo guiado dentro do dialog)
  type WizardStep = "detail" | "share" | "imported" | "affiliate";
  const [wizardStep, setWizardStep] = useState<WizardStep>("detail");
  const [wizardShareLink, setWizardShareLink] = useState("");
  const [wizardAffLink, setWizardAffLink] = useState("");
  const [wizardBusy, setWizardBusy] = useState(false);

  // Persistência simples (arquitetura pronta para retomada futura — não usada agora)
  useEffect(() => {
    if (!user?.id || !selectedDetail || selectedDetail.__loading) return;
    try {
      window.localStorage.setItem(
        `afilishop:vip-wizard:${user.id}`,
        JSON.stringify({
          step: wizardStep,
          productId: selectedDetail?.id,
          shareLink: wizardShareLink,
          affLink: wizardAffLink,
          ts: Date.now(),
        }),
      );
    } catch {}
  }, [wizardStep, wizardShareLink, wizardAffLink, selectedDetail, user?.id]);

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
      const [{ data: prof }, { data: prefs }, { products: list }, cfg] = await Promise.all([
        supabase.from("profiles").select("premium_tutorial_done").eq("id", user.id).maybeSingle(),
        (supabase as any).from("user_app_preferences").select("vip_affiliate_help_enabled").eq("user_id", user.id).maybeSingle(),
        listML().catch(() => ({ products: [] as any[] })),
        getSettings().catch(() => ({ videoUrl: "", whatsapp: "", slotPrice: 4.9 })),
      ]);
      const done = !!(prof as any)?.premium_tutorial_done;
      setTutorialDone(done);
      const storedHelp = window.localStorage.getItem(`afilishop:vip-affiliate-help:${user.id}`);
      setHelpPanelEnabled(
        typeof (prefs as any)?.vip_affiliate_help_enabled === "boolean"
          ? (prefs as any).vip_affiliate_help_enabled
          : storedHelp == null ? !done : storedHelp === "true",
      );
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
  const showFirstTimeTutorial = helpPanelEnabled && !tutorialDone;
  const showReplayHelp = helpPanelEnabled && tutorialDone;

  const saveHelpPanelPreference = async (enabled: boolean) => {
    setHelpPanelEnabled(enabled);
    if (user?.id) window.localStorage.setItem(`afilishop:vip-affiliate-help:${user.id}`, String(enabled));
    if (!enabled) {
      setShowConfirm(false);
      setUnderstood(false);
      setVideoEnded(false);
    }
    if (user?.id) {
      const { error } = await (supabase as any)
        .from("user_app_preferences")
        .upsert({ user_id: user.id, vip_affiliate_help_enabled: enabled, updated_at: new Date().toISOString() }, { onConflict: "user_id" });
      if (error) toast.error("Não foi possível salvar essa preferência");
    }
  };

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
      await saveHelpPanelPreference(false);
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

      <div className="mb-4 flex items-center justify-between gap-3 rounded-xl border bg-white/80 dark:bg-card px-3 py-2">
        <Label htmlFor="vip-help-panel" className="text-xs font-semibold leading-snug">
          Vídeo explicativo e instruções
        </Label>
        <Switch
          id="vip-help-panel"
          checked={helpPanelEnabled}
          onCheckedChange={(checked) => { void saveHelpPanelPreference(checked); }}
          aria-label="Ativar vídeo explicativo e instruções"
        />
      </div>

      {showFirstTimeTutorial ? (
        <TutorialBlock
          videoUrl={settings.videoUrl}
          isYouTube={isYouTube}
          videoRef={videoRef}
          videoEnded={videoEnded}
          setVideoEnded={setVideoEnded}
          understood={understood}
          setUnderstood={setUnderstood}
          onContinue={() => setShowConfirm(true)}
          confirmationRequired
        />
      ) : (
        <>
          {showReplayHelp && (
            <div className="mb-4">
              <TutorialBlock
                videoUrl={settings.videoUrl}
                isYouTube={isYouTube}
                videoRef={videoRef}
                videoEnded={videoEnded}
                setVideoEnded={setVideoEnded}
                understood={true}
                setUnderstood={() => {}}
                onContinue={() => {}}
                confirmationRequired={false}
              />
            </div>
          )}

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
                // Detect if the user pasted a URL / MLB id / short link — extract the ad code
                // from any format: /p/MLB..., ?item_id=MLB..., wid=MLB..., meli.la/...
                const looksLikeUrl = /^https?:\/\//i.test(q);
                const looksLikeMLB = /MLB-?\d{6,15}/i.test(q) || /^\d{6,15}$/.test(q);
                if (looksLikeUrl || looksLikeMLB) {
                  const p: any = await fetchML({ data: { url: q } });
                  // Show a single enriched result with photo + description in the listing
                  setSearchResults([{
                    id: p.ml_item_id,
                    title: p.title,
                    price: p.current_price,
                    original_price: p.original_price,
                    currency: "BRL",
                    thumbnail: p.thumbnail,
                    permalink: p.permalink,
                    free_shipping: p.free_shipping,
                    sold_quantity: 0,
                    condition: null,
                    rating: null,
                    rating_count: null,
                    description: (p.description || "").trim(),
                  }]);
                  toast.success("Anúncio identificado pelo link");
                } else {
                  const r = await searchML({ data: { q, limit: 20 } });
                  setSearchResults(r.results || []);
                  if (!r.results?.length) toast.info("Nenhum produto encontrado");
                }
              } catch (e: any) {
                toast.error(e.message || "Falha na busca");
              } finally { setSearching(false); }
            }}
            onOpen={async (id: string) => {
              setLoadingDetail(true);
              setDetailImgIdx(0);
              setSelectedDetail({ __loading: true });
              setWizardStep("detail");
              setWizardShareLink("");
              setWizardAffLink("");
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

      {/* Dialog: wizard passo-a-passo (detalhe → compartilhar → importado → afiliado) */}
      <Dialog open={!!selectedDetail} onOpenChange={(o) => { if (!o) { setSelectedDetail(null); setWizardStep("detail"); setWizardShareLink(""); setWizardAffLink(""); } }}>
        <DialogContent className="max-h-[90vh] overflow-y-auto max-w-lg">
          {loadingDetail || selectedDetail?.__loading ? (
            <div className="py-16 flex items-center justify-center text-muted-foreground">
              <Loader2 className="h-5 w-5 animate-spin mr-2" /> Carregando produto…
            </div>
          ) : selectedDetail ? (
            <>
              <DialogHeader>
                <DialogTitle className="text-base line-clamp-2 pr-6">{selectedDetail.title}</DialogTitle>
                <DialogDescription className="sr-only">Fluxo guiado de cadastro do produto</DialogDescription>
              </DialogHeader>

              {/* Indicador de etapas */}
              <div className="flex items-center justify-between gap-1 mb-1">
                {(["detail","share","imported","affiliate"] as const).map((s, i) => {
                  const order = ["detail","share","imported","affiliate"] as const;
                  const activeIdx = order.indexOf(wizardStep);
                  const done = i < activeIdx;
                  const active = i === activeIdx;
                  return (
                    <div key={s} className="flex items-center flex-1 last:flex-none">
                      <div className={`h-6 w-6 rounded-full text-[10px] font-black grid place-items-center transition ${done ? "bg-green-500 text-white" : active ? "bg-[#FF6B00] text-white" : "bg-muted text-muted-foreground"}`}>
                        {done ? <Check className="h-3 w-3" /> : i + 1}
                      </div>
                      {i < 3 && <div className={`h-0.5 flex-1 mx-1 rounded-full ${done ? "bg-green-500" : "bg-muted"}`} />}
                    </div>
                  );
                })}
              </div>

              {/* ETAPA 1 — DETALHES */}
              {wizardStep === "detail" && (
                <>
                  {selectedDetail.pictures?.length > 0 && (
                    <div className="space-y-2">
                      <div className="aspect-square bg-white rounded-xl overflow-hidden border flex items-center justify-center">
                        <img
                          src={selectedDetail.pictures[detailImgIdx] || selectedDetail.thumbnail}
                          alt={selectedDetail.title}
                          className="max-w-full max-h-full object-contain"
                        />
                      </div>
                      {selectedDetail.pictures.length > 1 && (
                        <div className="flex gap-1.5 overflow-x-auto pb-1">
                          {selectedDetail.pictures.slice(0, 12).map((src: string, i: number) => (
                            <button
                              key={i}
                              onClick={() => setDetailImgIdx(i)}
                              className={`shrink-0 h-14 w-14 rounded-lg border-2 overflow-hidden bg-white ${i === detailImgIdx ? "border-[#FF6B00]" : "border-border"}`}
                            >
                              <img src={src} className="h-full w-full object-contain" />
                            </button>
                          ))}
                        </div>
                      )}
                    </div>
                  )}

                  <div className="space-y-1">
                    {selectedDetail.original_price && selectedDetail.original_price > selectedDetail.price && (
                      <p className="text-xs text-muted-foreground line-through">
                        {formatPrice(selectedDetail.original_price, selectedDetail.currency)}
                      </p>
                    )}
                    <p className="text-2xl font-black text-[#FF6B00]">
                      {formatPrice(selectedDetail.price, selectedDetail.currency)}
                    </p>
                    {selectedDetail.installments && (
                      <p className="text-[11px] text-muted-foreground">
                        em <strong>{selectedDetail.installments.quantity}x</strong> de {formatPrice(selectedDetail.installments.amount, selectedDetail.currency)}
                        {selectedDetail.installments.rate === 0 ? " sem juros" : ""}
                      </p>
                    )}
                    <div className="flex flex-wrap gap-2 text-xs text-muted-foreground">
                      {selectedDetail.free_shipping && (
                        <span className="inline-flex items-center gap-1 text-green-600 font-semibold">
                          <Truck className="h-3 w-3" /> Frete grátis
                        </span>
                      )}
                      {selectedDetail.sold_quantity > 0 && (
                        <span>{selectedDetail.sold_quantity}+ vendidos</span>
                      )}
                      {selectedDetail.rating != null && (
                        <span className="inline-flex items-center gap-0.5">
                          <Star className="h-3 w-3 fill-yellow-400 text-yellow-400" />
                          {Number(selectedDetail.rating).toFixed(1)}
                          {selectedDetail.rating_count ? ` (${selectedDetail.rating_count})` : ""}
                        </span>
                      )}
                      {selectedDetail.condition && (
                        <span className="capitalize">{selectedDetail.condition === "new" ? "Novo" : selectedDetail.condition}</span>
                      )}
                    </div>
                  </div>

                  {selectedDetail.description && (
                    <div>
                      <p className="text-xs font-bold mb-1">Descrição</p>
                      <p className="text-xs text-muted-foreground whitespace-pre-line line-clamp-[8]">
                        {selectedDetail.description}
                      </p>
                    </div>
                  )}

                  <div className="sticky bottom-0 -mx-6 -mb-6 px-6 py-3 bg-background border-t">
                    <Button
                      className="w-full rounded-full bg-[#FF6B00] hover:bg-orange-600 font-bold"
                      onClick={() => setWizardStep("share")}
                    >
                      Continuar <ArrowRight className="h-4 w-4 ml-1" />
                    </Button>
                  </div>
                </>
              )}

              {/* ETAPA 2 — COPIAR LINK DE COMPARTILHAMENTO */}
              {wizardStep === "share" && (
                <div className="space-y-3">
                  <div className="rounded-2xl bg-orange-50 border border-orange-200 p-4 space-y-2">
                    <p className="text-sm font-bold flex items-center gap-1 text-[#FF6B00]">
                      <Copy className="h-4 w-4" /> Copie o link de compartilhamento
                    </p>
                    <ol className="text-xs text-zinc-700 space-y-1 list-decimal pl-5">
                      <li>Vamos abrir o produto no Mercado Livre.</li>
                      <li>Toque no ícone <strong>Compartilhar</strong> — fica logo abaixo do ícone de coração ❤️.</li>
                      <li>Escolha <strong>Copiar link</strong>.</li>
                      <li>Volte ao AfiliShop e cole abaixo.</li>
                    </ol>
                    {/* Ilustração simples do botão compartilhar */}
                    <div className="mt-2 rounded-xl bg-white border p-3 flex items-center justify-center gap-6 text-[10px] text-muted-foreground">
                      <div className="flex flex-col items-center gap-1">
                        <div className="h-8 w-8 rounded-full bg-red-50 border grid place-items-center">❤️</div>
                        <span>Favoritar</span>
                      </div>
                      <ArrowRight className="h-4 w-4 text-[#FF6B00] rotate-90" />
                      <div className="flex flex-col items-center gap-1">
                        <div className="h-8 w-8 rounded-full bg-orange-50 border-2 border-[#FF6B00] grid place-items-center animate-pulse">
                          <ArrowRight className="h-4 w-4 -rotate-45 text-[#FF6B00]" />
                        </div>
                        <span className="font-bold text-[#FF6B00]">Compartilhar</span>
                      </div>
                    </div>
                  </div>

                  <Button
                    variant="outline"
                    className="w-full rounded-full"
                    onClick={() => selectedDetail.permalink && window.open(selectedDetail.permalink, "_blank", "noopener")}
                  >
                    Abrir produto no Mercado Livre <ArrowRight className="h-4 w-4 ml-1" />
                  </Button>

                  <div>
                    <Label className="text-xs font-bold flex items-center gap-1">
                      <LinkIcon className="h-3 w-3" /> Cole aqui o link de compartilhamento
                    </Label>
                    <Input
                      className="rounded-xl mt-1"
                      placeholder="https://mercadolivre.com/..."
                      value={wizardShareLink}
                      onChange={(e) => setWizardShareLink(e.target.value)}
                      disabled={wizardBusy}
                    />
                  </div>

                  <div className="grid grid-cols-2 gap-2">
                    <Button variant="ghost" className="rounded-full" onClick={() => setWizardStep("detail")} disabled={wizardBusy}>
                      <ChevronLeft className="h-4 w-4 mr-1" /> Voltar
                    </Button>
                    <Button
                      className="rounded-full bg-[#FF6B00] hover:bg-orange-600 font-bold"
                      disabled={wizardBusy || !wizardShareLink.trim()}
                      onClick={async () => {
                        setWizardBusy(true);
                        try {
                          const p: any = await fetchML({ data: { url: wizardShareLink.trim() } });
                          setPreview(p);
                          setWizardStep("imported");
                          toast.success("Produto importado!");
                        } catch (e: any) {
                          toast.error(e.message || "Falha ao importar");
                        } finally { setWizardBusy(false); }
                      }}
                    >
                      {wizardBusy ? <Loader2 className="h-4 w-4 animate-spin" /> : <>Importar <ArrowRight className="h-4 w-4 ml-1" /></>}
                    </Button>
                  </div>
                </div>
              )}

              {/* ETAPA 3 — IMPORTADO COM SUCESSO */}
              {wizardStep === "imported" && preview && (
                <div className="space-y-3">
                  <div className="rounded-2xl bg-green-50 border-2 border-green-300 p-4 text-center space-y-1">
                    <div className="h-12 w-12 rounded-full bg-green-500 text-white grid place-items-center mx-auto">
                      <Check className="h-6 w-6" />
                    </div>
                    <p className="text-sm font-black text-green-700">Produto importado com sucesso!</p>
                  </div>

                  <div className="rounded-xl border bg-white p-3 flex gap-3">
                    {preview.thumbnail && <img src={preview.thumbnail} alt="" className="h-16 w-16 object-contain rounded-lg bg-white border" />}
                    <div className="min-w-0 flex-1">
                      <p className="text-sm font-bold line-clamp-2">{preview.title}</p>
                      <p className="text-sm font-black text-[#FF6B00]">{formatPrice(preview.current_price, "BRL")}</p>
                    </div>
                  </div>

                  <div className="rounded-xl bg-blue-50 border border-blue-200 p-3 text-xs text-zinc-700 space-y-1">
                    <p className="font-bold">Próximo passo:</p>
                    <p>Vamos abrir o Mercado Livre no mesmo produto. Entre na sua conta de <strong>Afiliado</strong>, gere o link de comissão e volte aqui para colar.</p>
                  </div>

                  <Button
                    className="w-full rounded-full bg-[#FF6B00] hover:bg-orange-600 font-bold"
                    onClick={() => {
                      const id = preview?.ml_item_id || selectedDetail?.id;
                      const permalink = preview?.permalink || selectedDetail?.permalink;
                      // Tenta deep link do app oficial; cai para navegador
                      if (id) {
                        try { window.location.href = `mercadolibre://item/${id}`; } catch {}
                      }
                      setTimeout(() => {
                        if (permalink) window.open(permalink, "_blank", "noopener");
                      }, 350);
                    }}
                  >
                    Abrir Mercado Livre <ArrowRight className="h-4 w-4 ml-1" />
                  </Button>

                  <Button
                    variant="outline"
                    className="w-full rounded-full"
                    onClick={() => setWizardStep("affiliate")}
                  >
                    Já gerei o link, continuar
                  </Button>
                </div>
              )}

              {/* ETAPA 4 — COLAR LINK DE AFILIADO E PUBLICAR */}
              {wizardStep === "affiliate" && preview && (
                <div className="space-y-3">
                  <div className="rounded-xl border bg-white p-3 flex gap-3">
                    {preview.thumbnail && <img src={preview.thumbnail} alt="" className="h-14 w-14 object-contain rounded-lg bg-white border" />}
                    <div className="min-w-0 flex-1">
                      <p className="text-xs font-bold line-clamp-2">{preview.title}</p>
                      <p className="text-xs font-black text-[#FF6B00]">{formatPrice(preview.current_price, "BRL")}</p>
                    </div>
                  </div>

                  <div>
                    <Label className="text-xs font-bold flex items-center gap-1">
                      <ShoppingBag className="h-3 w-3" /> Cole seu link de afiliado
                    </Label>
                    <Input
                      className="rounded-xl border-orange-300 mt-1"
                      placeholder="Cole seu link de comissão do Mercado Livre…"
                      value={wizardAffLink}
                      onChange={(e) => setWizardAffLink(e.target.value)}
                      autoFocus
                      disabled={wizardBusy}
                    />
                  </div>

                  <div className="grid grid-cols-2 gap-2">
                    <Button variant="ghost" className="rounded-full" onClick={() => setWizardStep("imported")} disabled={wizardBusy}>
                      <ChevronLeft className="h-4 w-4 mr-1" /> Voltar
                    </Button>
                    <Button
                      className="rounded-full bg-green-600 hover:bg-green-700 font-bold"
                      disabled={wizardBusy || !wizardAffLink.trim()}
                      onClick={async () => {
                        setWizardBusy(true);
                        try {
                          const taken = new Set(products.map((p) => p.slot_number));
                          let slot = 1;
                          while (taken.has(slot)) slot++;
                          const payload = { ...preview, affiliate_link: wizardAffLink.trim(), original_affiliate_url: wizardAffLink.trim(), slot_number: slot };
                          await saveML({ data: payload });
                          toast.success("Produto publicado!");
                          const { products: list } = await listML();
                          setProducts(list || []);
                          try { if (user?.id) window.localStorage.removeItem(`afilishop:vip-wizard:${user.id}`); } catch {}
                          setPreview(null);
                          setWizardShareLink("");
                          setWizardAffLink("");
                          setWizardStep("detail");
                          setSelectedDetail(null);
                        } catch (e: any) {
                          toast.error(e.message || "Falha ao publicar");
                        } finally { setWizardBusy(false); }
                      }}
                    >
                      {wizardBusy ? <Loader2 className="h-4 w-4 animate-spin" /> : <>Publicar <Check className="h-4 w-4 ml-1" /></>}
                    </Button>
                  </div>
                </div>
              )}
            </>
          ) : null}
        </DialogContent>
      </Dialog>
    </div>
  );
}

function MLSearchBlock({ query, setQuery, searching, results, onSearch, onOpen, onClear }: any) {
  return (
    <div className="mt-4 rounded-2xl border bg-white dark:bg-card p-3 space-y-3">
      <div className="flex items-center gap-2">
        <div className="relative flex-1">
          <Search className="h-4 w-4 absolute left-3 top-1/2 -translate-y-1/2 text-muted-foreground" />
          <Input
            className="rounded-full pl-9"
            placeholder="Buscar por nome ou colar link/ID do Mercado Livre..."
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            onKeyDown={(e) => { if (e.key === "Enter") onSearch(); }}
            disabled={searching}
          />
        </div>
        <Button
          type="button"
          size="sm"
          className="rounded-full shrink-0 bg-[#FF6B00] hover:bg-orange-600"
          onClick={onSearch}
          disabled={searching || query.trim().length < 2}
        >
          {searching ? <Loader2 className="h-4 w-4 animate-spin" /> : "Buscar"}
        </Button>
      </div>

      {results && (
        <>
          <div className="flex items-center justify-between text-[11px] text-muted-foreground">
            <span>{results.length} resultado{results.length === 1 ? "" : "s"}</span>
            <button className="underline" onClick={onClear}>Limpar</button>
          </div>
          <div className="space-y-2 max-h-[380px] overflow-y-auto pr-1">
            {results.map((r: any) => (
              <button
                key={r.id}
                onClick={() => onOpen(r.id)}
                className="w-full text-left rounded-xl border bg-card hover:bg-orange-50/40 dark:hover:bg-orange-500/5 transition p-2 flex gap-3"
              >
                {r.thumbnail && (
                  <img src={r.thumbnail} alt="" className="h-16 w-16 object-contain rounded-lg bg-white shrink-0" />
                )}
                <div className="min-w-0 flex-1">
                  <p className="text-xs font-semibold line-clamp-2">{r.title}</p>
                  <p className="text-sm font-black text-[#FF6B00] mt-0.5">{formatPrice(r.price, r.currency)}</p>
                  <div className="flex flex-wrap gap-x-2 gap-y-0.5 text-[10px] text-muted-foreground mt-0.5">
                    {r.free_shipping && (
                      <span className="inline-flex items-center gap-0.5 text-green-600 font-semibold">
                        <Truck className="h-2.5 w-2.5" /> Frete grátis
                      </span>
                    )}
                    {r.rating != null && (
                      <span className="inline-flex items-center gap-0.5">
                        <Star className="h-2.5 w-2.5 fill-yellow-400 text-yellow-400" />
                        {Number(r.rating).toFixed(1)}
                        {r.rating_count ? ` (${r.rating_count})` : ""}
                      </span>
                    )}
                    {r.sold_quantity > 0 && <span>{r.sold_quantity}+ vend.</span>}
                  </div>
                  {r.description && (
                    <p className="text-[11px] text-muted-foreground mt-1 line-clamp-3 leading-snug">
                      {r.description}
                    </p>
                  )}
                </div>
              </button>
            ))}
          </div>
        </>
      )}
    </div>
  );
}


// ---------- subcomponents ----------

function TutorialBlock({
  videoUrl, isYouTube, videoRef, videoEnded, setVideoEnded, understood, setUnderstood, onContinue, confirmationRequired = true,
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

      {confirmationRequired && (
        <>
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
        </>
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
