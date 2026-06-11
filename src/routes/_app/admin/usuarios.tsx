import { createFileRoute, Link } from "@tanstack/react-router";
import { useCallback, useEffect, useRef, useState, Suspense } from "react";
import { toast } from "sonner";
import { useServerFn } from "@tanstack/react-start";
import {
  ShieldCheck,
  Edit3,
  User as UserIcon,
  Ban,
  CheckCircle2,
  PauseCircle,
  Award,
  ArrowLeft,
  AlertCircle,
  Radio,
} from "lucide-react";
import {
  listUsersWithRoles,
  setUserRole,
  setUserStatus,
  setUserVerification,
  setUserLivePermission,
} from "@/lib/server-functions";
import { Button } from "@/components/ui/button";
import { VerificationBadge, type VerificationType } from "@/components/VerificationBadge";

export const Route = createFileRoute("/_app/admin/usuarios")({
  component: () => (
    <Suspense
      fallback={<div className="p-6 text-center text-sm text-muted-foreground">Carregando...</div>}
    >
      <AdminUsersPage />
    </Suspense>
  ),
});

type Row = {
  id: string;
  email: string;
  created_at: string;
  roles: string[];
  status: string;
  display_name: string | null;
  phone: string | null;
  verification_type: VerificationType;
  live_permission?: boolean;
};

function AdminUsersPage() {
  const list = useServerFn(listUsersWithRoles);
  const updateRole = useServerFn(setUserRole);
  const updateStatus = useServerFn(setUserStatus);
  const updateVerification = useServerFn(setUserVerification);
  const updateLivePermission = useServerFn(setUserLivePermission);

  const [rows, setRows] = useState<Row[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const mountedRef = useRef(true);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      console.log("[AdminUsersPage] Iniciando busca de usuários...");
      const timeout = new Promise<never>((_, reject) => {
        window.setTimeout(
          () =>
            reject(
              new Error(
                "Tempo limite excedido ao buscar usuários. Verifique a sessão admin e as permissões.",
              ),
            ),
          12000,
        );
      });
      const res = await Promise.race([list(), timeout]);

      if (res && "users" in res) {
        console.log("[AdminUsersPage] Usuários recebidos:", res.users?.length);
        if (!mountedRef.current) return;
        setRows(res.users || []);
        if (!res.users || res.users.length === 0) {
          toast.info("Nenhum usuário cadastrado.");
        }
      } else {
        console.error("[AdminUsersPage] Resposta inválida do servidor:", res);
        throw new Error("Resposta inválida do servidor");
      }
    } catch (e) {
      console.error("[AdminUsersPage] Erro ao carregar:", e);
      const msg = e instanceof Error ? e.message : "Erro ao carregar usuários";
      if (!mountedRef.current) return;
      setError(msg);
      // toast.error(msg); // Removed to avoid multiple toasts
    } finally {
      if (!mountedRef.current) return;
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    mountedRef.current = true;
    load();
    return () => {
      mountedRef.current = false;
    };
  }, [load]);

  const changeRole = async (userId: string, role: "admin" | "editor" | "user") => {
    try {
      await updateRole({ data: { userId, role } });
      toast.success("Permissão atualizada");
      load();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : "Falha");
    }
  };

  const changeStatus = async (userId: string, status: "active" | "suspended" | "banned") => {
    try {
      await updateStatus({ data: { userId, status } });
      toast.success(
        status === "active"
          ? "Usuário reativado"
          : status === "suspended"
            ? "Usuário suspenso"
            : "Usuário banido",
      );
      load();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : "Falha");
    }
  };

  const changeVerification = async (userId: string, type: VerificationType) => {
    try {
      await updateVerification({ data: { userId, type } });
      toast.success("Verificação atualizada");
      load();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : "Falha");
    }
  };

  const toggleLive = async (userId: string, allow: boolean) => {
    try {
      await updateLivePermission({ data: { userId, allow } });
      toast.success(allow ? "Live liberada para este usuário" : "Permissão de live removida");
      load();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : "Falha");
    }
  };

  const statusBadge = (s: string) => {
    if (s === "suspended")
      return (
        <span className="inline-flex items-center gap-1 rounded-full bg-warning/15 px-2 py-0.5 text-[10px] font-bold text-warning">
          <PauseCircle className="h-3 w-3" />
          Suspenso
        </span>
      );
    if (s === "banned")
      return (
        <span className="inline-flex items-center gap-1 rounded-full bg-destructive/15 px-2 py-0.5 text-[10px] font-bold text-destructive">
          <Ban className="h-3 w-3" />
          Banido
        </span>
      );
    return (
      <span className="inline-flex items-center gap-1 rounded-full bg-success/15 px-2 py-0.5 text-[10px] font-bold text-success">
        <CheckCircle2 className="h-3 w-3" />
        Ativo
      </span>
    );
  };

  return (
    <div className="px-4 py-6 max-w-4xl mx-auto">
      <div className="mb-6 flex items-center gap-2">
        <Button asChild variant="ghost" size="icon">
          <Link to="/admin">
            <ArrowLeft className="h-4 w-4" />
          </Link>
        </Button>
        <div>
          <h1 className="text-2xl font-display font-bold leading-none mb-1">Gestão de Usuários</h1>
          <p className="text-sm text-muted-foreground">
            Promova cargos ou bloqueie acessos indevidos
          </p>
        </div>
      </div>
      {loading ? (
        <div className="flex flex-col items-center justify-center py-12 space-y-3">
          <div className="h-8 w-8 border-4 border-primary border-t-transparent animate-spin rounded-full" />
          <p className="text-sm text-muted-foreground font-medium animate-pulse">
            Carregando lista real de usuários...
          </p>
        </div>
      ) : error ? (
        <div className="rounded-2xl border border-destructive/30 bg-destructive/5 p-8 text-center">
          <AlertCircle className="h-10 w-10 text-destructive/50 mx-auto mb-4" />
          <p className="text-sm font-bold text-destructive mb-2">Erro na Sincronização</p>
          <p className="text-xs text-muted-foreground mb-6 max-w-xs mx-auto">{error}</p>
          <Button onClick={load} variant="default" size="sm" className="rounded-full px-8">
            Tentar Novamente
          </Button>
        </div>
      ) : !rows || rows.length === 0 ? (
        <div className="text-center py-20 bg-secondary/20 rounded-3xl border-2 border-dashed border-border">
          <UserIcon className="h-12 w-12 text-muted-foreground/30 mx-auto mb-4" />
          <p className="text-sm font-bold text-muted-foreground">Nenhum usuário encontrado</p>
          <p className="text-xs text-muted-foreground mt-1">A lista está vazia no momento.</p>
        </div>
      ) : (
        <div className="space-y-2">
          {rows.map((u) => {
            const role: "admin" | "editor" | "user" = u.roles.includes("admin")
              ? "admin"
              : u.roles.includes("editor")
                ? "editor"
                : "user";
            const Icon = role === "admin" ? ShieldCheck : role === "editor" ? Edit3 : UserIcon;
            return (
              <div key={u.id} className="rounded-2xl border border-border bg-card p-3">
                <div className="flex items-center gap-3">
                  <div className="flex h-10 w-10 items-center justify-center rounded-full bg-secondary">
                    <Icon className="h-5 w-5" />
                  </div>
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center gap-2">
                      <p className="line-clamp-1 text-sm font-medium">
                        {u.display_name || u.email}
                      </p>
                      <VerificationBadge type={u.verification_type} />
                    </div>
                    <p className="text-xs text-muted-foreground line-clamp-1">
                      {u.email}
                      {u.phone ? ` · ${u.phone}` : ""}
                    </p>
                  </div>
                  {statusBadge(u.status)}
                </div>
                <div className="mt-3 flex flex-wrap items-center gap-2">
                  <select
                    value={role}
                    onChange={(e) =>
                      changeRole(u.id, e.target.value as "admin" | "editor" | "user")
                    }
                    className="rounded-full border border-border bg-background px-3 py-1.5 text-xs font-medium"
                  >
                    <option value="user">Usuário</option>
                    <option value="editor">Editor</option>
                    <option value="admin">Admin</option>
                  </select>

                  <div className="flex items-center gap-1.5 rounded-full border border-border bg-background px-2.5 py-1 text-xs font-medium">
                    <Award className="h-3 w-3 text-muted-foreground" />
                    <select
                      value={u.verification_type}
                      onChange={(e) => changeVerification(u.id, e.target.value as VerificationType)}
                      className="bg-transparent border-none p-0 focus:ring-0 outline-none"
                    >
                      <option value="none">Sem selo</option>
                      <option value="verified">Verificado (Azul)</option>
                      <option value="partner">Parceiro (Laranja)</option>
                      <option value="vip">VIP (Dourado)</option>
                    </select>
                  </div>
                  {u.status !== "active" ? (
                    <Button
                      size="sm"
                      variant="outline"
                      className="rounded-full h-8 text-xs"
                      onClick={() => changeStatus(u.id, "active")}
                    >
                      Reativar
                    </Button>
                  ) : (
                    <>
                      <Button
                        size="sm"
                        variant="outline"
                        className="rounded-full h-8 text-xs"
                        onClick={() => changeStatus(u.id, "suspended")}
                      >
                        Suspender
                      </Button>
                      <Button
                        size="sm"
                        variant="outline"
                        className="rounded-full h-8 text-xs text-destructive border-destructive/40"
                        onClick={() => changeStatus(u.id, "banned")}
                      >
                        Banir
                      </Button>
                    </>
                  )}
                  <Button
                    size="sm"
                    variant="outline"
                    className={`rounded-full h-8 text-xs ${u.live_permission ? "bg-amber-500/15 text-amber-600 border-amber-500/40" : ""}`}
                    onClick={() => toggleLive(u.id, !u.live_permission)}
                  >
                    <Radio className="h-3 w-3 mr-1" />
                    {u.live_permission ? "Revogar live" : "Liberar live"}
                  </Button>
                  <Button
                    size="sm"
                    variant="outline"
                    className="rounded-full h-8 text-xs text-white bg-destructive hover:bg-destructive/90 border-destructive"
                    onClick={async () => {
                      if (!window.confirm(`Excluir DEFINITIVAMENTE a conta de ${u.display_name || u.email}? Esta ação é irreversível.`)) return;
                      const { supabase } = await import("@/integrations/supabase/client");
                      const { error } = await supabase.rpc("admin_delete_user", { target_user_id: u.id });
                      if (error) return toast.error(error.message);
                      toast.success("Conta excluída");
                      load();
                    }}
                  >
                    Excluir conta
                  </Button>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
