import { useEffect, useState } from "react";
import { useNavigate } from "@tanstack/react-router";
import { useServerFn } from "@tanstack/react-start";
import { Sparkles } from "lucide-react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { extractProductFromUrl } from "@/server/extract.functions";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { Label } from "@/components/ui/label";
import { Button } from "@/components/ui/button";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { useAuth } from "@/hooks/useAuth";

type Cat = { id: string; name: string };

export type ProductFormValues = {
  title: string;
  description: string;
  price: string;
  currency: string;
  image_url: string;
  images: string[];
  affiliate_url: string;
  source_url: string;
  category_id: string | null;
};

export const emptyForm: ProductFormValues = {
  title: "", description: "", price: "", currency: "BRL",
  image_url: "", images: [], affiliate_url: "", source_url: "", category_id: null,
};

export function ProductForm({
  initial,
  productId,
}: { initial?: Partial<ProductFormValues>; productId?: string }) {
  const navigate = useNavigate();
  const { user } = useAuth();
  const extract = useServerFn(extractProductFromUrl);
  const [form, setForm] = useState<ProductFormValues>({ ...emptyForm, ...initial });
  const [cats, setCats] = useState<Cat[]>([]);
  const [extracting, setExtracting] = useState(false);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    supabase.from("categories").select("id,name").order("name").then(({ data }) => setCats(data ?? []));
  }, []);

  const onExtract = async () => {
    if (!form.affiliate_url) { toast.error("Cole o link primeiro"); return; }
    setExtracting(true);
    try {
      const result = await extract({ data: { url: form.affiliate_url } });
      if (!result.ok) { toast.error(result.error); return; }
      const p = result.product;
      setForm((f) => ({
        ...f,
        title: p.title ?? f.title,
        description: p.description ?? f.description,
        image_url: p.image_url ?? f.image_url,
        images: p.images ?? f.images,
        price: p.price != null ? String(p.price) : f.price,
        currency: p.currency ?? f.currency,
        source_url: p.final_url ?? f.source_url,
      }));
      toast.success("Dados extraídos! Revise antes de salvar.");
    } catch (e) {
      toast.error("Erro ao extrair dados");
    } finally {
      setExtracting(false);
    }
  };

  const onSave = async () => {
    if (!form.title.trim()) { toast.error("Título obrigatório"); return; }
    if (!form.affiliate_url.trim()) { toast.error("Link de afiliado obrigatório"); return; }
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
    <div className="space-y-4">
      <div className="rounded-2xl border border-border bg-card p-4 space-y-3">
        <Label htmlFor="affiliate_url">Link de afiliado</Label>
        <div className="flex gap-2">
          <Input
            id="affiliate_url"
            placeholder="https://..."
            value={form.affiliate_url}
            onChange={(e) => setForm({ ...form, affiliate_url: e.target.value })}
          />
          <Button type="button" onClick={onExtract} disabled={extracting} className="rounded-full shrink-0">
            <Sparkles className="mr-1.5 h-4 w-4" /> {extracting ? "Lendo..." : "Extrair"}
          </Button>
        </div>
        <p className="text-xs text-muted-foreground">Tentamos preencher os campos automaticamente a partir do link. Você pode editar tudo abaixo.</p>
      </div>

      <div>
        <Label htmlFor="title">Título</Label>
        <Input id="title" value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} />
      </div>

      <div className="grid grid-cols-3 gap-2">
        <div className="col-span-2">
          <Label htmlFor="price">Preço</Label>
          <Input id="price" inputMode="decimal" placeholder="0.00" value={form.price} onChange={(e) => setForm({ ...form, price: e.target.value })} />
        </div>
        <div>
          <Label htmlFor="currency">Moeda</Label>
          <Input id="currency" value={form.currency} onChange={(e) => setForm({ ...form, currency: e.target.value.toUpperCase() })} />
        </div>
      </div>

      <div>
        <Label htmlFor="image">Imagem (URL)</Label>
        <Input id="image" value={form.image_url} onChange={(e) => setForm({ ...form, image_url: e.target.value })} />
        {form.image_url && (
          <img src={form.image_url} alt="preview" className="mt-2 h-32 w-32 rounded-xl object-contain bg-white border border-border p-2" />
        )}
      </div>

      <div>
        <Label>Categoria</Label>
        <Select value={form.category_id ?? "none"} onValueChange={(v) => setForm({ ...form, category_id: v === "none" ? null : v })}>
          <SelectTrigger><SelectValue placeholder="Selecionar" /></SelectTrigger>
          <SelectContent>
            <SelectItem value="none">Sem categoria</SelectItem>
            {cats.map((c) => <SelectItem key={c.id} value={c.id}>{c.name}</SelectItem>)}
          </SelectContent>
        </Select>
      </div>

      <div>
        <Label htmlFor="desc">Descrição</Label>
        <Textarea id="desc" rows={4} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
      </div>

      <div className="flex gap-2 pt-2">
        <Button onClick={onSave} disabled={saving} className="flex-1 rounded-full h-11 font-semibold">
          {saving ? "Salvando..." : "Salvar produto"}
        </Button>
        <Button variant="outline" onClick={() => navigate({ to: "/admin" })} className="rounded-full h-11">Cancelar</Button>
      </div>
    </div>
  );
}
