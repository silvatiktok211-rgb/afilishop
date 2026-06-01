import { useEffect, useState } from "react";
import { Link } from "@tanstack/react-router";
import { useServerFn } from "@tanstack/react-start";
import { Trophy, Lock } from "lucide-react";
import { getProductRanking } from "@/lib/srv/engagement.functions";

const TIER_NAMES = ["Iniciante", "Empreendedor", "Professional", "Dominante"] as const;

export function PosicaoProduto({ productId }: { productId: string }) {
  const fetchRanking = useServerFn(getProductRanking);
  const [r, setR] = useState<any>(null);

  useEffect(() => {
    let mounted = true;
    fetchRanking({ data: { productId } })
      .then((d) => mounted && setR(d))
      .catch(() => {});
    return () => { mounted = false; };
  }, [fetchRanking, productId]);

  if (!r || !r.posicao) return null;

  const proximoPlano = TIER_NAMES[Math.min((r.plano_atual ?? 0) + 1, 3)];
  const planosAcima = r.planos_acima_count ?? 0;

  return (
    <div className="mt-2 rounded-lg bg-muted/60 px-2.5 py-2 text-[11px] space-y-1">
      <div className="flex items-center gap-1.5 font-semibold text-foreground">
        <Trophy className="h-3.5 w-3.5 text-amber-500" />
        Sua posição: {r.posicao}º de {r.total_vendedores}
      </div>
      {planosAcima > 0 && (
        <>
          <div className="flex items-center gap-1 text-muted-foreground">
            <Lock className="h-3 w-3" /> {planosAcima} {planosAcima === 1 ? "vendedor" : "vendedores"} de plano superior à frente
          </div>
          <Link
            to="/planos"
            className="block text-primary font-medium hover:underline"
          >
            💡 Suba para {proximoPlano} →
          </Link>
        </>
      )}
    </div>
  );
}
