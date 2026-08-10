import { useEffect, useRef, useState } from "react";
import { useServerFn } from "@tanstack/react-start";
import { useNavigate } from "@tanstack/react-router";
import {
  assistantGetUsage,
  assistantSearch,
  assistantSelectProduct,
  assistantFetchProductDetail,
  assistantValidateAffiliate,
  assistantPublish,
  assistantChat,
  deleteMLProduct,
} from "@/lib/server-functions";
import { Bot, Send, Crown, Link2, Clipboard, Check, Loader2, Rocket, ShieldCheck, Star, Truck, ChevronLeft, ChevronRight, MessageCircle, FileText, Image as ImageIcon, Trash2 } from "lucide-react";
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

type OptionChoice = { label: string; add: string };
type FlowStep = { key: string; prompt: string; options: OptionChoice[] };
type CategoryFlow = { triggers: string[]; base: string; steps: FlowStep[] };

type ChatMsg =
  | { id: string; role: "assistant"; text: string }
  | { id: string; role: "user"; text: string }
  | { id: string; role: "results"; results: SearchResult[]; selectedId?: string }
  | { id: string; role: "options"; question: string; options: OptionChoice[]; stepKey: string; chosen?: string };

type Stage = "greeting" | "refining" | "searching" | "results" | "ask_affiliate" | "validating" | "ready" | "publishing" | "done" | "limit";

const CATEGORY_FLOWS: CategoryFlow[] = [
  {
    triggers: ["celular", "celulares", "smartphone", "smartphones", "telefone"],
    base: "smartphone",
    steps: [
      {
        key: "brand",
        prompt: "Ótimo! Celular é sempre bom de vender. Qual marca você quer?",
        options: [
          { label: "Apple (iPhone)", add: "iPhone Apple" },
          { label: "Samsung", add: "Samsung Galaxy" },
          { label: "Motorola", add: "Motorola" },
          { label: "Xiaomi", add: "Xiaomi Redmi" },
          { label: "Qualquer marca", add: "" },
        ],
      },
      {
        key: "range",
        prompt: "Perfeito! Qual faixa de preço/modelo?",
        options: [
          { label: "Básico (até R$ 1.500)", add: "básico" },
          { label: "Intermediário (R$ 1.500 - 3.000)", add: "" },
          { label: "Topo de linha (R$ 3.000+)", add: "pro ultra" },
          { label: "Qualquer um", add: "" },
        ],
      },
    ],
  },
  {
    triggers: ["tv", "tvs", "televisao", "televisão", "smart tv"],
    base: "smart tv",
    steps: [
      {
        key: "brand",
        prompt: "Legal! TV é sempre sucesso. Qual marca você prefere?",
        options: [
          { label: "Samsung", add: "Samsung" },
          { label: "LG", add: "LG" },
          { label: "Sony", add: "Sony" },
          { label: "TCL", add: "TCL" },
          { label: "Philco", add: "Philco" },
          { label: "Qualquer marca", add: "" },
        ],
      },
      {
        key: "size",
        prompt: "Qual tamanho/tipo você quer?",
        options: [
          { label: "43\" - 50\"", add: "50 polegadas" },
          { label: "55\" - 65\"", add: "55 polegadas" },
          { label: "75\"+", add: "75 polegadas" },
          { label: "OLED premium", add: "OLED" },
          { label: "Qualquer", add: "" },
        ],
      },
    ],
  },
  {
    triggers: ["perfume", "perfumes"],
    base: "perfume",
    steps: [
      {
        key: "gender",
        prompt: "Perfume é ótimo! Qual tipo?",
        options: [
          { label: "Masculino", add: "masculino" },
          { label: "Feminino", add: "feminino" },
          { label: "Unissex", add: "unissex" },
          { label: "Qualquer", add: "" },
        ],
      },
      {
        key: "tier",
        prompt: "Qual faixa de marca?",
        options: [
          { label: "Premium (Dior, Chanel, Guerlain)", add: "importado" },
          { label: "Intermediária (Natura, Boticário)", add: "Natura Boticário" },
          { label: "Popular (Avon, Eudora)", add: "Avon Eudora" },
          { label: "Qualquer", add: "" },
        ],
      },
    ],
  },
  {
    triggers: ["notebook", "notebooks", "laptop"],
    base: "notebook",
    steps: [
      {
        key: "cpu",
        prompt: "Notebook é sempre procurado! Qual processador?",
        options: [
          { label: "Intel i5", add: "Intel Core i5" },
          { label: "Intel i7", add: "Intel Core i7" },
          { label: "AMD Ryzen", add: "AMD Ryzen" },
          { label: "Apple M-series", add: "MacBook M2" },
          { label: "Qualquer", add: "" },
        ],
      },
      {
        key: "range",
        prompt: "Qual faixa de preço?",
        options: [
          { label: "Até R$ 3.000", add: "" },
          { label: "R$ 3.000 - 5.000", add: "" },
          { label: "R$ 5.000 - 8.000", add: "gamer" },
          { label: "Acima de R$ 8.000", add: "gamer RTX" },
        ],
      },
    ],
  },
  {
    triggers: ["fone", "fones", "headphone", "earphone"],
    base: "fone de ouvido",
    steps: [
      {
        key: "type",
        prompt: "Qual tipo de fone?",
        options: [
          { label: "Over-ear", add: "over ear headphone" },
          { label: "In-ear (intra-auricular)", add: "in-ear bluetooth" },
          { label: "Gamer", add: "gamer" },
          { label: "Qualquer", add: "" },
        ],
      },
      {
        key: "brand",
        prompt: "Qual marca?",
        options: [
          { label: "Sony", add: "Sony" },
          { label: "JBL", add: "JBL" },
          { label: "Bose", add: "Bose" },
          { label: "Apple", add: "AirPods" },
          { label: "Qualquer", add: "" },
        ],
      },
    ],
  },
  {
    triggers: ["smartwatch", "relogio", "relógio", "watch"],
    base: "smartwatch",
    steps: [
      {
        key: "brand",
        prompt: "Qual marca de smartwatch?",
        options: [
          { label: "Apple Watch", add: "Apple Watch" },
          { label: "Samsung Galaxy Watch", add: "Samsung Galaxy Watch" },
          { label: "Garmin", add: "Garmin" },
          { label: "Xiaomi", add: "Xiaomi" },
          { label: "Qualquer", add: "" },
        ],
      },
    ],
  },
  {
    triggers: ["camera", "câmera", "cameras", "câmeras"],
    base: "câmera",
    steps: [
      {
        key: "type",
        prompt: "Qual tipo de câmera?",
        options: [
          { label: "DSLR", add: "DSLR" },
          { label: "Mirrorless", add: "mirrorless" },
          { label: "Compacta", add: "compacta" },
          { label: "Qualquer", add: "" },
        ],
      },
      {
        key: "brand",
        prompt: "Qual marca?",
        options: [
          { label: "Canon", add: "Canon" },
          { label: "Nikon", add: "Nikon" },
          { label: "Sony", add: "Sony" },
          { label: "Qualquer", add: "" },
        ],
      },
    ],
  },
];

function matchFlow(raw: string): CategoryFlow | null {
  const s = raw
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .trim();
  for (const f of CATEGORY_FLOWS) {
    if (f.triggers.some((t) => s === t || s.startsWith(t + " ") || s === t + "s")) return f;
  }
  return null;
}

const brl = (n: number) =>
  Number(n || 0).toLocaleString("pt-BR", { style: "currency", currency: "BRL" });

function uid() {
  return Math.random().toString(36).slice(2, 10);
}

type ProductDetail = {
  productId: string;
  title: string;
  price: number;
  original_price: number | null;
  discount: number;
  free_shipping: boolean;
  available_quantity: number;
  thumbnail: string;
  images: string[];
  description: string;
  attributes: Array<{ name: string; value: string }>;
  reviews: Array<{ id: string; title: string; content: string; rating: number; likes: number; dislikes: number; date: string; reviewer: string | null }>;
  rating_average: number | null;
  rating_count: number | null;
};

export function VipAssistant() {
  const navigate = useNavigate();
  const getUsage = useServerFn(assistantGetUsage);
  const search = useServerFn(assistantSearch);
  const selectProduct = useServerFn(assistantSelectProduct);
  const fetchDetail = useServerFn(assistantFetchProductDetail);
  const validate = useServerFn(assistantValidateAffiliate);
  const publish = useServerFn(assistantPublish);
  const chat = useServerFn(assistantChat);
  const delMl = useServerFn(deleteMLProduct);

  const [messages, setMessages] = useState<ChatMsg[]>([]);
  const [input, setInput] = useState("");
  const [affiliate, setAffiliate] = useState("");
  const [stage, setStage] = useState<Stage>("greeting");
  const [pendingId, setPendingId] = useState<string | null>(null);
  const [selectedProduct, setSelectedProduct] = useState<SearchResult | null>(null);
  const [detail, setDetail] = useState<ProductDetail | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [previewTab, setPreviewTab] = useState<"fotos" | "descricao" | "comentarios">("fotos");
  const [photoIdx, setPhotoIdx] = useState(0);
  const [usage, setUsage] = useState<{ used: number; limit: number; remaining: number } | null>(null);
  const [loading, setLoading] = useState(false);
  const [lastPublished, setLastPublished] = useState<{ slot: number; title: string } | null>(null);
  const [deletingLast, setDeletingLast] = useState(false);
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

  const [activeFlow, setActiveFlow] = useState<{ flow: CategoryFlow; stepIndex: number; parts: string[] } | null>(null);
  const [lastQuery, setLastQuery] = useState<string>("");
  const [canExpand, setCanExpand] = useState(false);


  const runSearch = async (queryText: string, displayLabel?: string, expand = false) => {
    if (usage && usage.remaining <= 0) {
      const r: any = await chat({ data: { stage: "limit_reached" } });
      pushAssistant(r?.message);
      setStage("limit");
      return;
    }
    if (displayLabel) pushUser(displayLabel);
    setStage("searching");
    setLoading(true);
    try {
      const res: any = await search({ data: { query: queryText, expand } });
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
      // Regra universal: só exibe produtos com foto + preço válidos
      const clean = ((res.results ?? []) as SearchResult[]).filter((p) => p.price > 0 && !!p.thumbnail);
      if (!clean.length) {
        setStage("greeting");
        setLastQuery(queryText);
        pushAssistant(
          res.message ||
            "Não encontrei nada que corresponda exatamente à sua busca. Quer que eu amplie?",
        );
        if (!expand) setCanExpand(true);
        return;
      }
      if (res.message) pushAssistant(res.message);
      else {
        const r: any = await chat({ data: { stage: "results" } });
        pushAssistant(r?.message || "Achei essas opções, escolha uma:");
      }
      setLastQuery(queryText);
      setCanExpand(!expand && clean.length < 3);
      setMessages((m) => [...m, { id: uid(), role: "results", results: clean }]);
      setStage("results");
    } catch (e: any) {
      pushAssistant(`Erro: ${e?.message || "tente novamente"}`);
      setStage("greeting");
    } finally {
      setLoading(false);
    }
  };


  const askStep = (flow: CategoryFlow, stepIndex: number) => {
    const step = flow.steps[stepIndex];
    pushAssistant(step.prompt);
    setMessages((m) => [
      ...m,
      { id: uid(), role: "options", question: step.prompt, options: step.options, stepKey: step.key },
    ]);
    setStage("refining");
  };

  const onSearch = async () => {
    const q = input.trim();
    if (q.length < 2) return;
    pushUser(q);
    setInput("");
    const flow = matchFlow(q);
    if (flow) {
      setActiveFlow({ flow, stepIndex: 0, parts: [flow.base] });
      askStep(flow, 0);
      return;
    }
    await runSearch(q);
  };

  const onOption = async (stepKey: string, choice: OptionChoice) => {
    if (!activeFlow) return;
    // lock the previous options message
    setMessages((m) =>
      m.map((msg) =>
        msg.role === "options" && msg.stepKey === stepKey && !msg.chosen
          ? { ...msg, chosen: choice.label }
          : msg,
      ),
    );
    pushUser(choice.label);
    const nextParts = choice.add ? [...activeFlow.parts, choice.add] : activeFlow.parts;
    const nextIndex = activeFlow.stepIndex + 1;
    if (nextIndex < activeFlow.flow.steps.length) {
      setActiveFlow({ ...activeFlow, stepIndex: nextIndex, parts: nextParts });
      askStep(activeFlow.flow, nextIndex);
      return;
    }
    const finalQuery = nextParts.filter(Boolean).join(" ").trim();
    setActiveFlow(null);
    await runSearch(finalQuery);
  };


  // Volta para a lista de resultados (desfaz a seleção acidental de um produto)
  const backToResults = () => {
    setSelectedProduct(null);
    setDetail(null);
    setDetailLoading(false);
    setPendingId(null);
    setAffiliate("");
    setPhotoIdx(0);
    setPreviewTab("fotos");
    setChecklist({ found: false, category: false, prepared: false, ready: false });
    setMessages((m) =>
      m.map((msg) => (msg.role === "results" ? { ...msg, selectedId: undefined } : msg)),
    );
    setStage("results");
  };

  const newSearch = () => {
    backToResults();
    setMessages([]);
    setInput("");
    setStage("greeting");
    pushAssistant("Oba, o que vamos publicar hoje?");
  };

  const onSelect = async (p: SearchResult) => {
    setLoading(true);
    setDetail(null);
    setPhotoIdx(0);
    setPreviewTab("fotos");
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
      setMessages((m) =>
        m.map((msg) => (msg.role === "results" ? { ...msg, selectedId: p.id } : msg)),
      );
      pushUser(`Selecionei: ${p.title.slice(0, 60)}`);
      const r: any = await chat({ data: { stage: "ask_affiliate" } });
      pushAssistant(r?.message || "Carreguei os dados do produto. Confira abaixo e cole o link de afiliado.");
      setStage("ask_affiliate");
      setChecklist((c) => ({ ...c, found: true }));
      // Fetch full product detail (photos, description, reviews) — hidden permalink usage
      setDetailLoading(true);
      try {
        const d: any = await fetchDetail({ data: { productId: p.id } });
        if (d?.ok) {
          setDetail(d);
          setChecklist((c) => ({ ...c, category: true, prepared: true }));
        }
      } catch {
        // silent — assistant continues with basic card
      } finally {
        setDetailLoading(false);
      }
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
      toast.success("Produto publicado!");
      setLastPublished({ slot: Number(res.slot), title: String(res.title || selectedProduct?.title || "Produto") });
      setStage("done");
      // Limpa estado para permitir novo cadastro; usuário pode desfazer via botão
      setPendingId(null);
      setSelectedProduct(null);
      setDetail(null);
      setAffiliate("");
      setChecklist({ found: false, category: false, prepared: false, ready: false });
    } catch (e: any) {
      pushAssistant(`Erro: ${e?.message || "publicação falhou"}`);
      setStage("ready");
    } finally {
      setLoading(false);
    }
  };

  const onDeleteLast = async () => {
    if (!lastPublished) return;
    if (!confirm(`Excluir "${lastPublished.title}" da sua vitrine?`)) return;
    setDeletingLast(true);
    try {
      await delMl({ data: { slot_number: lastPublished.slot } });
      toast.success("Publicação removida.");
      pushAssistant("Removi essa publicação da sua vitrine. Quer cadastrar outro produto?");
      setLastPublished(null);
    } catch (e: any) {
      toast.error(e?.message || "Erro ao excluir");
    } finally {
      setDeletingLast(false);
    }
  };

  const onGoHome = () => navigate({ to: "/" });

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
          <AiAvatar url={avatarUrl} size="md" />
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
                <AiAvatar url={avatarUrl} size="sm" />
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
          if (m.role === "options") {
            return (
              <div key={m.id} className="flex items-start gap-2">
                <AiAvatar url={avatarUrl} size="sm" />
                <div className="flex-1 grid grid-cols-2 gap-2">
                  {m.options.map((opt) => {
                    const chosen = m.chosen === opt.label;
                    const disabled = !!m.chosen && !chosen;
                    return (
                      <button
                        key={opt.label}
                        disabled={disabled || loading}
                        onClick={() => onOption(m.stepKey, opt)}
                        className={`text-xs font-semibold px-3 py-2 rounded-xl border text-left transition ${
                          chosen
                            ? "bg-[#FF6B00] text-white border-[#FF6B00] shadow-md"
                            : disabled
                            ? "border-zinc-100 bg-white text-zinc-300 cursor-not-allowed"
                            : "border-zinc-200 bg-white text-zinc-800 hover:border-[#FF6B00] hover:bg-orange-50"
                        }`}
                      >
                        {opt.label}
                      </button>
                    );
                  })}
                </div>
              </div>
            );
          }
          // results
          return (
            <div key={m.id} className="flex items-start gap-2">
              <AiAvatar url={avatarUrl} size="sm" />
              <div className="flex-1 space-y-2">
                {m.results.map((p) => {
                  const selected = m.selectedId === p.id;
                  const disabled = !!m.selectedId && !selected;
                  return (
                    <button
                      key={p.id}
                      type="button"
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
                      <div className="relative h-20 w-20 rounded-xl overflow-hidden bg-white border border-zinc-100 shrink-0">
                        {p.thumbnail && (
                          <img src={p.thumbnail} alt="" className="h-full w-full object-contain p-1" />
                        )}
                        {p.price > 0 && (
                          <span className="absolute top-1 left-1 bg-[#FF6B00] text-white text-[9px] font-black px-1.5 py-0.5 rounded-full shadow">
                            {brl(p.price)}
                          </span>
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
          {selectedProduct && stage !== "publishing" && (
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={backToResults}
                className="inline-flex items-center gap-1 rounded-full border border-zinc-200 bg-white px-3 py-1.5 text-[11px] font-semibold text-zinc-700 hover:border-[#FF6B00] hover:text-[#FF6B00] transition"
              >
                <ChevronLeft className="h-3.5 w-3.5" /> Voltar aos resultados
              </button>
              <button
                type="button"
                onClick={newSearch}
                className="inline-flex items-center gap-1 rounded-full border border-zinc-200 bg-white px-3 py-1.5 text-[11px] font-semibold text-zinc-700 hover:border-[#FF6B00] hover:text-[#FF6B00] transition"
              >
                Nova busca
              </button>
            </div>
          )}
          {selectedProduct && (
            <div className="rounded-2xl border border-orange-100 bg-white overflow-hidden">
              {/* Gallery */}
              <div className="relative bg-zinc-50 aspect-square">
                {detailLoading && !detail && (
                  <div className="absolute inset-0 flex items-center justify-center text-zinc-400">
                    <Loader2 className="h-6 w-6 animate-spin" />
                  </div>
                )}
                {(() => {
                  const imgs = detail?.images?.length ? detail.images : (selectedProduct.thumbnail ? [selectedProduct.thumbnail] : []);
                  const currentImg = imgs[Math.min(photoIdx, Math.max(0, imgs.length - 1))];
                  if (!currentImg) {
                    return <div className="absolute inset-0 flex items-center justify-center text-zinc-300"><ImageIcon className="h-10 w-10" /></div>;
                  }
                  return (
                    <>
                      <img src={currentImg} alt={selectedProduct.title} className="absolute inset-0 h-full w-full object-contain" />
                      {(() => {
                        const shown = detail?.price ?? selectedProduct.price ?? 0;
                        return shown > 0 ? (
                          <span className="absolute top-2 left-2 bg-[#FF6B00] text-white text-xs font-black px-2.5 py-1 rounded-full shadow-md">
                            {brl(shown)}
                          </span>
                        ) : null;
                      })()}
                      {imgs.length > 1 && (
                        <>
                          <button
                            type="button"
                            onClick={() => setPhotoIdx((i) => (i - 1 + imgs.length) % imgs.length)}
                            className="absolute left-2 top-1/2 -translate-y-1/2 h-8 w-8 rounded-full bg-white/90 hover:bg-white shadow flex items-center justify-center text-zinc-700"
                          >
                            <ChevronLeft className="h-4 w-4" />
                          </button>
                          <button
                            type="button"
                            onClick={() => setPhotoIdx((i) => (i + 1) % imgs.length)}
                            className="absolute right-2 top-1/2 -translate-y-1/2 h-8 w-8 rounded-full bg-white/90 hover:bg-white shadow flex items-center justify-center text-zinc-700"
                          >
                            <ChevronRight className="h-4 w-4" />
                          </button>
                          <div className="absolute bottom-2 left-1/2 -translate-x-1/2 flex gap-1">
                            {imgs.slice(0, 8).map((_, i) => (
                              <span
                                key={i}
                                className={`h-1.5 rounded-full transition-all ${i === photoIdx ? "w-4 bg-[#FF6B00]" : "w-1.5 bg-white/80 border border-zinc-300"}`}
                              />
                            ))}
                            {imgs.length > 8 && <span className="text-[9px] text-zinc-500 ml-1">+{imgs.length - 8}</span>}
                          </div>
                        </>
                      )}
                    </>
                  );
                })()}
              </div>

              {/* Title + price */}
              <div className="px-3 py-2.5 border-b border-zinc-100">
                <p className="text-sm font-semibold text-zinc-900 line-clamp-2">{detail?.title || selectedProduct.title}</p>
                <div className="flex items-baseline gap-2 mt-1">
                  {detail?.original_price && detail.original_price > (detail?.price ?? 0) && (
                    <span className="text-xs text-zinc-400 line-through">{brl(detail.original_price)}</span>
                  )}
                  <span className="text-lg font-black text-[#FF6B00]">{brl(detail?.price ?? selectedProduct.price ?? 0)}</span>
                  {detail?.discount && detail.discount > 0 ? (
                    <span className="text-[10px] font-bold text-emerald-600 bg-emerald-50 px-1.5 py-0.5 rounded-full">-{detail.discount}%</span>
                  ) : null}
                </div>
                <div className="flex flex-wrap items-center gap-2 mt-1 text-[10px] text-zinc-500">
                  {(detail?.rating_average ?? selectedProduct.rating) != null && (
                    <span className="inline-flex items-center gap-0.5">
                      <Star className="h-3 w-3 text-yellow-500 fill-yellow-500" />
                      {(detail?.rating_average ?? selectedProduct.rating ?? 0).toFixed(1)}
                      {(detail?.rating_count ?? selectedProduct.rating_count) ? ` (${detail?.rating_count ?? selectedProduct.rating_count})` : ""}
                    </span>
                  )}
                  {(detail?.free_shipping || selectedProduct.free_shipping) && (
                    <span className="inline-flex items-center gap-0.5 text-emerald-600 font-semibold">
                      <Truck className="h-3 w-3" /> Frete grátis
                    </span>
                  )}
                </div>
              </div>

              {/* Tabs */}
              <div className="flex border-b border-zinc-100 text-xs font-semibold">
                {([
                  { k: "fotos", label: "Fotos", icon: ImageIcon, count: detail?.images.length ?? 0 },
                  { k: "descricao", label: "Descrição", icon: FileText, count: 0 },
                  { k: "comentarios", label: "Comentários", icon: MessageCircle, count: detail?.reviews.length ?? 0 },
                ] as const).map((t) => (
                  <button
                    key={t.k}
                    type="button"
                    onClick={() => setPreviewTab(t.k)}
                    className={`flex-1 py-2 inline-flex items-center justify-center gap-1 border-b-2 transition ${
                      previewTab === t.k ? "border-[#FF6B00] text-[#FF6B00]" : "border-transparent text-zinc-500 hover:text-zinc-800"
                    }`}
                  >
                    <t.icon className="h-3.5 w-3.5" /> {t.label}
                    {t.count > 0 && <span className="text-[9px] bg-zinc-100 rounded-full px-1.5 py-0.5">{t.count}</span>}
                  </button>
                ))}
              </div>

              {/* Tab content */}
              <div className="p-3 max-h-56 overflow-y-auto text-xs text-zinc-700">
                {previewTab === "fotos" && (
                  <div className="grid grid-cols-4 gap-1.5">
                    {(detail?.images ?? []).map((src, i) => (
                      <button
                        key={i}
                        type="button"
                        onClick={() => setPhotoIdx(i)}
                        className={`relative aspect-square rounded-lg overflow-hidden border ${i === photoIdx ? "border-[#FF6B00] ring-1 ring-orange-200" : "border-zinc-200"}`}
                      >
                        <img src={src} alt="" className="h-full w-full object-contain bg-white p-0.5" />
                        {(() => {
                          const shown = detail?.price ?? selectedProduct?.price ?? 0;
                          return shown > 0 ? (
                            <span className="absolute bottom-0 inset-x-0 bg-black/70 text-white text-[8px] font-bold text-center py-0.5 leading-tight">
                              {brl(shown)}
                            </span>
                          ) : null;
                        })()}
                      </button>
                    ))}
                    {!detail?.images.length && (
                      <p className="col-span-4 text-center text-zinc-400 py-4">{detailLoading ? "Carregando fotos..." : "Sem fotos adicionais."}</p>
                    )}
                  </div>
                )}
                {previewTab === "descricao" && (
                  <div className="space-y-2">
                    {detailLoading && !detail && <p className="text-zinc-400">Carregando descrição...</p>}
                    {detail?.description ? (
                      <p className="whitespace-pre-wrap leading-relaxed">{detail.description}</p>
                    ) : (
                      !detailLoading && <p className="text-zinc-400">Sem descrição disponível.</p>
                    )}
                    {detail?.attributes && detail.attributes.length > 0 && (
                      <div className="mt-2 pt-2 border-t border-zinc-100">
                        <p className="font-semibold text-zinc-800 mb-1">Especificações</p>
                        <dl className="grid grid-cols-1 gap-0.5">
                          {detail.attributes.map((a, i) => (
                            <div key={i} className="flex justify-between gap-2 border-b border-zinc-50 py-0.5">
                              <dt className="text-zinc-500">{a.name}</dt>
                              <dd className="text-zinc-800 font-medium text-right">{a.value}</dd>
                            </div>
                          ))}
                        </dl>
                      </div>
                    )}
                  </div>
                )}
                {previewTab === "comentarios" && (
                  <div className="space-y-2">
                    {detailLoading && !detail && <p className="text-zinc-400">Carregando comentários...</p>}
                    {detail?.reviews.length ? (
                      detail.reviews.map((rv) => (
                        <div key={rv.id} className="rounded-lg border border-zinc-100 p-2">
                          <div className="flex items-center gap-1 mb-1">
                            {Array.from({ length: 5 }).map((_, i) => (
                              <Star key={i} className={`h-3 w-3 ${i < rv.rating ? "text-yellow-500 fill-yellow-500" : "text-zinc-200"}`} />
                            ))}
                            {rv.date && <span className="text-[10px] text-zinc-400 ml-auto">{new Date(rv.date).toLocaleDateString("pt-BR")}</span>}
                          </div>
                          {rv.title && <p className="font-semibold text-zinc-800">{rv.title}</p>}
                          {rv.content && <p className="text-zinc-600 mt-0.5">{rv.content}</p>}
                        </div>
                      ))
                    ) : (
                      !detailLoading && <p className="text-zinc-400 text-center py-3">Sem comentários deste produto no Mercado Livre.</p>
                    )}
                  </div>
                )}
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

      {/* Ação pós-publicação: ver na home ou excluir */}
      {lastPublished && (
        <div className="p-3 border-t border-emerald-100 bg-emerald-50/70 space-y-2">
          <p className="text-xs font-semibold text-emerald-800">
            ✅ Publicado no slot {lastPublished.slot}: <span className="font-normal">{lastPublished.title}</span>
          </p>
          <div className="flex gap-2">
            <button
              type="button"
              onClick={onGoHome}
              className="flex-1 h-9 rounded-lg bg-[#FF6B00] hover:bg-orange-600 text-white text-xs font-bold inline-flex items-center justify-center gap-1"
            >
              <Rocket className="h-3.5 w-3.5" /> Ver na Home
            </button>
            <button
              type="button"
              onClick={onDeleteLast}
              disabled={deletingLast}
              className="flex-1 h-9 rounded-lg bg-white border border-red-200 hover:bg-red-50 text-red-600 text-xs font-bold inline-flex items-center justify-center gap-1 disabled:opacity-50"
            >
              {deletingLast ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : <Trash2 className="h-3.5 w-3.5" />}
              Excluir esta publicação
            </button>
          </div>
        </div>
      )}


      {/* Search input (visible when awaiting product query) */}
      {(stage === "greeting" || stage === "refining" || stage === "searching" || stage === "results" || stage === "limit" || stage === "done") && (
        <div className="p-3 border-t border-zinc-100 bg-white">
          {canExpand && lastQuery && (
            <button
              type="button"
              disabled={loading}
              onClick={() => {
                setCanExpand(false);
                runSearch(lastQuery, "Pode ampliar a busca", true);
              }}
              className="mb-2 w-full rounded-full border border-primary/30 bg-primary/5 px-4 py-2 text-xs font-semibold text-primary disabled:opacity-50"
            >
              Ampliar busca (aceitar variações próximas)
            </button>
          )}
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
