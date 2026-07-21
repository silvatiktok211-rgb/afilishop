import { useEffect, useRef, useState } from "react";
import { useServerFn } from "@tanstack/react-start";
import {
  assistantGetUsage,
  assistantSearch,
  assistantSelectProduct,
  assistantValidateAffiliate,
  assistantPublish,
  assistantChat,
} from "@/lib/server-functions";
import { Bot, Send, Crown, Link2, Clipboard, Check, Loader2, Rocket, ShieldCheck, Star, Truck } from "lucide-react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";

function AiAvatar({ url, size = "md" }: { url: string; size?: "sm" | "md" }) {
  const dim = size === "sm" ? "h-7 w-7" : "h-10 w-10";
  const icon = size === "sm" ? "h-4 w-4" : "h-5 w-5";
  if (url) {
    return (
      <div className={`${dim} rounded-full overflow-hidden shadow-md shadow-orange-500/30 shrink-0 bg-white`}>
        <img src={url} alt="Assistente" className="h-full w-full object-cover" />
      </div>
    );
  }
  return (
    <div className={`${dim} rounded-full bg-gradient-to-br from-[#FF6B00] to-orange-500 flex items-center justify-center shadow-md shadow-orange-500/30 shrink-0`}>
      <Bot className={`${icon} text-white`} />
    </div>
  );
}

type SearchResult = {
  id: string;
  title: string;
  description?: string;
  price: number;
  original_price: number | null;
  thumbnail: string;
  permalink: string;
  free_shipping: boolean;
  sold_quantity: number;
  rating: number | null;
  rating_count: number | null;
  seller: string | null;
};

type ChatMsg =
  | { id: string; role: "assistant"; text: string }
  | { id: string; role: "user"; text: string }
  | { id: string; role: "results"; results: SearchResult[]; selectedId?: string };

type Stage = "greeting" | "searching" | "results" | "ask_affiliate" | "validating" | "ready" | "publishing" | "done" | "limit";

const brl = (n: number) =>
  Number(n || 0).toLocaleString("pt-BR", { style: "currency", currency: "BRL" });

function uid() {
  return Math.random().toString(36).slice(2, 10);
}

export function VipAssistant() {
  const getUsage = useServerFn(assistantGetUsage);
  const search = useServerFn(assistantSearch);
  const selectProduct = useServerFn(assistantSelectProduct);
  const validate = useServerFn(assistantValidateAffiliate);
  const publish = useServerFn(assistantPublish);
  const chat = useServerFn(assistantChat);

  const [messages, setMessages] = useState<ChatMsg[]>([]);
  const [input, setInput] = useState("");
  const [affiliate, setAffiliate] = useState("");
  const [stage, setStage] = useState<Stage>("greeting");
  const [pendingId, setPendingId] = useState<string | null>(null);
  const [selectedProduct, setSelectedProduct] = useState<SearchResult | null>(null);
  const [usage, setUsage] = useState<{ used: number; limit: number; remaining: number } | null>(null);
  const [loading, setLoading] = useState(false);
  const [checklist, setChecklist] = useState({
    found: false,
    category: false,
    prepared: false,
    ready: false,
  });
  const scrollRef = useRef<HTMLDivElement>(null);
  const [avatarUrl, setAvatarUrl] = useState<string>("");

  useEffect(() => {
    supabase
      .from("site_settings")
      .select("value")
      .eq("key", "ai_assistant_avatar_url")
      .maybeSingle()
      .then(({ data }) => {
        if (data?.value && typeof data.value === "string") setAvatarUrl(data.value);
      });
  }, []);

  const pushAssistant = (text: string) =>
    setMessages((m) => [...m, { id: uid(), role: "assistant", text }]);
  const pushUser = (text: string) =>
    setMessages((m) => [...m, { id: uid(), role: "user", text }]);

  // Greeting on mount + fetch usage
  useEffect(() => {
    (async () => {
      try {
        const u: any = await getUsage();
        setUsage({ used: u.used, limit: u.limit, remaining: u.remaining });
      } catch {}
      try {
        const r: any = await chat({ data: { stage: "greeting" } });
        pushAssistant(r?.message || "Oba, o que vamos publicar hoje?");
      } catch {
        pushAssistant("Oba, o que vamos publicar hoje?");
      }
    })();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    scrollRef.current?.scrollTo({ top: scrollRef.current.scrollHeight, behavior: "smooth" });
  }, [messages, stage]);

  const onSearch = async () => {
    const q = input.trim();
    if (q.length < 2) return;
    if (usage && usage.remaining <= 0) {
      const r: any = await chat({ data: { stage: "limit_reached" } });
      pushAssistant(r?.message);
      setStage("limit");
      return;
    }
    pushUser(q);
    setInput("");
    setStage("searching");
    setLoading(true);
    try {
      const res: any = await search({ data: { query: q } });
      if (!res.ok) {
        if (res.error === "daily_limit_reached") {
          setStage("limit");
          setUsage(res.usage);
          pushAssistant(res.message);
        } else {
          setStage("greeting");
          pushAssistant(res.message || "Erro na busca. Tente novamente.");
        }
        return;
      }
      setUsage(res.usage);
      if (!res.results?.length) {
        setStage("greeting");
        const r: any = await chat({ data: { stage: "no_results" } });
        pushAssistant(r?.message || "Não encontrei nada. Tente outro termo.");
        return;
      }
      const r: any = await chat({ data: { stage: "results" } });
      pushAssistant(r?.message || "Achei essas opções, escolha uma:");
      setMessages((m) => [...m, { id: uid(), role: "results", results: res.results }]);
      setStage("results");
    } catch (e: any) {
      pushAssistant(`Erro: ${e?.message || "tente novamente"}`);
      setStage("greeting");
    } finally {
      setLoading(false);
    }
  };

  const onSelect = async (p: SearchResult) => {
    setLoading(true);
    try {
      const res: any = await selectProduct({
        data: {
          productId: p.id,
          permalink: p.permalink,
          title: p.title,
          thumbnail: p.thumbnail,
          price: p.price,
        },
      });
      if (!res.ok) throw new Error("Falha ao selecionar");
      setPendingId(res.pendingId);
      setSelectedProduct(p);
      // Mark selected in results bubble
      setMessages((m) =>
        m.map((msg) => (msg.role === "results" ? { ...msg, selectedId: p.id } : msg)),
      );
      pushUser(`Selecionei: ${p.title.slice(0, 60)}`);
      const r: any = await chat({ data: { stage: "ask_affiliate" } });
      pushAssistant(r?.message || "Agora cole o link de afiliado desse produto.");
      setStage("ask_affiliate");
      setChecklist((c) => ({ ...c, found: true }));
    } catch (e: any) {
      toast.error(e?.message || "Erro ao selecionar");
    } finally {
      setLoading(false);
    }
  };

  const onValidateAndReady = async () => {
    if (!pendingId) return;
    const url = affiliate.trim();
    if (url.length < 8) {
      toast.error("Cole o link do Mercado Livre.");
      return;
    }
    setStage("validating");
    setLoading(true);
    try {
      const res: any = await validate({ data: { pendingId, affiliateUrl: url } });
      if (!res.ok) {
        const r: any = await chat({ data: { stage: "invalid_link", context: res.message } });
        pushAssistant(r?.message || res.message || "Link inválido.");
        setStage("ask_affiliate");
        return;
      }
      setChecklist({ found: true, category: true, prepared: true, ready: true });
      const r: any = await chat({ data: { stage: "ready_to_publish" } });
      pushAssistant(r?.message || "Tudo certo! Toque em Publicar.");
      setStage("ready");
    } catch (e: any) {
      pushAssistant(`Erro: ${e?.message || "validação falhou"}`);
      setStage("ask_affiliate");
    } finally {
      setLoading(false);
    }
  };

  const onPublish = async () => {
    if (!pendingId) return;
    setStage("publishing");
    setLoading(true);
    try {
      const res: any = await publish({ data: { pendingId, affiliateUrl: affiliate.trim() } });
      if (!res.ok) {
        pushAssistant(res.message || "Erro ao publicar.");
        setStage("ready");
        return;
      }
      const r: any = await chat({ data: { stage: "published" } });
      pushAssistant(r?.message || `🚀 Publicado no slot ${res.slot}!`);
      toast.success("Produto publicado nos seus links VIP!");
      setStage("done");
      // Reset for a new round after a beat
      setTimeout(() => {
        setPendingId(null);
        setSelectedProduct(null);
        setAffiliate("");
        setChecklist({ found: false, category: false, prepared: false, ready: false });
        setStage("greeting");
      }, 3500);
    } catch (e: any) {
      pushAssistant(`Erro: ${e?.message || "publicação falhou"}`);
      setStage("ready");
    } finally {
      setLoading(false);
    }
  };

  const pasteFromClipboard = async () => {
    try {
      const text = await navigator.clipboard.readText();
      if (text) setAffiliate(text.trim());
    } catch {
      toast.info("Cole manualmente o link.");
    }
  };

  return (
    <div className="rounded-2xl border border-zinc-200 bg-white shadow-sm overflow-hidden mb-4">
      {/* Header */}
      <div className="flex items-center gap-3 px-4 py-3 border-b border-zinc-100 bg-gradient-to-r from-orange-50 to-white">
        <div className="relative">
          <div className="h-10 w-10 rounded-full bg-gradient-to-br from-[#FF6B00] to-orange-500 flex items-center justify-center shadow-md shadow-orange-500/30">
            <Bot className="h-5 w-5 text-white" />
          </div>
          <span className="absolute -bottom-1 -right-1 h-4 w-4 rounded-full bg-yellow-400 border-2 border-white flex items-center justify-center">
            <Crown className="h-2.5 w-2.5 text-white" />
          </span>
        </div>
        <div className="flex-1 min-w-0">
          <p className="text-sm font-bold">Assistente VIP</p>
          <p className="text-[11px] text-zinc-500">Publique produtos conversando com a IA</p>
        </div>
        {usage && (
          <div className="text-right">
            <p className="text-[10px] text-zinc-500 uppercase font-bold">Buscas hoje</p>
            <p className="text-sm font-bold text-[#FF6B00]">
              {usage.used}<span className="text-zinc-400">/{usage.limit}</span>
            </p>
          </div>
        )}
      </div>

      {/* Chat */}
      <div ref={scrollRef} className="max-h-[420px] overflow-y-auto px-3 py-3 space-y-2 bg-zinc-50/40">
        {messages.map((m) => {
          if (m.role === "assistant") {
            return (
              <div key={m.id} className="flex items-end gap-2">
                <div className="h-7 w-7 rounded-full bg-gradient-to-br from-[#FF6B00] to-orange-500 flex items-center justify-center shrink-0">
                  <Bot className="h-4 w-4 text-white" />
                </div>
                <div className="max-w-[80%] rounded-2xl rounded-bl-sm bg-white border border-zinc-100 px-3 py-2 text-sm text-zinc-800 shadow-sm">
                  {m.text}
                </div>
              </div>
            );
          }
          if (m.role === "user") {
            return (
              <div key={m.id} className="flex justify-end">
                <div className="max-w-[80%] rounded-2xl rounded-br-sm bg-orange-100 text-zinc-900 px-3 py-2 text-sm shadow-sm">
                  {m.text}
                </div>
              </div>
            );
          }
          // results
          return (
            <div key={m.id} className="flex items-start gap-2">
              <div className="h-7 w-7 rounded-full bg-gradient-to-br from-[#FF6B00] to-orange-500 flex items-center justify-center shrink-0">
                <Bot className="h-4 w-4 text-white" />
              </div>
              <div className="flex-1 space-y-2">
                {m.results.map((p) => {
                  const selected = m.selectedId === p.id;
                  const disabled = !!m.selectedId && !selected;
                  return (
                    <button
                      key={p.id}
                      disabled={disabled || loading}
                      onClick={() => onSelect(p)}
                      className={`w-full flex gap-3 items-start p-2.5 rounded-2xl border bg-white text-left transition ${
                        selected
                          ? "border-[#FF6B00] shadow-md ring-2 ring-orange-200"
                          : disabled
                          ? "border-zinc-100 opacity-40 cursor-not-allowed"
                          : "border-zinc-200 hover:border-[#FF6B00]/60 hover:shadow-sm"
                      }`}
                    >
                      <div className="h-16 w-16 rounded-xl overflow-hidden bg-zinc-100 shrink-0">
                        {p.thumbnail && (
                          <img src={p.thumbnail} alt="" className="h-full w-full object-cover" />
                        )}
                      </div>
                      <div className="flex-1 min-w-0">
                        <p className="text-xs font-semibold line-clamp-2 text-zinc-800">{p.title}</p>
                        {p.description && (
                          <p className="text-[10px] text-zinc-500 line-clamp-2 mt-0.5">{p.description}</p>
                        )}
                        {p.price > 0 && <p className="text-sm font-black text-[#FF6B00] mt-0.5">{brl(p.price)}</p>}
                        <div className="flex flex-wrap items-center gap-2 mt-1 text-[10px] text-zinc-500">
                          {p.rating != null && (
                            <span className="inline-flex items-center gap-0.5">
                              <Star className="h-3 w-3 text-yellow-500 fill-yellow-500" />
                              {p.rating.toFixed(1)}
                              {p.rating_count ? ` (${p.rating_count})` : ""}
                            </span>
                          )}
                          {p.sold_quantity > 0 && <span>{p.sold_quantity}+ vendidos</span>}
                          {p.free_shipping && (
                            <span className="inline-flex items-center gap-0.5 text-emerald-600 font-semibold">
                              <Truck className="h-3 w-3" /> Frete grátis
                            </span>
                          )}
                        </div>
                      </div>
                      {selected && (
                        <div className="h-6 w-6 rounded-full bg-[#FF6B00] flex items-center justify-center shrink-0">
                          <Check className="h-4 w-4 text-white" />
                        </div>
                      )}
                    </button>
                  );
                })}
              </div>
            </div>
          );
        })}

        {loading && stage === "searching" && (
          <div className="flex items-center gap-2 text-xs text-zinc-500 pl-9">
            <Loader2 className="h-3.5 w-3.5 animate-spin" /> Buscando produtos...
          </div>
        )}
      </div>

      {/* Affiliate input (visible after selection) */}
      {(stage === "ask_affiliate" || stage === "validating" || stage === "ready" || stage === "publishing") && (
        <div className="p-3 border-t border-zinc-100 bg-white space-y-2">
          {selectedProduct && (
            <div className="flex items-center gap-2 rounded-xl bg-orange-50 border border-orange-100 p-2">
              <div className="h-10 w-10 rounded-lg overflow-hidden bg-white shrink-0">
                {selectedProduct.thumbnail && (
                  <img src={selectedProduct.thumbnail} alt="" className="h-full w-full object-cover" />
                )}
              </div>
              <div className="flex-1 min-w-0">
                <p className="text-[11px] font-semibold text-zinc-500">Selecionado</p>
                <p className="text-xs font-medium line-clamp-1">{selectedProduct.title}</p>
              </div>
            </div>
          )}

          <div className="relative">
            <Link2 className="h-4 w-4 absolute left-3 top-1/2 -translate-y-1/2 text-zinc-400" />
            <input
              value={affiliate}
              onChange={(e) => setAffiliate(e.target.value)}
              placeholder="Cole seu link de afiliado do Mercado Livre"
              className="w-full h-11 pl-9 pr-24 rounded-xl border border-zinc-200 bg-white text-sm focus:outline-none focus:border-[#FF6B00]"
            />
            <button
              type="button"
              onClick={pasteFromClipboard}
              className="absolute right-1.5 top-1/2 -translate-y-1/2 h-8 px-3 rounded-lg bg-zinc-100 hover:bg-zinc-200 text-xs font-semibold text-zinc-700 inline-flex items-center gap-1"
            >
              <Clipboard className="h-3.5 w-3.5" /> Colar
            </button>
          </div>
          <p className="text-[10px] text-zinc-500 flex items-center gap-1">
            <ShieldCheck className="h-3 w-3 text-emerald-500" /> Seu link é validado antes da publicação.
          </p>

          {/* Checklist */}
          {(stage === "validating" || stage === "ready" || stage === "publishing") && (
            <div className="space-y-1.5 rounded-xl bg-zinc-50 border border-zinc-100 p-2.5">
              {[
                { k: "found", label: "Produto encontrado" },
                { k: "category", label: "Categoria identificada" },
                { k: "prepared", label: "Dados preparados" },
                { k: "ready", label: "Pronto para publicar" },
              ].map((row) => {
                const done = (checklist as any)[row.k] as boolean;
                return (
                  <div key={row.k} className="flex items-center gap-2 text-xs">
                    <div
                      className={`h-4 w-4 rounded-full flex items-center justify-center ${
                        done ? "bg-emerald-500" : "bg-zinc-200"
                      }`}
                    >
                      {done && <Check className="h-3 w-3 text-white" />}
                    </div>
                    <span className={done ? "text-zinc-800 font-medium" : "text-zinc-500"}>
                      {row.label}
                    </span>
                  </div>
                );
              })}
            </div>
          )}

          {stage === "ask_affiliate" || stage === "validating" ? (
            <button
              onClick={onValidateAndReady}
              disabled={loading || affiliate.trim().length < 8}
              className="w-full h-11 rounded-xl bg-[#FF6B00] hover:bg-orange-600 disabled:opacity-50 text-white font-bold text-sm inline-flex items-center justify-center gap-2 shadow-md shadow-orange-500/30"
            >
              {loading ? <Loader2 className="h-4 w-4 animate-spin" /> : <ShieldCheck className="h-4 w-4" />}
              Validar link
            </button>
          ) : (
            <button
              onClick={onPublish}
              disabled={loading}
              className="w-full h-11 rounded-xl bg-[#FF6B00] hover:bg-orange-600 disabled:opacity-50 text-white font-bold text-sm inline-flex items-center justify-center gap-2 shadow-md shadow-orange-500/30"
            >
              {loading ? <Loader2 className="h-4 w-4 animate-spin" /> : <Rocket className="h-4 w-4" />}
              Publicar produto
            </button>
          )}
          <p className="text-[10px] text-center text-zinc-400">
            O produto será adicionado aos seus links VIP no próximo slot livre.
          </p>
        </div>
      )}

      {/* Search input (visible when awaiting product query) */}
      {(stage === "greeting" || stage === "searching" || stage === "results" || stage === "limit" || stage === "done") && (
        <div className="p-3 border-t border-zinc-100 bg-white">
          <div className="relative">
            <input
              value={input}
              onChange={(e) => setInput(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === "Enter") onSearch();
              }}
              disabled={loading || stage === "limit"}
              placeholder={
                stage === "limit"
                  ? "Limite diário atingido — use o modo manual abaixo"
                  : "Digite o nome do produto..."
              }
              className="w-full h-11 pl-4 pr-12 rounded-xl border border-zinc-200 bg-white text-sm focus:outline-none focus:border-[#FF6B00] disabled:bg-zinc-50 disabled:text-zinc-400"
            />
            <button
              onClick={onSearch}
              disabled={loading || input.trim().length < 2 || stage === "limit"}
              className="absolute right-1.5 top-1/2 -translate-y-1/2 h-8 w-8 rounded-lg bg-[#FF6B00] hover:bg-orange-600 disabled:opacity-40 text-white inline-flex items-center justify-center"
            >
              {loading ? <Loader2 className="h-4 w-4 animate-spin" /> : <Send className="h-4 w-4" />}
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
