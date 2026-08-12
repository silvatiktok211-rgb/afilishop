import { createFileRoute, Link } from "@tanstack/react-router";
import { ArrowLeft, ShoppingBag, Info, RefreshCw, Loader2 } from "lucide-react";
import { useState } from "react";
import { useServerFn } from "@tanstack/react-start";
import { Button } from "@/components/ui/button";
import { toast } from "sonner";
import { MLIntegrationCard } from "@/components/admin/MLIntegrationCard";
import { VipSearchDebugPanel } from "@/components/admin/VipSearchDebugPanel";
import { backfillMLProducts } from "@/lib/server-functions";

export const Route = createFileRoute("/_app/admin/integracoes/ml")({
  component: MLAdminPage,
});

function MLAdminPage() {
  const backfill = useServerFn(backfillMLProducts);
  const [busy, setBusy] = useState(false);

  const onBackfill = async () => {
    if (!confirm("Re-sincronizar todos os produtos do Mercado Livre? Isso atualiza título, fotos, preços, descrição e categoria de cada produto cadastrado, preservando o link de afiliado.")) return;
    setBusy(true);
    try {
      const r: any = await backfill();
      toast.success(`Atualizados: ${r.updated} · Falhas: ${r.failed} · Ignorados: ${r.skipped}`);
    } catch (e: any) {
      toast.error(e?.message || "Falha ao sincronizar");
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="px-4 py-6 max-w-3xl mx-auto space-y-6">
      <div className="flex items-center gap-3">
        <Button asChild variant="ghost" size="icon" className="rounded-xl">
          <Link to="/admin"><ArrowLeft className="h-4 w-4" /></Link>
        </Button>
        <div className="flex-1">
          <h1 className="text-2xl font-display font-black flex items-center gap-2">
            <ShoppingBag className="h-6 w-6 text-yellow-500" /> Mercado Livre
          </h1>
          <p className="text-xs text-muted-foreground">Integração oficial via OAuth (PKCE)</p>
        </div>
      </div>

      <MLIntegrationCard />
      <VipSearchDebugPanel />

      <div className="rounded-2xl border border-border bg-card p-5 space-y-3">
        <h2 className="font-display font-bold text-lg">Re-sincronizar produtos existentes</h2>
        <p className="text-xs text-muted-foreground">
          Resolve os links curtos (meli.la) salvos, busca os dados atualizados na API do Mercado Livre e
          atualiza título, fotos, preços, descrição, frete e categoria. O link de afiliado original é
          preservado para manter sua comissão.
        </p>
        <Button onClick={onBackfill} disabled={busy} className="rounded-full">
          {busy ? <Loader2 className="h-4 w-4 mr-2 animate-spin" /> : <RefreshCw className="h-4 w-4 mr-2" />}
          {busy ? "Sincronizando..." : "Sincronizar agora"}
        </Button>
      </div>

      <div className="rounded-2xl border border-blue-200 bg-blue-50/60 dark:bg-blue-950/30 dark:border-blue-900 p-4 text-xs text-blue-900 dark:text-blue-200">
        <p className="font-bold mb-1 flex items-center gap-1">
          <Info className="h-3.5 w-3.5" /> Como funciona
        </p>
        <ol className="list-decimal pl-4 space-y-0.5">
          <li>Clique em <b>Conectar com Mercado Livre</b> e autorize a aplicação.</li>
          <li>O Mercado Livre redireciona de volta com um código de autorização.</li>
          <li>O servidor troca o código por um token (PKCE) e armazena com segurança.</li>
          <li>Os tokens são renovados automaticamente a cada 5 horas via job programado.</li>
          <li>Admin e usuários VIP podem importar produtos por link curto, link direto ou ID MLB.</li>
        </ol>
      </div>
    </div>
  );
}

