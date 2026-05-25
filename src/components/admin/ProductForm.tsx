import { useEffect, useState, useRef, useCallback } from "react";
import { useNavigate, Link } from "@tanstack/react-router";
import { useServerFn } from "@tanstack/react-start";
import { Sparkles, Check, Image as ImageIcon, Trash2, Plus, Loader2, Crown } from "lucide-react";
import { ProductCard } from "@/components/ProductCard";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { extractProductFromUrl, fetchMLProduct, extractWithAI } from "@/lib/server-functions";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { Label } from "@/components/ui/label";
import { Button } from "@/components/ui/button";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { useAuth } from "@/hooks/useAuth";
import { useSubscription } from "@/hooks/useSubscription";

type Cat = { id: string; name: string };

export type ProductFormValues = {
  title: string;
  description: string;
  price: string;
  currency: string;
  image_url: string;
  images: string[];
  affiliate_url: string;
  original_affiliate_url?: string;
  source_url: string;
  category_id: string | null;
  old_price?: string;
  discount_percentage?: number;
  free_shipping?: boolean;
};

export const emptyForm: ProductFormValues = {
  title: "", description: "", price: "", currency: "BRL",
  image_url: "", images: [], affiliate_url: "", original_affiliate_url: "", source_url: "", category_id: null,
  old_price: "", discount_percentage: 0, free_shipping: false,
};

export function ProductForm({
  initial,
  productId,
}: { initial?: Partial<ProductFormValues>; productId?: string }) {
  const navigate = useNavigate();
  const { user, canManageProducts } = useAuth();
  const { sub, plan, slotsLeft } = useSubscription();
  const [showPaywall, setShowPaywall] = useState(false);
  const extract = useServerFn(extractProductFromUrl);
  const fetchML = useServerFn(fetchMLProduct);
  const extractAI = useServerFn(extractWithAI);
  const [form, setForm] = useState<ProductFormValues>({ ...emptyForm, ...initial });
  const [aiPipelineActive, setAiPipelineActive] = useState(false);
  const [cats, setCats] = useState<Cat[]>([]);
  const [extracting, setExtracting] = useState(false);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    supabase.from("categories").select("id,name").order("name").then(({ data }) => setCats(data ?? []));
  }, []);

  const lastExtractedUrl = useRef("");
  const extractTimeout = useRef<NodeJS.Timeout | null>(null);
  // NEW: separate "source" field (ML link or MLB id used ONLY for data extraction).
  // affiliate_url stays as the user's commission link (used by the Buy button).
  const [mlSource, setMlSource] = useState<string>(initial?.source_url || "");

  // Detect ML inputs: meli.la short link, mercadolivre URL, or raw MLB id (with or without "MLB").
  const isMLInput = (s: string) =>
    /meli\.la|mercadoliv|mercadolibre/i.test(s) ||
    /^MLB-?\d{6,}$/i.test(s.trim()) ||
    /^\d{6,15}$/.test(s.trim());

  // Local-first MLB id extractor — mirrors server logic.
  // Returns a clean MLB id WITHOUT making any HTTP call, or null if input
  // isn't a recognizable raw id / direct ML URL (short links must hit server).
  const extractMLBLocally = (raw: string): string | null => {
    const s = raw.trim();
    if (!s) return null;
    if (/^\d{6,15}$/.test(s)) return `MLB${s}`;
    if (/meli\.la/i.test(s)) return null; // short link → server resolves
    const m = s.match(/MLB-?(\d{6,15})/i);
    return m ? `MLB${m[1]}` : null;
  };

  const onExtract = useCallback(async (urlOverride?: string, force = false) => {
    const input = (urlOverride || mlSource).trim();
    if (!input) {
      if (force) toast.error("Cole um link ou ID MLB primeiro");
      return;
    }
    const ml = isMLInput(input);
    if (!ml && !input.startsWith("http")) {
      if (force) toast.error("Cole um link válido ou ID MLB");
      return;
    }

    // STRICT LOCAL VALIDATION before any network call:
    // if input isn't a URL AND we couldn't find an MLB id locally → abort.
    if (!input.startsWith("http")) {
      const localId = extractMLBLocally(input);
      if (!localId) {
        if (force) toast.error("ID MLB inválido. Use o formato MLB123456789 ou apenas os números.");
        return;
      }
    }

    if (!force && input === lastExtractedUrl.current) return;
    if (extracting) return;

    setExtracting(true);
    lastExtractedUrl.current = input;

    try {
      console.log("[ProductForm] Extracting (ML=" + ml + ") for:", input);

      if (ml) {
        // ✨ DUAL-AI PIPELINE: Try Groq → Gemini → ML API first
        let aiSuccess = false;
        try {
          setAiPipelineActive(true);
          const aiResult = await extractAI({ data: { raw_input: input } });
          setAiPipelineActive(false);

          if (aiResult.ok) {
            const p = aiResult.product;
            setForm((f) => ({
              ...f,
              title: p.title || f.title,
              description: p.description || f.description,
              image_url: p.image_url || f.image_url,
              images: p.images.length > 0 ? p.images : f.images,
              price: p.price != null ? String(p.price) : f.price,
              old_price: p.old_price != null ? String(p.old_price) : f.old_price,
              discount_percentage: p.discount_percentage || f.discount_percentage,
              free_shipping: p.free_shipping ?? f.free_shipping,
              currency: p.currency || "BRL",
              source_url: p.source_url || input,
            }));
            toast.success("✨ Produto extraído com precisão via IA!");
            aiSuccess = true;
          } else {
            console.warn("[ProductForm] AI pipeline returned error:", aiResult.error);
          }
        } catch (aiErr: any) {
          setAiPipelineActive(false);
          console.warn("[ProductForm] AI pipeline threw, falling back to legacy:", aiErr?.message);
        }

        if (!aiSuccess) {
          const p: any = await fetchML({ data: { url: input } });
          setForm((f) => ({
            ...f,
            title: p.title || f.title,
            description: p.description || f.description,
            image_url: p.thumbnail || (p.images?.[0] ?? f.image_url),
            images: p.images?.length ? p.images : f.images,
            price: p.current_price != null ? String(p.current_price) : f.price,
            old_price: p.original_price != null ? String(p.original_price) : f.old_price,
            discount_percentage: p.discount_percentage || f.discount_percentage,
            free_shipping: p.free_shipping ?? f.free_shipping,
            currency: "BRL",
            source_url: p.permalink || input,
            category_id: p.local_category_id || f.category_id,
          }));
          if (p.local_category_id) {
            toast.success("Produto e categoria preenchidos automaticamente!");
          } else {
            toast.success("Produto preenchido. Selecione a categoria manualmente.");
          }
        }
      } else {
        const result = await extract({ data: { url: input } });
        if (!result.ok) {
          toast.error(result.error || "Não foi possível extrair os dados automaticamente.");
          lastExtractedUrl.current = "";
          return;
        }
        const p = result.product;
        setForm((f) => ({
          ...f,
          title: p.title || f.title,
          description: p.description || f.description,
          image_url: p.image_url || f.image_url,
          images: p.images.length > 0 ? p.images : f.images,
          price: p.price != null ? String(p.price) : f.price,
          currency: p.currency || f.currency,
          source_url: p.final_url || input,
          old_price: p.old_price != null ? String(p.old_price) : f.old_price,
          discount_percentage: p.discount_percentage || f.discount_percentage,
          free_shipping: p.free_shipping ?? f.free_shipping,
        }));
        toast.success("Dados extraídos com sucesso!");
      }
    } catch (e: any) {
      console.error("[onExtract] Error:", e);
      toast.error(e?.message || "Ocorreu um erro na extração. Verifique o link e tente novamente.");
      lastExtractedUrl.current = "";
    } finally {
      setExtracting(false);
      setAiPipelineActive(false);
    }
  }, [mlSource, extracting, extract, fetchML, extractAI]);

  const handleSourceChange = (val: string) => {
    setMlSource(val);
    if (extractTimeout.current) clearTimeout(extractTimeout.current);
    const trimmed = val.trim();
    const ml = isMLInput(trimmed);
    if ((ml && trimmed.length >= 6) || (trimmed.startsWith("http") && trimmed.length > 20)) {
      extractTimeout.current = setTimeout(() => onExtract(trimmed), 800);
    }
  };


  const onSave = async () => {
    if (!form.title.trim()) { toast.error("Título obrigatório"); return; }
    if (!form.affiliate_url.trim()) { toast.error("Link de afiliado obrigatório"); return; }
    if (!form.category_id) { toast.error("Categoria é obrigatória"); return; }
    if (!productId && !canManageProducts && slotsLeft <= 0) {
      setShowPaywall(true);
      return;
    }
    setSaving(true);
    const payload = {
      title: form.title.trim(),
      description: form.description.trim() || null,
      price: form.price ? Number(form.price) : null,
      currency: form.currency || "BRL",
      image_url: form.image_url.trim() || null,
      images: form.images,
      affiliate_url: form.affiliate_url.trim(),
      source_url: form.source_url.trim() || null,
      category_id: form.category_id || null,
      old_price: form.old_price ? Number(form.old_price) : null,
      discount_percentage: form.discount_percentage || null,
      free_shipping: form.free_shipping || false,
    };

    const { error } = productId
      ? await supabase.from("products").update(payload).eq("id", productId)
      : await supabase.from("products").insert({ ...payload, created_by: user?.id });
    setSaving(false);
    if (error) { toast.error(error.message); return; }
    toast.success(productId ? "Produto atualizado" : "Produto criado");
    navigate({ to: "/admin" });
  };

  return (
    <div className="grid grid-cols-1 lg:grid-cols-2 gap-8 pb-20">
      <div className="space-y-6">
        {/* URL Input Area — TWO fields: source (for extraction) + affiliate (commission) */}
        <div className="rounded-3xl border-2 border-primary/20 bg-primary/5 p-6 shadow-sm space-y-4">
          <div>
            <Label htmlFor="ml_source" className="text-base font-bold text-primary mb-2 block">
              1. Link ou ID do Mercado Livre
            </Label>
            <div className="flex gap-2">
              <div className="relative flex-1">
                <Input
                  id="ml_source"
                  placeholder="meli.la/XXXX, mercadolivre.com.br/... ou MLB123456789"
                  value={mlSource}
                  onChange={(e) => handleSourceChange(e.target.value)}
                  className="rounded-2xl h-12 pl-4 pr-10 border-primary/10 focus:ring-primary shadow-inner"
                />
                {extracting && (
                  <div className="absolute right-3 top-1/2 -translate-y-1/2">
                    <div className="h-5 w-5 border-2 border-primary border-t-transparent animate-spin rounded-full" />
                  </div>
                )}
              </div>
              <Button
                type="button"
                onClick={() => onExtract(undefined, true)}
                disabled={extracting}
                className="rounded-2xl h-12 px-6 font-bold shadow-lg shadow-primary/20"
              >
                {extracting ? "Extraindo..." : "Extrair"}
              </Button>
            </div>
            <p className="mt-2 text-[11px] text-muted-foreground">
              Usado apenas para buscar título, fotos, preço e descrição. Não é o link de comissão.
            </p>
          </div>

          <div>
            <Label htmlFor="affiliate_url" className="text-base font-bold text-primary mb-2 block">
              2. Link de Afiliado (comissão)
            </Label>
            <Input
              id="affiliate_url"
              placeholder="Seu link de afiliado (meli.la/..., shope.ee/..., etc.)"
              value={form.affiliate_url}
              onChange={(e) => setForm({ ...form, affiliate_url: e.target.value })}
              className="rounded-2xl h-12 pl-4 border-primary/10 focus:ring-primary shadow-inner"
            />
            <p className="mt-2 text-[11px] text-muted-foreground">
              Este é o link que será aberto quando o usuário clicar em "Comprar". Preservado sem alterações.
            </p>
          </div>

          {aiPipelineActive && (
            <div className="flex items-center gap-2 text-[11px] text-primary font-medium animate-pulse">
              <div className="h-3 w-3 border-2 border-primary border-t-transparent animate-spin rounded-full" />
              Pipeline dual-AI ativo: Groq → Gemini → Mercado Livre API...
            </div>
          )}
          {!aiPipelineActive && (
            <p className="text-[11px] text-muted-foreground font-medium flex items-center gap-1.5">
              <Sparkles className="h-3 w-3 text-primary" />
              O sistema preencherá automaticamente título, fotos, preços e descrição.
            </p>
          )}
        </div>


        <div className="space-y-5 rounded-3xl border border-border bg-card p-6">
          <h3 className="font-display font-bold text-lg mb-2">Detalhes do Produto</h3>
          
          <div>
            <Label htmlFor="title">Título do Produto</Label>
            <Input id="title" value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} className="rounded-xl mt-1" />
          </div>

          <div className="grid grid-cols-2 gap-4">
            <div>
              <Label htmlFor="price">Preço Atual</Label>
              <Input 
                id="price" 
                inputMode="decimal" 
                placeholder="0.00" 
                value={form.price} 
                onChange={(e) => setForm({ ...form, price: e.target.value })} 
                className="rounded-xl mt-1"
              />
            </div>
            <div>
              <Label htmlFor="old_price">Preço Original (Riscado)</Label>
              <Input 
                id="old_price" 
                inputMode="decimal" 
                placeholder="0.00" 
                value={form.old_price} 
                onChange={(e) => setForm({ ...form, old_price: e.target.value })} 
                className="rounded-xl mt-1"
              />
            </div>
          </div>

          <div className="grid grid-cols-2 gap-4">
            <div>
              <Label>
                Categoria <span className="text-destructive">*</span>
              </Label>
              <Select value={form.category_id ?? ""} onValueChange={(v) => setForm({ ...form, category_id: v || null })}>
                <SelectTrigger className="rounded-xl mt-1"><SelectValue placeholder="Selecionar categoria" /></SelectTrigger>
                <SelectContent>
                  {cats.map((c) => <SelectItem key={c.id} value={c.id}>{c.name}</SelectItem>)}
                </SelectContent>
              </Select>
            </div>
            <div className="flex items-end pb-1">
              <label className="flex items-center gap-2 cursor-pointer">
                <input 
                  type="checkbox" 
                  checked={form.free_shipping} 
                  onChange={e => setForm({ ...form, free_shipping: e.target.checked })}
                  className="h-5 w-5 rounded border-gray-300 text-primary focus:ring-primary"
                />
                <span className="text-sm font-medium">Frete Grátis</span>
              </label>
            </div>
          </div>

          <div>
            <Label htmlFor="desc">Descrição Detalhada</Label>
            <Textarea 
              id="desc" 
              rows={5} 
              value={form.description} 
              onChange={(e) => setForm({ ...form, description: e.target.value })} 
              className="rounded-xl mt-1 resize-none"
            />
          </div>

          <div>
             <Label className="mb-2 block">Galeria de Imagens</Label>
             <div className="flex flex-wrap gap-2">
               {form.images.map((img, idx) => (
                 <div key={idx} className={`relative h-20 w-20 rounded-xl overflow-hidden border-2 ${form.image_url === img ? 'border-primary' : 'border-border'}`}>
                   <img src={img} className="h-full w-full object-cover cursor-pointer" onClick={() => setForm({ ...form, image_url: img })} />
                   <button 
                    onClick={() => setForm({ ...form, images: form.images.filter((_, i) => i !== idx) })}
                    className="absolute top-1 right-1 bg-destructive text-white p-0.5 rounded-full"
                   >
                     <Trash2 className="h-3 w-3" />
                   </button>
                   {form.image_url === img && (
                     <div className="absolute inset-0 bg-primary/20 flex items-center justify-center pointer-events-none">
                       <Check className="h-5 w-5 text-primary" strokeWidth={3} />
                     </div>
                   )}
                 </div>
               ))}
               <button className="h-20 w-20 rounded-xl border-2 border-dashed border-border flex items-center justify-center text-muted-foreground hover:text-primary hover:border-primary transition-colors">
                 <Plus className="h-6 w-6" />
               </button>
             </div>
             <p className="text-[10px] text-muted-foreground mt-2 uppercase font-bold tracking-wider">A primeira imagem será a capa do card.</p>
          </div>
        </div>
      </div>

      {/* Preview Area */}
      <div className="space-y-6">
        <div className="sticky top-6">
          <h3 className="font-display font-bold text-lg mb-4 flex items-center gap-2">
            <ImageIcon className="h-5 w-5 text-primary" /> Prévia da Vitrine
          </h3>
          
          <div className="mx-auto max-w-[280px]">
            {extracting ? (
              <div className="aspect-[3/5] w-full rounded-2xl bg-muted animate-pulse flex items-center justify-center">
                <Sparkles className="h-10 w-10 text-muted-foreground/20" />
              </div>
            ) : (
              <ProductCard product={{
                id: "preview",
                title: form.title || "Título do Produto aparecerá aqui",
                price: form.price ? Number(form.price) : 0,
                old_price: form.old_price ? Number(form.old_price) : null,
                currency: "BRL",
                image_url: form.image_url || null,
                free_shipping: form.free_shipping,
                discount_percentage: form.discount_percentage,
                affiliate_url: "#"
              }} />
            )}
          </div>

          <div className="mt-8 space-y-3">
            <Button 
              onClick={onSave} 
              disabled={saving || extracting || !form.title} 
              className="w-full rounded-2xl h-14 text-base font-bold shadow-xl shadow-primary/25"
            >
              {saving ? <Loader2 className="h-5 w-5 animate-spin mr-2" /> : <Check className="h-5 w-5 mr-2" />}
              {productId ? "Confirmar Edição" : "Confirmar e Publicar na Vitrine"}
            </Button>
            <Button 
              variant="ghost" 
              onClick={() => navigate({ to: "/admin" })} 
              className="w-full rounded-2xl h-12 font-medium"
            >
              Cancelar e Voltar
            </Button>
          </div>
        </div>
      </div>
    </div>
  );
}
