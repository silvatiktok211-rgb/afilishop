import { useEffect, useState } from "react";
import { Link as LinkIcon, Copy, Save, Crown, Loader2, Search, ShoppingBag, Check, X, Trash2 } from "lucide-react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { useSubscription } from "@/hooks/useSubscription";
import { useServerFn } from "@tanstack/react-start";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Button } from "@/components/ui/button";
import { toast } from "sonner";
import { fetchMLProduct, saveMLProduct, deleteMLProduct, listMyMLProducts } from "@/lib/server-functions";
import { formatPrice } from "@/lib/format";

type LinkRow = { slot_index: number; url: string; affiliate_url: string | null };

export function VipAffiliateLinks() {
  const { user } = useAuth();
  const { sub, plan, loading: subLoading } = useSubscription();
  const [links, setLinks] = useState<Record<number, string>>({});
  const [affiliateLinks, setAffiliateLinks] = useState<Record<number, string>>({});
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);

  // ML state per slot
  const fetchML = useServerFn(fetchMLProduct);
  const saveML = useServerFn(saveMLProduct);
  const deleteML = useServerFn(deleteMLProduct);
  const listML = useServerFn(listMyMLProducts);
  const [mlSaved, setMlSaved] = useState<Record<number, any>>({});
  const [mlPreview, setMlPreview] = useState<Record<number, any>>({});
  const [mlBusy, setMlBusy] = useState<Record<number, boolean>>({});

  const slotsTotal = sub?.slots_total ?? 0;

  useEffect(() => {
    if (!user) return;
    (async () => {
      setLoading(true);
      const { data } = await supabase
        .from("vip_affiliate_links")
        .select("slot_index, url, affiliate_url")
        .eq("user_id", user.id);
      const map: Record<number, string> = {};
      const affMap: Record<number, string> = {};
      (data as LinkRow[] | null)?.forEach((r) => { 
        map[r.slot_index] = r.url || ""; 
        affMap[r.slot_index] = r.affiliate_url || "";
      });
      setLinks(map);
      setAffiliateLinks(affMap);
      try {
        const { products } = await listML();
        const m: Record<number, any> = {};
        for (const p of products as any[]) m[p.slot_number] = p;
        setMlSaved(m);
      } catch {}
      setLoading(false);
    })();
  }, [user]);

  const handleCopy = async (url: string) => {
    if (!url) return;
    try { await navigator.clipboard.writeText(url); toast.success("Link copiado!"); }
    catch { toast.error("Não foi possível copiar"); }
  };

  const handleSave = async () => {
    if (!user) return;
    setSaving(true);
    try {
      const payload = Array.from({ length: slotsTotal }, (_, i) => ({
        user_id: user.id,
        slot_index: i + 1,
        url: (links[i + 1] || "").trim(),
        affiliate_url: (affiliateLinks[i + 1] || "").trim(),
      }));
      const { error } = await supabase
        .from("vip_affiliate_links")
        .upsert(payload, { onConflict: "user_id,slot_index" });
      if (error) throw error;
      toast.success("Links salvos!");
    } catch (e: any) {
      toast.error("Erro ao salvar: " + e.message);
    } finally {
      setSaving(false);
    }
  };

  const onFetchML = async (idx: number) => {
    const url = (links[idx] || "").trim();
    if (!url) { toast.error("Cole um link primeiro"); return; }
    setMlBusy((b) => ({ ...b, [idx]: true }));
      try {
        const preview = await fetchML({ data: { url } });
        // Merge the affiliate link into the preview so it's saved correctly
        const affUrl = (affiliateLinks[idx] || "").trim();
        setMlPreview((p) => ({ ...p, [idx]: { ...preview, affiliate_link: affUrl || preview.affiliate_link, original_affiliate_url: affUrl || url } }));
      } catch (e: any) {
      toast.error("❌ " + e.message);
    } finally {
      setMlBusy((b) => ({ ...b, [idx]: false }));
    }
  };

  const onSaveML = async (idx: number) => {
    const preview = mlPreview[idx];
    if (!preview) return;
    setMlBusy((b) => ({ ...b, [idx]: true }));
    try {
      await saveML({ data: { ...preview, slot_number: idx } });
      toast.success("Produto salvo! Já aparece na Home.");
      setMlSaved((s) => ({ ...s, [idx]: { ...preview, slot_number: idx } }));
      setMlPreview((p) => { const c = { ...p }; delete c[idx]; return c; });
    } catch (e: any) {
      toast.error(e.message);
    } finally {
      setMlBusy((b) => ({ ...b, [idx]: false }));
    }
  };

  const onRemoveML = async (idx: number) => {
    if (!confirm("Remover este produto do slot?")) return;
    try {
      await deleteML({ data: { slot_number: idx } });
      setMlSaved((s) => { const c = { ...s }; delete c[idx]; return c; });
      toast.success("Removido");
    } catch (e: any) {
      toast.error(e.message);
    }
  };

  if (subLoading || loading) {
    return (
      <div className="mt-6 rounded-2xl border bg-card p-6 flex items-center justify-center text-muted-foreground">
        <Loader2 className="h-4 w-4 animate-spin mr-2" /> Carregando links...
      </div>
    );
  }

  if (!sub || slotsTotal < 1) return null;

  return (
    <div className="mt-6 rounded-2xl border border-yellow-300/60 bg-gradient-to-br from-yellow-50 via-white to-orange-50 dark:from-yellow-500/10 dark:via-card dark:to-orange-500/10 p-5 shadow-sm">
      <div className="flex items-center gap-2 mb-1">
        <Crown className="h-5 w-5 text-yellow-500" />
        <h2 className="text-lg font-display font-bold">Meus Links de Afiliado</h2>
      </div>
      <p className="text-xs text-muted-foreground mb-4">
        Plano <span className="font-bold">{plan?.name || "atual"}</span> · {slotsTotal}{" "}
        {slotsTotal === 1 ? "slot disponível" : "slots disponíveis"} ·{" "}
        <span className="text-yellow-700 font-bold">Cole um link do Mercado Livre e clique em Buscar produto</span>
      </p>

      <div className="space-y-4 max-h-[560px] overflow-y-auto pr-1">
        {Array.from({ length: slotsTotal }).map((_, i) => {
          const idx = i + 1;
          const saved = mlSaved[idx];
          const preview = mlPreview[idx];
          const busy = mlBusy[idx];
          return (
            <div key={idx} className="rounded-xl border bg-card/60 p-3 space-y-2">
              <Label className="text-xs font-bold">Slot #{idx}</Label>
              <div className="flex gap-2">
                <div className="relative flex-1">
                  <LinkIcon className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-muted-foreground" />
	                    <Input
	                    className="pl-9 rounded-xl"
	                    placeholder="Link do Produto (para pegar foto/preço)..."
	                    value={links[idx] || ""}
	                    onChange={(e) => setLinks((p) => ({ ...p, [idx]: e.target.value }))}
	                  />
	                </div>
	              </div>
	              <div className="flex gap-2">
	                <div className="relative flex-1">
	                  <ShoppingBag className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-muted-foreground" />
	                  <Input
	                    className="pl-9 rounded-xl border-orange-200 focus:border-orange-400"
	                    placeholder="Seu Link de Afiliado (meli.la)..."
	                    value={affiliateLinks[idx] || ""}
	                    onChange={(e) => setAffiliateLinks((p) => ({ ...p, [idx]: e.target.value }))}
	                  />
	                </div>
	                <Button type="button" variant="outline" size="icon" className="shrink-0 rounded-xl"
	                  onClick={() => handleCopy(affiliateLinks[idx] || "")} disabled={!affiliateLinks[idx]} aria-label={`Copiar link ${idx}`}>
	                  <Copy className="h-4 w-4" />
	                </Button>
	              </div>
	              <Button type="button" size="sm" variant="outline" className="w-full rounded-full border-yellow-400 text-yellow-700 hover:bg-yellow-50"
	                onClick={() => onFetchML(idx)} disabled={busy}>
                {busy ? <Loader2 className="h-3.5 w-3.5 mr-2 animate-spin" /> : <Search className="h-3.5 w-3.5 mr-2" />}
                {busy ? "Buscando no Mercado Livre..." : "🔍 Buscar produto"}
              </Button>

              {preview && (
                <div className="rounded-xl border-2 border-yellow-400 bg-white p-3 space-y-2">
                  <div className="flex gap-3">
                    {preview.thumbnail && (
                      <img src={preview.thumbnail} alt="" className="h-20 w-20 object-contain rounded-lg bg-muted" />
                    )}
                    <div className="flex-1 min-w-0">
                      <p className="text-sm font-bold line-clamp-2">{preview.title}</p>
                      <div className="flex items-center gap-2 mt-1">
                        <span className="text-base font-black text-[#FF6B00]">{formatPrice(preview.current_price, "BRL")}</span>
                        {preview.original_price && preview.original_price > preview.current_price && (
                          <span className="text-xs line-through text-muted-foreground">{formatPrice(preview.original_price, "BRL")}</span>
                        )}
                        {preview.discount_percentage > 0 && (
                          <span className="text-[10px] px-1.5 py-0.5 rounded-full bg-[#FF6B00] text-white font-black">
                            -{preview.discount_percentage}%
                          </span>
                        )}
                      </div>
                      <p className={`text-xs mt-1 font-bold ${preview.availability ? "text-green-600" : "text-red-600"}`}>
                        {preview.availability ? "✅ Em estoque" : "❌ Esgotado"}
                      </p>
                      {preview.ml_category_path?.length > 0 && (
                        <p className="text-[10px] text-muted-foreground mt-1 truncate">
                          📂 {preview.ml_category_path.join(" › ")}
                          {preview.local_category_id ? " ✓" : " (sem correspondência local)"}
                        </p>
                      )}
                    </div>
                  </div>
                  {preview.description && (
                    <p className="text-xs text-muted-foreground line-clamp-2">{preview.description}</p>
                  )}
                  <div className="flex gap-2">
                    <Button size="sm" className="flex-1 rounded-full bg-[#FF6B00] hover:bg-orange-600"
                      onClick={() => onSaveML(idx)} disabled={busy}>
                      <Check className="h-3.5 w-3.5 mr-1" /> Salvar no slot
                    </Button>
                    <Button size="sm" variant="ghost" className="rounded-full"
                      onClick={() => setMlPreview((p) => { const c = { ...p }; delete c[idx]; return c; })}>
                      <X className="h-3.5 w-3.5 mr-1" /> Cancelar
                    </Button>
                  </div>
                </div>
              )}

              {saved && !preview && (
                <div className="rounded-xl bg-green-50 border border-green-200 p-2 flex items-center gap-2">
                  {saved.thumbnail && <img src={saved.thumbnail} className="h-10 w-10 object-contain rounded" />}
                  <div className="flex-1 min-w-0">
                    <p className="text-xs font-bold line-clamp-1">{saved.title}</p>
                    <p className="text-xs text-[#FF6B00] font-black">{formatPrice(saved.current_price, "BRL")}</p>
                  </div>
                  <Button size="icon" variant="ghost" className="h-7 w-7" onClick={() => onRemoveML(idx)} aria-label="Remover">
                    <Trash2 className="h-3.5 w-3.5 text-destructive" />
                  </Button>
                </div>
              )}
            </div>
          );
        })}
      </div>

      <Button
        onClick={handleSave}
        disabled={saving}
        className="mt-4 w-full rounded-full font-bold bg-gradient-to-r from-yellow-500 to-orange-500 hover:from-yellow-600 hover:to-orange-600 text-white"
      >
        {saving ? <Loader2 className="h-4 w-4 mr-2 animate-spin" /> : <Save className="h-4 w-4 mr-2" />}
        Salvar links simples
      </Button>
    </div>
  );
}
