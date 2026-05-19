import { createFileRoute, Link } from "@tanstack/react-router";
import { ArrowLeft, ShoppingBag, Info } from "lucide-react";
import { Button } from "@/components/ui/button";
import { MLIntegrationCard } from "@/components/admin/MLIntegrationCard";

export const Route = createFileRoute("/_app/admin/integracoes/ml")({
  component: MLAdminPage,
});

function MLAdminPage() {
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

      <div className="rounded-2xl border border-blue-200 bg-blue-50/60 dark:bg-blue-950/30 dark:border-blue-900 p-4 text-xs text-blue-900 dark:text-blue-200">
        <p className="font-bold mb-1 flex items-center gap-1">
          <Info className="h-3.5 w-3.5" /> Como funciona
        </p>
        <ol className="list-decimal pl-4 space-y-0.5">
          <li>Clique em <b>Conectar com Mercado Livre</b> e autorize a aplicação.</li>
          <li>O Mercado Livre redireciona de volta com um código de autorização.</li>
          <li>O servidor troca o código por um token (PKCE) e armazena com segurança.</li>
          <li>Os tokens são renovados automaticamente a cada 5 horas via job programado.</li>
          <li>Usuários VIP poderão importar produtos pelo link do ML automaticamente.</li>
        </ol>
        <p className="mt-2 opacity-80">As credenciais (Client ID / Secret) e tokens nunca são expostos no frontend.</p>
      </div>
    </div>
  );
}
