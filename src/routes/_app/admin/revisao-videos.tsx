import { createFileRoute, Link } from "@tanstack/react-router";
import { ArrowLeft } from "lucide-react";
import { VideoReviewQueue } from "@/components/admin/VideoReviewQueue";
import { Button } from "@/components/ui/button";

export const Route = createFileRoute("/_app/admin/revisao-videos")({
  component: AdminVideoReviewPage,
  head: () => ({
    meta: [
      { title: "Revisão de vídeos | Administração AfiliShop" },
      { name: "description", content: "Central exclusiva de revisão de vídeos e sinais de moderação por inteligência artificial." },
    ],
  }),
});

function AdminVideoReviewPage() {
  return (
    <main className="mx-auto w-full max-w-6xl space-y-5 px-4 py-5 sm:px-6">
      <div className="flex flex-wrap items-center gap-3">
        <Button asChild size="sm" variant="outline">
          <Link to="/admin"><ArrowLeft className="mr-2 h-4 w-4" /> Voltar ao painel</Link>
        </Button>
        <div>
          <h1 className="text-2xl font-bold">Revisão de vídeos</h1>
          <p className="text-sm text-muted-foreground">
            Assista às publicações, confira os alertas da IA e registre decisões com justificativa.
          </p>
        </div>
      </div>
      <VideoReviewQueue />
    </main>
  );
}
