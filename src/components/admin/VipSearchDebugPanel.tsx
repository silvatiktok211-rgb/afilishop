import { useState } from "react";
import { useServerFn } from "@tanstack/react-start";
import { Bug, Loader2, Search } from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { assistantGetSearchDebug } from "@/lib/server-functions";

type SearchDebug = {
  request_id: string;
  original_query: string;
  intent: Record<string, unknown> | null;
  product_head: string | null;
  filters: Record<string, unknown>;
  strategy: string;
  api_candidates: number;
  hard_filtered: number;
  ranked_candidates: number;
  final_results: number;
  rejection_stats: Record<string, number>;
  duration_ms: number | null;
  error_code: string | null;
  error_summary: string | null;
  created_at: string;
};

function JsonValue({ value }: { value: unknown }) {
  return <pre className="max-h-36 overflow-auto rounded-lg bg-muted/60 p-2 text-[11px] leading-relaxed">{JSON.stringify(value ?? {}, null, 2)}</pre>;
}

export function VipSearchDebugPanel() {
  const getDebug = useServerFn(assistantGetSearchDebug);
  const [requestId, setRequestId] = useState("");
  const [result, setResult] = useState<SearchDebug | null>(null);
  const [loading, setLoading] = useState(false);

  const load = async () => {
    const id = requestId.trim();
    if (!id) return;
    setLoading(true);
    try {
      const event = await getDebug({ data: { requestId: id } });
      if (!event) {
        setResult(null);
        toast.info("Nenhuma busca foi encontrada para esse identificador.");
        return;
      }
      setResult(event as unknown as SearchDebug);
    } catch (error: any) {
      toast.error(error?.message || "Não foi possível consultar a depuração.");
    } finally {
      setLoading(false);
    }
  };

  return (
    <section className="rounded-2xl border border-violet-200 bg-violet-50/40 p-5 space-y-4 dark:border-violet-900 dark:bg-violet-950/20">
      <div className="flex items-start gap-3">
        <Bug className="mt-0.5 h-5 w-5 text-violet-700 dark:text-violet-300" />
        <div>
          <h2 className="font-display font-bold text-lg">Depuração de busca VIP</h2>
          <p className="text-xs text-muted-foreground">Consulte intenção, filtros, contagens e códigos de falha por ID de requisição. Credenciais não são registradas.</p>
        </div>
      </div>

      <div className="flex gap-2">
        <input
          value={requestId}
          onChange={(event) => setRequestId(event.target.value)}
          placeholder="searchRequestId (UUID)"
          className="h-10 min-w-0 flex-1 rounded-xl border border-border bg-background px-3 text-sm"
        />
        <Button type="button" onClick={load} disabled={loading || !requestId.trim()} className="rounded-xl">
          {loading ? <Loader2 className="h-4 w-4 animate-spin" /> : <Search className="h-4 w-4" />}
          <span className="ml-2">Consultar</span>
        </Button>
      </div>

      {result && (
        <div className="space-y-3 rounded-xl border border-violet-100 bg-background p-3 text-xs dark:border-violet-900">
          <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
            {[
              ["API", result.api_candidates],
              ["Após filtro", result.hard_filtered],
              ["Ranking", result.ranked_candidates],
              ["Enviados", result.final_results],
            ].map(([label, value]) => (
              <div key={String(label)} className="rounded-lg bg-muted/50 p-2">
                <p className="text-[10px] font-bold uppercase text-muted-foreground">{label}</p>
                <p className="text-base font-black">{value}</p>
              </div>
            ))}
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <div><p className="mb-1 font-bold">Consulta e estratégia</p><JsonValue value={{ query: result.original_query, productHead: result.product_head, strategy: result.strategy, durationMs: result.duration_ms, error: result.error_code, summary: result.error_summary }} /></div>
            <div><p className="mb-1 font-bold">Intenção e filtros</p><JsonValue value={{ intent: result.intent, filters: result.filters }} /></div>
          </div>
          <div><p className="mb-1 font-bold">Motivos de rejeição</p><JsonValue value={result.rejection_stats} /></div>
        </div>
      )}
    </section>
  );
}
