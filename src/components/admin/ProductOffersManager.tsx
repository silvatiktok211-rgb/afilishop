import { useEffect, useState, type FormEvent } from "react";
import { Plus, Trash2 } from "lucide-react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { formatPrice } from "@/lib/format";
import { detectStore } from "@/lib/store-detector";

type Offer = { id: string; store: string; url: string; price: number | null; currency: string };

export function ProductOffersManager({ productId }: { productId: string }) {
  const [rows, setRows] = useState<Offer[]>([]);
  const [form, setForm] = useState({ store: "", url: "", price: "" });
  const [saving, setSaving] = useState(false);

  const load = async () => {
    const { data } = await supabase
      .from("product_offers")
      .select("id,store,url,price,currency")
      .eq("product_id", productId);
    setRows((data as Offer[]) ?? []);
  };
  useEffect(() => { load(); }, [productId]);

  const onAdd = async (e: FormEvent) => {
    e.preventDefault();
    if (!form.url.trim()) { toast.error("Informe a URL"); return; }
    setSaving(true);
    const detected = detectStore(form.url);
    const { error } = await supabase.from("product_offers").insert({
      product_id: productId,
      store: form.store.trim() || detected.name,
      url: form.url.trim(),
      price: form.price ? Number(form.price) : null,
      currency: "BRL",
    });
    setSaving(false);
    if (error) { toast.error(error.message); return; }
    toast.success("Oferta adicionada");
    setForm({ store: "", url: "", price: "" });
    load();
  };

  const onDelete = async (id: string) => {
    const { error } = await supabase.from("product_offers").delete().eq("id", id);
    if (error) toast.error(error.message);
    else load();
  };

  return (
    <div className="mt-6 rounded-2xl border border-border bg-card p-4">
      <h2 className="font-display font-semibold mb-3">Ofertas concorrentes</h2>
      <p className="text-xs text-muted-foreground mb-3">Adicione o mesmo produto em outras lojas para ativar o comparador de preços.</p>

      <form onSubmit={onAdd} className="grid grid-cols-12 gap-2 mb-4">
        <Input placeholder="Loja (auto)" value={form.store} onChange={(e) => setForm({ ...form, store: e.target.value })} className="col-span-3" />
        <Input placeholder="URL" value={form.url} onChange={(e) => setForm({ ...form, url: e.target.value })} className="col-span-6" />
        <Input placeholder="Preço" type="number" step="0.01" value={form.price} onChange={(e) => setForm({ ...form, price: e.target.value })} className="col-span-2" />
        <Button type="submit" disabled={saving} size="icon" className="col-span-1"><Plus className="h-4 w-4" /></Button>
      </form>

      {rows.length === 0 ? (
        <p className="text-sm text-muted-foreground">Nenhuma oferta cadastrada.</p>
      ) : (
        <div className="space-y-1.5">
          {rows.map((o) => (
            <div key={o.id} className="flex items-center gap-2 rounded-xl border border-border px-3 py-2">
              <span className="text-sm font-medium flex-1 truncate">{o.store}</span>
              <span className="text-sm price-text">{formatPrice(o.price, o.currency)}</span>
              <Button variant="ghost" size="icon" onClick={() => onDelete(o.id)}><Trash2 className="h-4 w-4 text-destructive" /></Button>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
