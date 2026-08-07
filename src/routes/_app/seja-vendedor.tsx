import { createFileRoute, useNavigate, Link } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import { toast } from "sonner";
import {
  Loader2,
  Upload,
  CheckCircle2,
  Clock,
  AlertTriangle,
  XCircle,
  FileText,
  Store as StoreIcon,
} from "lucide-react";

export const Route = createFileRoute("/_app/seja-vendedor")({
  head: () => {
    const url = "https://afilishop.lovable.app/seja-vendedor";
    const title = "Seja vendedor na AfiliShop — cadastre sua loja";
    const desc =
      "Cadastre sua loja na AfiliShop e venda para milhares de compradores. Perfil de loja verificado, vídeos, lives e links de afiliado.";
    return {
      meta: [
        { title },
        { name: "description", content: desc },
        { property: "og:title", content: title },
        { property: "og:description", content: desc },
        { property: "og:type", content: "website" },
        { property: "og:url", content: url },
        { name: "twitter:title", content: title },
        { name: "twitter:description", content: desc },
      ],
      links: [{ rel: "canonical", href: url }],
    };
  },
  component: SellerApplicationPage,
});


type ApplicationStatus =
  | "submitted"
  | "under_review"
  | "needs_correction"
  | "approved"
  | "rejected";

type Application = {
  id: string;
  status: ApplicationStatus;
  full_name: string;
  document_type: "cpf" | "cnpj";
  document_number: string;
  document_url: string | null;
  selfie_url: string | null;
  address_proof_url: string | null;
  bank_data: Record<string, string> | null;
  rejection_reason: string | null;
  admin_notes: string | null;
  submitted_at: string;
  reviewed_at: string | null;
};

const STATUS_STEPS: { key: ApplicationStatus; label: string }[] = [
  { key: "submitted", label: "Documentação enviada" },
  { key: "under_review", label: "Em análise" },
  { key: "needs_correction", label: "Aguardando correção" },
  { key: "approved", label: "Aprovado" },
  { key: "rejected", label: "Reprovado" },
];

function SellerApplicationPage() {
  const { user, loading: authLoading } = useAuth();
  const navigate = useNavigate();
  const [loading, setLoading] = useState(true);
  const [application, setApplication] = useState<Application | null>(null);

  useEffect(() => {
    if (authLoading) return;
    if (!user) {
      navigate({ to: "/login" });
      return;
    }
    void loadApplication();
  }, [user, authLoading]);

  async function loadApplication() {
    setLoading(true);
    const { data, error } = await (supabase as any)
      .from("seller_applications")
      .select("*")
      .eq("user_id", user!.id)
      .order("created_at", { ascending: false })
      .limit(1)
      .maybeSingle();
    if (error) console.error(error);
    setApplication((data as Application) ?? null);
    setLoading(false);
  }

  if (authLoading || loading) {
    return (
      <div className="flex justify-center py-24">
        <Loader2 className="h-8 w-8 animate-spin text-orange-500" />
      </div>
    );
  }

  return (
    <div className="max-w-2xl mx-auto p-4 pb-24 space-y-6">
      <header className="text-center space-y-2 pt-4">
        <div className="mx-auto h-14 w-14 rounded-2xl bg-gradient-to-br from-orange-400 to-pink-500 flex items-center justify-center shadow-lg">
          <StoreIcon className="h-7 w-7 text-white" />
        </div>
        <h1 className="text-2xl font-black">Quero ser vendedor</h1>
        <p className="text-sm text-muted-foreground">
          Envie seus documentos para vender no AfiliShop
        </p>
      </header>

      {application ? (
        <ApplicationStatusView app={application} onRefresh={loadApplication} />
      ) : (
        <ApplicationForm onSubmitted={loadApplication} />
      )}
    </div>
  );
}

function ApplicationStatusView({
  app,
  onRefresh,
}: {
  app: Application;
  onRefresh: () => void;
}) {
  const currentIndex = Math.max(
    0,
    STATUS_STEPS.findIndex((s) => s.key === app.status),
  );

  const statusUi: Record<
    ApplicationStatus,
    { icon: any; color: string; text: string }
  > = {
    submitted: {
      icon: Clock,
      color: "text-blue-500",
      text: "Sua documentação foi recebida e entrará em análise em breve.",
    },
    under_review: {
      icon: Clock,
      color: "text-amber-500",
      text: "Estamos revisando seus documentos.",
    },
    needs_correction: {
      icon: AlertTriangle,
      color: "text-orange-500",
      text: "Precisamos que você reenvie algum documento.",
    },
    approved: {
      icon: CheckCircle2,
      color: "text-emerald-500",
      text: "Você foi aprovado! Sua loja já está ativa.",
    },
    rejected: {
      icon: XCircle,
      color: "text-red-500",
      text: "Sua solicitação foi reprovada.",
    },
  };

  const S = statusUi[app.status];

  return (
    <div className="space-y-4">
      <div className="rounded-2xl border bg-card p-5 space-y-4">
        <div className="flex items-start gap-3">
          <S.icon className={`h-6 w-6 ${S.color} shrink-0 mt-0.5`} />
          <div className="flex-1 min-w-0">
            <p className="font-semibold">{S.text}</p>
            {app.rejection_reason && (
              <p className="text-sm text-red-600 mt-2">
                Motivo: {app.rejection_reason}
              </p>
            )}
            {app.admin_notes && (
              <p className="text-sm text-muted-foreground mt-2">
                Observação: {app.admin_notes}
              </p>
            )}
          </div>
        </div>

        <ol className="space-y-2">
          {STATUS_STEPS.filter((s) =>
            app.status === "rejected"
              ? s.key !== "needs_correction" && s.key !== "approved"
              : s.key !== "rejected",
          ).map((step, i) => {
            const active = i <= currentIndex;
            return (
              <li
                key={step.key}
                className="flex items-center gap-3 text-sm"
              >
                <span
                  className={`h-2.5 w-2.5 rounded-full ${
                    active ? "bg-orange-500" : "bg-muted"
                  }`}
                />
                <span
                  className={
                    active ? "font-medium" : "text-muted-foreground"
                  }
                >
                  {step.label}
                </span>
              </li>
            );
          })}
        </ol>
      </div>

      {app.status === "approved" && (
        <Link to="/conta" className="block">
          <Button className="w-full h-12 rounded-xl bg-gradient-to-r from-orange-500 to-pink-500 text-white font-bold">
            Ir para minha loja
          </Button>
        </Link>
      )}

      {app.status === "needs_correction" && (
        <ApplicationForm
          existing={app}
          onSubmitted={onRefresh}
        />
      )}
    </div>
  );
}

function ApplicationForm({
  existing,
  onSubmitted,
}: {
  existing?: Application;
  onSubmitted: () => void;
}) {
  const { user } = useAuth();
  const [step, setStep] = useState(1);
  const [saving, setSaving] = useState(false);
  const [fullName, setFullName] = useState(existing?.full_name ?? "");
  const [docType, setDocType] = useState<"cpf" | "cnpj">(
    existing?.document_type ?? "cpf",
  );
  const [docNumber, setDocNumber] = useState(existing?.document_number ?? "");
  const [bankName, setBankName] = useState(
    (existing?.bank_data as any)?.bank ?? "",
  );
  const [bankAgency, setBankAgency] = useState(
    (existing?.bank_data as any)?.agency ?? "",
  );
  const [bankAccount, setBankAccount] = useState(
    (existing?.bank_data as any)?.account ?? "",
  );
  const [pixKey, setPixKey] = useState(
    (existing?.bank_data as any)?.pix ?? "",
  );

  const [docFile, setDocFile] = useState<File | null>(null);
  const [selfieFile, setSelfieFile] = useState<File | null>(null);
  const [addressFile, setAddressFile] = useState<File | null>(null);

  async function uploadKyc(file: File, kind: string): Promise<string> {
    const ext = file.name.split(".").pop() ?? "jpg";
    const path = `${user!.id}/${kind}-${Date.now()}.${ext}`;
    const { error } = await supabase.storage
      .from("kyc-docs")
      .upload(path, file, { upsert: true });
    if (error) throw error;
    return path;
  }

  async function submit() {
    if (!fullName.trim() || !docNumber.trim()) {
      toast.error("Preencha nome e documento");
      return;
    }
    if (!existing && (!docFile || !selfieFile || !addressFile)) {
      toast.error("Envie todos os 3 documentos");
      return;
    }

    setSaving(true);
    try {
      const [documentUrl, selfieUrl, addressUrl] = await Promise.all([
        docFile ? uploadKyc(docFile, "documento") : existing?.document_url ?? null,
        selfieFile ? uploadKyc(selfieFile, "selfie") : existing?.selfie_url ?? null,
        addressFile
          ? uploadKyc(addressFile, "endereco")
          : existing?.address_proof_url ?? null,
      ]);

      const payload = {
        user_id: user!.id,
        full_name: fullName.trim(),
        document_type: docType,
        document_number: docNumber.trim(),
        document_url: documentUrl,
        selfie_url: selfieUrl,
        address_proof_url: addressUrl,
        bank_data: {
          bank: bankName,
          agency: bankAgency,
          account: bankAccount,
          pix: pixKey,
        },
        status: "submitted" as ApplicationStatus,
        rejection_reason: null,
      };

      if (existing) {
        const { error } = await (supabase as any)
          .from("seller_applications")
          .update(payload)
          .eq("id", existing.id);
        if (error) throw error;
      } else {
        const { error } = await (supabase as any)
          .from("seller_applications")
          .insert(payload);
        if (error) throw error;
      }
      toast.success("Solicitação enviada!");
      onSubmitted();
    } catch (e: any) {
      console.error(e);
      toast.error(e.message ?? "Erro ao enviar");
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="rounded-2xl border bg-card p-5 space-y-5">
      <div className="flex items-center justify-between">
        <div className="text-xs font-semibold text-muted-foreground">
          Etapa {step} de 3
        </div>
        <div className="flex gap-1">
          {[1, 2, 3].map((n) => (
            <span
              key={n}
              className={`h-1.5 w-6 rounded-full ${
                n <= step ? "bg-orange-500" : "bg-muted"
              }`}
            />
          ))}
        </div>
      </div>

      {step === 1 && (
        <div className="space-y-3">
          <h2 className="font-bold text-lg">Dados pessoais</h2>
          <div>
            <Label>Nome completo</Label>
            <Input
              value={fullName}
              onChange={(e) => setFullName(e.target.value)}
              placeholder="Como no documento"
            />
          </div>
          <div className="flex gap-2">
            <Button
              type="button"
              variant={docType === "cpf" ? "default" : "outline"}
              className="flex-1"
              onClick={() => setDocType("cpf")}
            >
              CPF
            </Button>
            <Button
              type="button"
              variant={docType === "cnpj" ? "default" : "outline"}
              className="flex-1"
              onClick={() => setDocType("cnpj")}
            >
              CNPJ
            </Button>
          </div>
          <div>
            <Label>{docType === "cpf" ? "CPF" : "CNPJ"}</Label>
            <Input
              value={docNumber}
              onChange={(e) => setDocNumber(e.target.value)}
              placeholder="Somente números"
              inputMode="numeric"
            />
          </div>
        </div>
      )}

      {step === 2 && (
        <div className="space-y-3">
          <h2 className="font-bold text-lg">Documentos</h2>
          <FileField
            label="Documento de identidade (RG ou CNH)"
            file={docFile}
            existing={existing?.document_url}
            onChange={setDocFile}
          />
          <FileField
            label="Selfie segurando o documento"
            file={selfieFile}
            existing={existing?.selfie_url}
            onChange={setSelfieFile}
          />
          <FileField
            label="Comprovante de endereço"
            file={addressFile}
            existing={existing?.address_proof_url}
            onChange={setAddressFile}
          />
        </div>
      )}

      {step === 3 && (
        <div className="space-y-3">
          <h2 className="font-bold text-lg">Dados bancários</h2>
          <div>
            <Label>Chave PIX (recomendado)</Label>
            <Input
              value={pixKey}
              onChange={(e) => setPixKey(e.target.value)}
              placeholder="CPF/CNPJ, e-mail, telefone ou aleatória"
            />
          </div>
          <div className="text-xs text-muted-foreground text-center">ou</div>
          <div>
            <Label>Banco</Label>
            <Input
              value={bankName}
              onChange={(e) => setBankName(e.target.value)}
              placeholder="Ex.: Nubank, Itaú..."
            />
          </div>
          <div className="grid grid-cols-2 gap-2">
            <div>
              <Label>Agência</Label>
              <Input
                value={bankAgency}
                onChange={(e) => setBankAgency(e.target.value)}
              />
            </div>
            <div>
              <Label>Conta</Label>
              <Input
                value={bankAccount}
                onChange={(e) => setBankAccount(e.target.value)}
              />
            </div>
          </div>
        </div>
      )}

      <div className="flex gap-2 pt-2">
        {step > 1 && (
          <Button
            type="button"
            variant="outline"
            className="flex-1"
            onClick={() => setStep((s) => s - 1)}
          >
            Voltar
          </Button>
        )}
        {step < 3 ? (
          <Button
            type="button"
            className="flex-1 bg-orange-500 hover:bg-orange-600"
            onClick={() => setStep((s) => s + 1)}
          >
            Próximo
          </Button>
        ) : (
          <Button
            type="button"
            disabled={saving}
            className="flex-1 bg-gradient-to-r from-orange-500 to-pink-500 text-white font-bold"
            onClick={submit}
          >
            {saving ? (
              <Loader2 className="h-4 w-4 animate-spin" />
            ) : existing ? (
              "Reenviar"
            ) : (
              "Enviar solicitação"
            )}
          </Button>
        )}
      </div>
    </div>
  );
}

function FileField({
  label,
  file,
  existing,
  onChange,
}: {
  label: string;
  file: File | null;
  existing?: string | null;
  onChange: (f: File | null) => void;
}) {
  return (
    <div>
      <Label className="mb-1 block">{label}</Label>
      <label className="flex items-center gap-3 border-2 border-dashed rounded-xl p-3 cursor-pointer hover:bg-muted/50 transition">
        <div className="h-10 w-10 rounded-lg bg-orange-100 dark:bg-orange-900/30 flex items-center justify-center">
          {file || existing ? (
            <FileText className="h-5 w-5 text-orange-600" />
          ) : (
            <Upload className="h-5 w-5 text-orange-600" />
          )}
        </div>
        <div className="flex-1 min-w-0">
          <p className="text-sm font-medium truncate">
            {file ? file.name : existing ? "Arquivo enviado" : "Clique para enviar"}
          </p>
          <p className="text-xs text-muted-foreground">JPG, PNG ou PDF</p>
        </div>
        <input
          type="file"
          accept="image/*,application/pdf"
          className="hidden"
          onChange={(e) => onChange(e.target.files?.[0] ?? null)}
        />
      </label>
    </div>
  );
}
