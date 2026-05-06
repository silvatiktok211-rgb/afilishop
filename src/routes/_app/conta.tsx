import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useAuth } from "@/hooks/useAuth";
import { Button } from "@/components/ui/button";
import { useEffect } from "react";
import { LogOut, ShieldCheck, Edit3 } from "lucide-react";

export const Route = createFileRoute("/_app/conta")({
  component: AccountPage,
});

function AccountPage() {
  const { user, isAdmin, isEditor, canManageProducts, signOut, loading } = useAuth();
  const navigate = useNavigate();

  useEffect(() => {
    if (!loading && !user) navigate({ to: "/login" });
  }, [loading, user, navigate]);

  if (!user) return null;

  return (
    <div className="px-4 py-6">
      <h1 className="mb-4 text-2xl font-display font-bold">Minha conta</h1>
      <div className="rounded-2xl border border-border bg-card p-5">
        <p className="text-xs uppercase tracking-wide text-muted-foreground">Email</p>
        <p className="mt-1 font-medium">{user.email}</p>
        {isAdmin && (
          <span className="mt-3 inline-flex items-center gap-1 rounded-full bg-accent px-3 py-1 text-xs font-semibold text-accent-foreground">
            <ShieldCheck className="h-3 w-3" /> Administrador
          </span>
        )}
        {!isAdmin && isEditor && (
          <span className="mt-3 inline-flex items-center gap-1 rounded-full bg-accent px-3 py-1 text-xs font-semibold text-accent-foreground">
            <Edit3 className="h-3 w-3" /> Editor
          </span>
        )}
      </div>

      {canManageProducts && (
        <Link to="/admin" className="mt-3 block rounded-2xl border border-border bg-card p-4 hover:bg-secondary">
          <p className="font-semibold">Painel administrativo</p>
          <p className="text-sm text-muted-foreground">Gerenciar produtos e categorias</p>
        </Link>
      )}

      <Link to="/notificacoes" className="mt-3 block rounded-2xl border border-border bg-card p-4 hover:bg-secondary">
        <p className="font-semibold">Notificações</p>
        <p className="text-sm text-muted-foreground">Avisos, promoções e alertas de preço</p>
      </Link>

      <Button variant="outline" className="mt-6 w-full rounded-full" onClick={async () => { await signOut(); navigate({ to: "/" }); }}>
        <LogOut className="mr-2 h-4 w-4" /> Sair
      </Button>
    </div>
  );
}
