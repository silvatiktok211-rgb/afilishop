import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { useServerFn } from "@tanstack/react-start";
import { ArrowLeft, Eye, EyeOff, Loader2, RefreshCw, CheckCircle2, XCircle, ShoppingBag, Info } from "lucide-react";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Button } from "@/components/ui/button";
import { Switch } from "@/components/ui/switch";
import { toast } from "sonner";
import {
  getMLAdminInfo,
  saveMLConfig,
  testMLConnection,
  syncAllMLPrices,
} from "@/server/ml.functions";

export const Route = createFileRoute("/_app/admin/integracoes/ml")({
  component: MLAdminPage,
});

function MaskInput({
  label,
  value,
  onChange,
  placeholder,
  set,
}: {
  label: string;
  value: string;
  onChange: (v: string) => void;
  placeholder: string;
  set: boolean;
}) {
  const [show, setShow] = useState(false);
  return (
    <div className="space-y-1.5">
      <Label className="text-xs flex items-center gap-2">
        {label} {set && <span className="text-[10px] text-green-600 font-bold">● configurado</span>}
      </Label>
      <div className="relative">
        <Input
          type={show ? "text" : "password"}
          value={value}
          onChange={(e) => onChange(e.target.value)}
          placeholder={set ? "•••••••• (deixe em branco para manter)" : placeholder}
          className="rounded-xl pr-10"
        />
        <button
          type="button"
          onClick={() => setShow((s) => !s)}
          className="absolute right-2 top-1/2 -translate-y-1/2 p-1 text-muted-foreground"
        >
          {show ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
        </button>
      </div>
    </div>
  );
}

function MLAdminPage() {
  const getInfo = useServerFn(getMLAdminInfo);
  const saveCfg = useServerFn(saveMLConfig);
  const testConn = useServerFn(testMLConnection);
  const syncAll = useServerFn(syncAllMLPrices);

  const [info, setInfo] = useState<any>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [testing, setTesting] = useState(false);
  const [syncing, setSyncing] = useState(false);

  const [form, setForm] = useState({
    client_id: "",
    client_secret: "",
    access_token: "",
    refresh_token: "",
  });

  const reload = async () => {
    setLoading(true);
    try {
      setInfo(await getInfo());
    } catch (e: any) {
      toast.error(e.message);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { reload(); }, []);

  const onSave = async () => {
    setSaving(true);
    try {
      await saveCfg({
        data: {
          client_id: form.client_id || undefined,
          client_secret: form.client_secret || undefined,
          access_token: form.access_token || undefined,
          refresh_token: form.refresh_token || undefined,
        },
      });
      toast.success("Credenciais salvas");
      setForm({ client_id: "", client_secret: "", access_token: "", refresh_token: "" });
      reload();
    } catch (e: any) {
      toast.error(e.message);
    } finally {
      setSaving(false);
    }
  };

  const onTest = async () => {
    setTesting(true);
    try {
      const r = await testConn();
      if (r.ok) toast.success(`✅ Conectado como ${r.name}`);
      else toast.error(`❌ ${r.error}`);
      reload();
    } catch (e: any) {
      toast.error(e.message);
    } finally {
      setTesting(false);
    }
  };

  const onToggle = async (field: "is_active" | "auto_sync", value: boolean) => {
    try {
      await saveCfg({ data: { [field]: value } as any });
      toast.success("Atualizado");
      reload();
    } catch (e: any) {
      toast.error(e.message);
    }
  };

  const onSync = async () => {
    setSyncing(true);
    try {
      const r = await syncAll();
      toast.success(`Sincronização concluída: ${r.updated} atualizados, ${r.failed} falhas`);
      reload();
    } catch (e: any) {
      toast.error(e.message);
    } finally {
      setSyncing(false);
    }
  };

  const statusBadge = () => {
    if (!info) return null;
    if (!info.is_active) return <span className="px-2 py-0.5 rounded-full text-xs font-bold bg-zinc-200 text-zinc-700">🔴 Inativa</span>;
    if (info.token_expires_at) {
      const ms = new Date(info.token_expires_at).getTime() - Date.now();
      if (ms < 0) return <span className="px-2 py-0.5 rounded-full text-xs font-bold bg-red-100 text-red-700">🔴 Expirado</span>;
      if (ms < 24 * 3600 * 1000) return <span className="px-2 py-0.5 rounded-full text-xs font-bold bg-yellow-100 text-yellow-700">🟡 Token Expirando</span>;
    }
    return <span className="px-2 py-0.5 rounded-full text-xs font-bold bg-green-100 text-green-700">🟢 API Ativa</span>;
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
          <p className="text-xs text-muted-foreground">Integração oficial com a API</p>
        </div>
        {statusBadge()}
      </div>

      {loading ? (
        <div className="rounded-2xl border bg-card p-8 flex items-center justify-center text-muted-foreground">
          <Loader2 className="h-4 w-4 animate-spin mr-2" /> Carregando...
        </div>
      ) : (
        <>
          {/* How-to */}
          <div className="rounded-2xl border border-blue-200 bg-blue-50/60 p-4 text-xs text-blue-900">
            <p className="font-bold mb-1 flex items-center gap-1"><Info className="h-3.5 w-3.5" /> Como obter suas credenciais</p>
            <ol className="list-decimal pl-4 space-y-0.5">
              <li>Acesse <span className="font-mono">developers.mercadolivre.com.br</span></li>
              <li>Crie uma aplicação gratuita</li>
              <li>Copie o App ID e Client Secret</li>
              <li>Gere o Access Token via OAuth</li>
              <li>Cole as credenciais abaixo e salve</li>
            </ol>
          </div>

          {/* Credentials */}
          <div className="rounded-2xl border bg-card p-5 space-y-4">
            <h2 className="font-bold">Credenciais</h2>
            <MaskInput
              label="App ID / Client ID"
              value={form.client_id}
              onChange={(v) => setForm((p) => ({ ...p, client_id: v }))}
              placeholder="Ex: 1234567890123456"
              set={info?.has_client_id}
            />
            <MaskInput
              label="Client Secret"
              value={form.client_secret}
              onChange={(v) => setForm((p) => ({ ...p, client_secret: v }))}
              placeholder="Cole o secret aqui"
              set={info?.has_client_secret}
            />
            <MaskInput
              label="Access Token"
              value={form.access_token}
              onChange={(v) => setForm((p) => ({ ...p, access_token: v }))}
              placeholder="APP_USR-..."
              set={info?.has_access_token}
            />
            <MaskInput
              label="Refresh Token"
              value={form.refresh_token}
              onChange={(v) => setForm((p) => ({ ...p, refresh_token: v }))}
              placeholder="TG-..."
              set={info?.has_refresh_token}
            />
            <div className="flex gap-2">
              <Button onClick={onSave} disabled={saving} className="rounded-full flex-1">
                {saving && <Loader2 className="h-4 w-4 mr-2 animate-spin" />} Salvar credenciais
              </Button>
              <Button
                onClick={onTest}
                disabled={testing || !info?.has_access_token}
                variant="outline"
                className="rounded-full"
              >
                {testing ? <Loader2 className="h-4 w-4 mr-2 animate-spin" /> : <CheckCircle2 className="h-4 w-4 mr-2" />}
                Testar conexão
              </Button>
            </div>
            {info?.ml_user_name && (
              <p className="text-xs text-muted-foreground">
                Conta conectada: <span className="font-bold text-green-600">{info.ml_user_name}</span>
                {info.last_tested_at && <> · Último teste: {new Date(info.last_tested_at).toLocaleString("pt-BR")}</>}
              </p>
            )}
          </div>

          {/* Toggles */}
          <div className="rounded-2xl border bg-card p-5 space-y-4">
            <h2 className="font-bold">Controles</h2>
            <div className="flex items-center justify-between">
              <div>
                <p className="font-medium text-sm">Ativar integração ML</p>
                <p className="text-xs text-muted-foreground">VIPs podem importar produtos quando ativa</p>
              </div>
              <Switch checked={!!info?.is_active} onCheckedChange={(v) => onToggle("is_active", v)} />
            </div>
            <div className="flex items-center justify-between">
              <div>
                <p className="font-medium text-sm">Atualizar preços automaticamente (24h)</p>
                <p className="text-xs text-muted-foreground">Sincronização programada de preços e estoque</p>
              </div>
              <Switch checked={!!info?.auto_sync} onCheckedChange={(v) => onToggle("auto_sync", v)} />
            </div>
            <Button onClick={onSync} disabled={syncing} variant="outline" className="w-full rounded-full">
              {syncing ? <Loader2 className="h-4 w-4 mr-2 animate-spin" /> : <RefreshCw className="h-4 w-4 mr-2" />}
              Sincronizar todos os produtos agora
            </Button>
          </div>

          {/* Stats */}
          <div className="rounded-2xl border bg-card p-5">
            <h2 className="font-bold mb-3">Estatísticas</h2>
            <div className="grid grid-cols-3 gap-3">
              <div className="rounded-xl bg-muted/40 p-3 text-center">
                <p className="text-[10px] uppercase font-bold text-muted-foreground">Total</p>
                <p className="text-2xl font-display font-black">{info?.stats?.total ?? 0}</p>
              </div>
              <div className="rounded-xl bg-green-50 p-3 text-center">
                <p className="text-[10px] uppercase font-bold text-green-700">Disponíveis</p>
                <p className="text-2xl font-display font-black text-green-700">{info?.stats?.available ?? 0}</p>
              </div>
              <div className="rounded-xl bg-red-50 p-3 text-center">
                <p className="text-[10px] uppercase font-bold text-red-700">Esgotados</p>
                <p className="text-2xl font-display font-black text-red-700">{info?.stats?.out_of_stock ?? 0}</p>
              </div>
            </div>
            <p className="text-xs text-muted-foreground mt-3 flex items-center gap-1">
              {info?.last_sync_at ? (
                <><CheckCircle2 className="h-3 w-3 text-green-500" /> Última sincronização: {new Date(info.last_sync_at).toLocaleString("pt-BR")}</>
              ) : (
                <><XCircle className="h-3 w-3" /> Nenhuma sincronização registrada</>
              )}
            </p>
          </div>
        </>
      )}
    </div>
  );
}
