import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { toast } from "sonner";
import { useServerFn } from "@tanstack/react-start";
import { ShieldCheck, Edit3, User as UserIcon } from "lucide-react";
import { listUsersWithRoles, setUserRole } from "@/server/notifications.functions";

export const Route = createFileRoute("/_app/admin/usuarios")({
  component: AdminUsersPage,
});

type Row = { id: string; email: string; created_at: string; roles: string[] };

function AdminUsersPage() {
  const list = useServerFn(listUsersWithRoles);
  const update = useServerFn(setUserRole);
  const [rows, setRows] = useState<Row[] | null>(null);

  const load = async () => {
    try {
      const res = await list();
      setRows(res.users);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : "Erro ao carregar");
    }
  };
  useEffect(() => { load(); }, []);

  const change = async (userId: string, role: "admin" | "editor" | "user") => {
    try {
      await update({ data: { userId, role } });
      toast.success("Permissão atualizada");
      load();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : "Falha");
    }
  };

  return (
    <div className="px-4 py-4">
      <h1 className="text-2xl font-display font-bold mb-4">Usuários e permissões</h1>
      {rows === null ? (
        <p className="text-sm text-muted-foreground">Carregando...</p>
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
              <div key={u.id} className="flex items-center gap-3 rounded-2xl border border-border bg-card p-3">
                <div className="flex h-10 w-10 items-center justify-center rounded-full bg-secondary">
                  <Icon className="h-5 w-5" />
                </div>
                <div className="flex-1 min-w-0">
                  <p className="line-clamp-1 text-sm font-medium">{u.email}</p>
                  <p className="text-xs text-muted-foreground">{role === "admin" ? "Admin" : role === "editor" ? "Editor" : "Usuário"}</p>
                </div>
                <select
                  value={role}
                  onChange={(e) => change(u.id, e.target.value as "admin" | "editor" | "user")}
                  className="rounded-full border border-border bg-background px-3 py-1.5 text-sm font-medium"
                >
                  <option value="user">Usuário</option>
                  <option value="editor">Editor</option>
                  <option value="admin">Admin</option>
                </select>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
