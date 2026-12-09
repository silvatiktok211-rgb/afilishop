import { useRef, useState } from "react";
import { useServerFn } from "@tanstack/react-start";
import { ShieldCheck } from "lucide-react";
import { Button } from "@/components/ui/button";
import { testVideoCopyScan } from "@/lib/srv/video-copy.functions";

const messages = {
  empty: "Não há tarefas prontas para análise.",
  checked: "Impressão digital registrada. Nenhuma publicação foi alterada.",
  retry: "Não foi possível analisar o arquivo. A fila controla as tentativas.",
  stale: "A tarefa mudou durante a análise. O resultado não foi gravado.",
} as const;

export function VideoCopyTestCard() {
  const run = useServerFn(testVideoCopyScan);
  const inFlight = useRef(false);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState("");
  const onRun = async () => {
    if (inFlight.current) return;
    inFlight.current = true;
    setBusy(true);
    setMessage("");
    try {
      const result = await run();
      setMessage(messages[result.status] ?? "Resultado não reconhecido.");
    } catch {
      setMessage("Teste indisponível. Confira a sessão de administrador e o servidor.");
    } finally {
      inFlight.current = false;
      setBusy(false);
    }
  };
  return (
    <section className="mb-8 rounded-2xl border bg-card p-5 space-y-3">
      <h2 className="flex items-center gap-2 text-lg font-bold">
        <ShieldCheck className="h-5 w-5 text-primary" /> Proteção de vídeos — teste manual
      </h2>
      <p className="text-sm text-muted-foreground">
        Analisa um arquivo existente por vez, até 50 MB. Não bloqueia vídeos,
        não altera o feed e não utiliza serviços de IA.
        A identificação de arquivos idênticos não comprova autoria.
      </p>
      <Button type="button" variant="outline" onClick={onRun} disabled={busy}>
        {busy ? "Analisando..." : "Analisar 1 vídeo da fila"}
      </Button>
      <p role="status" aria-live="polite" className="text-sm">{message}</p>
    </section>
  );
}
