import { useEffect, useState } from "react";
import { Link as LinkIcon, Copy, Save, Crown, Loader2 } from "lucide-react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { useSubscription } from "@/hooks/useSubscription";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Button } from "@/components/ui/button";
import { toast } from "sonner";

type LinkRow = { slot_index: number; url: string };

export function VipAffiliateLinks() {
  const { user } = useAuth();
  const { sub, plan, loading: subLoading } = useSubscription();
  const [links, setLinks] = useState<Record<number, string>>({});
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);

  const slotsTotal = sub?.slots_total ?? 0;

  useEffect(() => {
    if (!user) return;
    (async () => {
      setLoading(true);
      const { data } = await supabase
        .from("vip_affiliate_links")
        .select("slot_index, url")
        .eq("user_id", user.id);
      const map: Record<number, string> = {};
      (data as LinkRow[] | null)?.forEach((r) => {
        map[r.slot_index] = r.url || "";
      });
      setLinks(map);
      setLoading(false);
    })();
  }, [user]);

  const handleCopy = async (url: string) => {
    if (!url) return;
    try {
      await navigator.clipboard.writeText(url);
      toast.success("Link copiado!");
    } catch {
      toast.error("Não foi possível copiar");
    }
  };

  const handleSave = async () => {
    if (!user) return;
    setSaving(true);
    try {
      const payload = Array.from({ length: slotsTotal }, (_, i) => ({
        user_id: user.id,
        slot_index: i + 1,
        url: (links[i + 1] || "").trim(),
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
        {slotsTotal === 1 ? "slot disponível" : "slots disponíveis"}
      </p>

      <div className="space-y-3 max-h-[420px] overflow-y-auto pr-1">
        {Array.from({ length: slotsTotal }).map((_, i) => {
          const idx = i + 1;
          return (
            <div key={idx} className="space-y-1.5">
              <Label className="text-xs">Link Afiliado #{idx}</Label>
              <div className="flex gap-2">
                <div className="relative flex-1">
                  <LinkIcon className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-muted-foreground" />
                  <Input
                    className="pl-9 rounded-xl"
                    placeholder="Cole aqui seu link do Mercado Livre..."
                    value={links[idx] || ""}
                    onChange={(e) => setLinks((p) => ({ ...p, [idx]: e.target.value }))}
                  />
                </div>
                <Button
                  type="button"
                  variant="outline"
                  size="icon"
                  className="shrink-0 rounded-xl"
                  onClick={() => handleCopy(links[idx] || "")}
                  disabled={!links[idx]}
                  aria-label={`Copiar link ${idx}`}
                >
                  <Copy className="h-4 w-4" />
                </Button>
              </div>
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
        Salvar links
      </Button>
    </div>
  );
}
