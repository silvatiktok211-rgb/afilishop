import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { Label } from "@/components/ui/label";
import {
  Loader2,
  CheckCircle2,
  XCircle,
  AlertTriangle,
  Eye,
  Clock,
} from "lucide-react";
import { toast } from "sonner";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
  DialogTrigger,
} from "@/components/ui/dialog";

export const Route = createFileRoute("/_app/admin/vendedores")({
  component: AdminSellersPage,
});

type ApplicationStatus =
  | "submitted"
  | "under_review"
  | "needs_correction"
  | "approved"
  | "rejected";

type Application = {
  id: string;
  user_id: string;
  full_name: string;
  document_type: "cpf" | "cnpj";
  document_number: string;
  document_url: string | null;
  selfie_url: string | null;
  address_proof_url: string | null;
  bank_data: any;
  status: ApplicationStatus;
  rejection_reason: string | null;
  admin_notes: string | null;
  submitted_at: string;
  profile?: { display_name: string | null; avatar_url: string | null };
};

const STATUS_TABS: { key: ApplicationStatus | "all"; label: string }[] = [
  { key: "submitted", label: "Novas" },
  { key: "under_review", label: "Em análise" },
  { key: "needs_correction", label: "Correção" },
  { key: "approved", label: "Aprovadas" },
  { key: "rejected", label: "Reprovadas" },
  { key: "all", label: "Todas" },
];

function AdminSellersPage() {
  const [apps, setApps] = useState<Application[]>([]);
  const [loading, setLoading] = useState(true);
  const [tab, setTab] = useState<ApplicationStatus | "all">("submitted");

  async function load() {
    setLoading(true);
    let q = (supabase as any)
      .from("seller_applications")
      .select("*")
      .order("submitted_at", { ascending: false });
    if (tab !== "all") q = q.eq("status", tab);
    const { data, error } = await q;
    if (error) toast.error(error.message);

    const rows = (data ?? []) as Application[];
    if (rows.length) {
      const ids = Array.from(new Set(rows.map((r) => r.user_id)));
      const { data: profs } = await supabase
        .from("profiles")
        .select("id,display_name,avatar_url")
        .in("id", ids);
      const map = new Map<string, any>();
      (profs ?? []).forEach((p: any) => map.set(p.id, p));
      rows.forEach((r) => (r.profile = map.get(r.user_id)));
    }
    setApps(rows);
    setLoading(false);
  }

  useEffect(() => {
    void load();
  }, [tab]);

  return (
    <div className="max-w-4xl mx-auto p-4 pb-24 space-y-4">
      <header>
        <h1 className="text-2xl font-black">Solicitações de vendedor</h1>
        <p className="text-sm text-muted-foreground">
          Aprove, reprove ou solicite correção de documentos
        </p>
      </header>

      <div className="flex gap-1.5 overflow-x-auto no-scrollbar -mx-4 px-4 pb-1">
        {STATUS_TABS.map((t) => (
          <button
            key={t.key}
            onClick={() => setTab(t.key)}
            className={`px-3.5 py-1.5 rounded-full text-sm font-semibold whitespace-nowrap transition ${
              tab === t.key
                ? "bg-orange-500 text-white"
                : "bg-muted text-muted-foreground hover:bg-muted/70"
            }`}
          >
            {t.label}
          </button>
        ))}
      </div>

      {loading ? (
        <div className="flex justify-center py-16">
          <Loader2 className="h-6 w-6 animate-spin text-orange-500" />
        </div>
      ) : apps.length === 0 ? (
        <div className="text-center py-16 text-sm text-muted-foreground">
          Nenhuma solicitação nesta categoria
        </div>
      ) : (
        <div className="space-y-2">
          {apps.map((a) => (
            <ApplicationRow key={a.id} app={a} onChanged={load} />
          ))}
        </div>
      )}
    </div>
  );
}

function ApplicationRow({
  app,
  onChanged,
}: {
  app: Application;
  onChanged: () => void;
}) {
  const [open, setOpen] = useState(false);

  const statusStyles: Record<ApplicationStatus, string> = {
    submitted: "bg-blue-500/10 text-blue-600",
    under_review: "bg-amber-500/10 text-amber-600",
    needs_correction: "bg-orange-500/10 text-orange-600",
    approved: "bg-emerald-500/10 text-emerald-600",
    rejected: "bg-red-500/10 text-red-600",
  };
  const statusLabels: Record<ApplicationStatus, string> = {
    submitted: "Nova",
    under_review: "Em análise",
    needs_correction: "Correção",
    approved: "Aprovada",
    rejected: "Reprovada",
  };

  return (
    <div className="rounded-xl border bg-card p-3 flex items-center gap-3">
      <div className="h-10 w-10 rounded-full bg-muted overflow-hidden shrink-0">
        {app.profile?.avatar_url && (
          <img src={app.profile.avatar_url} className="h-full w-full object-cover" />
        )}
      </div>
      <div className="flex-1 min-w-0">
        <p className="font-semibold text-sm truncate">{app.full_name}</p>
        <p className="text-xs text-muted-foreground truncate">
          @{app.profile?.display_name ?? "usuário"} · {app.document_type.toUpperCase()}
        </p>
      </div>
      <span
        className={`text-xs font-semibold px-2 py-1 rounded-full ${statusStyles[app.status]}`}
      >
        {statusLabels[app.status]}
      </span>
      <Dialog open={open} onOpenChange={setOpen}>
        <DialogTrigger asChild>
          <Button size="sm" variant="outline" className="rounded-full">
            <Eye className="h-4 w-4" />
          </Button>
        </DialogTrigger>
        <DialogContent className="max-w-lg max-h-[90vh] overflow-y-auto">
          <ReviewPanel
            app={app}
            onDone={() => {
              setOpen(false);
              onChanged();
            }}
          />
        </DialogContent>
      </Dialog>
    </div>
  );
}

function ReviewPanel({ app, onDone }: { app: Application; onDone: () => void }) {
  const [busy, setBusy] = useState(false);
  const [reason, setReason] = useState(app.rejection_reason ?? "");
  const [notes, setNotes] = useState(app.admin_notes ?? "");
  const [storeName, setStoreName] = useState(app.full_name);
  const [storeSlug, setStoreSlug] = useState(
    slugify(app.profile?.display_name ?? app.full_name),
  );
  const [signedUrls, setSignedUrls] = useState<{
    doc?: string;
    selfie?: string;
    addr?: string;
  }>({});

  useEffect(() => {
    void (async () => {
      const paths = [app.document_url, app.selfie_url, app.address_proof_url].filter(
        Boolean,
      ) as string[];
      if (!paths.length) return;
      const { data } = await supabase.storage
        .from("kyc-docs")
        .createSignedUrls(paths, 60 * 30);
      const map: any = {};
      (data ?? []).forEach((r, i) => {
        if (i === 0 && app.document_url) map.doc = r.signedUrl;
        if (app.document_url && i === 1 && app.selfie_url) map.selfie = r.signedUrl;
        if (!app.document_url && i === 0 && app.selfie_url) map.selfie = r.signedUrl;
        if (i === paths.length - 1 && app.address_proof_url) map.addr = r.signedUrl;
      });
      // simpler safer mapping:
      const pathToKey: Record<string, "doc" | "selfie" | "addr"> = {};
      if (app.document_url) pathToKey[app.document_url] = "doc";
      if (app.selfie_url) pathToKey[app.selfie_url] = "selfie";
      if (app.address_proof_url) pathToKey[app.address_proof_url] = "addr";
      const clean: any = {};
      (data ?? []).forEach((r) => {
        const key = pathToKey[r.path ?? ""];
        if (key) clean[key] = r.signedUrl;
      });
      setSignedUrls(clean);
    })();
  }, [app.id]);

  async function updateStatus(status: ApplicationStatus, extra: any = {}) {
    setBusy(true);
    const { error } = await (supabase as any)
      .from("seller_applications")
      .update({
        status,
        admin_notes: notes || null,
        ...extra,
      })
      .eq("id", app.id);
    setBusy(false);
    if (error) {
      toast.error(error.message);
      return;
    }
    toast.success("Atualizado");
    onDone();
  }

  async function approve() {
    if (!storeName.trim() || !storeSlug.trim()) {
      toast.error("Preencha nome e slug da loja");
      return;
    }
    setBusy(true);
    const { error } = await (supabase as any).rpc(
      "admin_approve_seller_application",
      {
        _application_id: app.id,
        _store_name: storeName.trim(),
        _store_slug: storeSlug.trim(),
      },
    );
    if (notes) {
      await (supabase as any)
        .from("seller_applications")
        .update({ admin_notes: notes })
        .eq("id", app.id);
    }
    setBusy(false);
    if (error) {
      toast.error(error.message);
      return;
    }
    toast.success("Vendedor aprovado! Loja criada.");
    onDone();
  }

  return (
    <>
      <DialogHeader>
        <DialogTitle>{app.full_name}</DialogTitle>
      </DialogHeader>

      <div className="space-y-4 mt-2">
        <div className="grid grid-cols-2 gap-2 text-sm">
          <Info label="Tipo" value={app.document_type.toUpperCase()} />
          <Info label="Documento" value={app.document_number} />
          {app.bank_data?.pix && <Info label="PIX" value={app.bank_data.pix} />}
          {app.bank_data?.bank && <Info label="Banco" value={app.bank_data.bank} />}
        </div>

        <div className="grid grid-cols-3 gap-2">
          <DocThumb label="Documento" url={signedUrls.doc} />
          <DocThumb label="Selfie" url={signedUrls.selfie} />
          <DocThumb label="Endereço" url={signedUrls.addr} />
        </div>

        <div>
          <Label>Notas internas</Label>
          <Textarea
            rows={2}
            value={notes}
            onChange={(e) => setNotes(e.target.value)}
            placeholder="Anotações (não visível ao usuário exceto o motivo)"
          />
        </div>

        <div className="rounded-xl border p-3 space-y-2 bg-emerald-500/5">
          <div className="text-sm font-semibold flex items-center gap-1.5">
            <CheckCircle2 className="h-4 w-4 text-emerald-500" />
            Aprovar e criar loja
          </div>
          <div>
            <Label className="text-xs">Nome da loja</Label>
            <Input
              value={storeName}
              onChange={(e) => setStoreName(e.target.value)}
            />
          </div>
          <div>
            <Label className="text-xs">Slug (URL)</Label>
            <Input
              value={storeSlug}
              onChange={(e) => setStoreSlug(slugify(e.target.value))}
            />
            <p className="text-[10px] text-muted-foreground mt-1">
              afilishop.com/loja/{storeSlug || "..."}
            </p>
          </div>
          <Button
            disabled={busy}
            onClick={approve}
            className="w-full bg-emerald-600 hover:bg-emerald-700 text-white"
          >
            {busy ? <Loader2 className="h-4 w-4 animate-spin" /> : "Aprovar"}
          </Button>
        </div>

        <div className="rounded-xl border p-3 space-y-2 bg-orange-500/5">
          <div className="text-sm font-semibold flex items-center gap-1.5">
            <AlertTriangle className="h-4 w-4 text-orange-500" />
            Solicitar correção
          </div>
          <Textarea
            rows={2}
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            placeholder="Diga ao usuário o que corrigir"
          />
          <Button
            disabled={busy}
            variant="outline"
            onClick={() =>
              updateStatus("needs_correction", { rejection_reason: reason })
            }
            className="w-full"
          >
            Pedir correção
          </Button>
        </div>

        <div className="rounded-xl border p-3 space-y-2 bg-red-500/5">
          <div className="text-sm font-semibold flex items-center gap-1.5">
            <XCircle className="h-4 w-4 text-red-500" />
            Reprovar
          </div>
          <Button
            disabled={busy}
            variant="outline"
            onClick={() =>
              updateStatus("rejected", { rejection_reason: reason || "Reprovado" })
            }
            className="w-full text-red-600 border-red-200 hover:bg-red-50"
          >
            Reprovar
          </Button>
        </div>

        {app.status === "submitted" && (
          <Button
            disabled={busy}
            variant="ghost"
            className="w-full"
            onClick={() => updateStatus("under_review")}
          >
            <Clock className="h-4 w-4 mr-2" />
            Marcar como "em análise"
          </Button>
        )}
      </div>
    </>
  );
}

function Info({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-lg bg-muted/50 p-2">
      <p className="text-[10px] text-muted-foreground uppercase">{label}</p>
      <p className="font-medium truncate">{value}</p>
    </div>
  );
}

function DocThumb({ label, url }: { label: string; url?: string }) {
  return (
    <a
      href={url}
      target="_blank"
      rel="noopener"
      className="block rounded-lg border overflow-hidden aspect-square bg-muted relative group"
    >
      {url ? (
        url.toLowerCase().includes(".pdf") ? (
          <div className="h-full w-full flex flex-col items-center justify-center text-xs">
            📄 PDF
          </div>
        ) : (
          <img
            src={url}
            alt={label}
            className="h-full w-full object-cover"
          />
        )
      ) : (
        <div className="h-full w-full flex items-center justify-center text-xs text-muted-foreground">
          —
        </div>
      )}
      <div className="absolute inset-x-0 bottom-0 bg-gradient-to-t from-black/70 to-transparent p-1 text-white text-[10px] font-semibold text-center">
        {label}
      </div>
    </a>
  );
}

function slugify(s: string) {
  return s
    .toLowerCase()
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 40);
}
