import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useAuth } from "@/hooks/useAuth";
import { usePoints } from "@/hooks/usePoints";
import { Button } from "@/components/ui/button";
import { useEffect } from "react";
import { LogOut, ShieldCheck, Edit3, Sparkles, Settings as SettingsIcon } from "lucide-react";
import { VerificationBadge } from "@/components/VerificationBadge";
import { toast } from "sonner";

export const Route = createFileRoute("/_app/conta")({
  component: AccountPage,
});

function AccountPage() {
  const { user, profile, isAdmin, isEditor, canManageProducts, signOut, loading } = useAuth();
  const { balance, award } = usePoints();
  const navigate = useNavigate();

  useEffect(() => {
    if (!loading && !user) navigate({ to: "/login" });
  }, [loading, user, navigate]);

  if (!user) return null;

  return (
    <div className="px-4 py-6">
      <h1 className="mb-4 text-2xl font-display font-bold">Minha conta</h1>
      <div className="rounded-2xl border border-border bg-card p-5">
        <div className="flex items-center justify-between mb-4">
          <div className="flex-1 min-w-0">
            <p className="text-xs uppercase tracking-wide text-muted-foreground">Nome</p>
            <div className="mt-1 flex items-center gap-2">
              <p className="font-bold text-lg line-clamp-1">{profile?.display_name || "Usuário"}</p>
              <VerificationBadge type={profile?.verification_type || "none"} />
            </div>
          </div>
        </div>
        
        <p className="text-xs uppercase tracking-wide text-muted-foreground mt-2">Email</p>
        <p className="mt-1 font-medium text-sm text-muted-foreground">{user.email}</p>
        
        <div className="flex flex-wrap gap-2 mt-4">
          {isAdmin && (
            <span className="inline-flex items-center gap-1 rounded-full bg-accent px-3 py-1 text-xs font-semibold text-accent-foreground">
              <ShieldCheck className="h-3 w-3" /> Administrador
            </span>
          )}
          {!isAdmin && isEditor && (
            <span className="inline-flex items-center gap-1 rounded-full bg-accent px-3 py-1 text-xs font-semibold text-accent-foreground">
              <Edit3 className="h-3 w-3" /> Editor
            </span>
          )}
        </div>
      </div>

      <div className="mt-3 rounded-2xl border border-border bg-gradient-to-br from-primary/15 to-primary/5 p-4 flex items-center gap-3">
        <div className="h-11 w-11 rounded-full bg-primary/20 flex items-center justify-center">
          <Sparkles className="h-5 w-5 text-primary" />
        </div>
        <div className="flex-1">
          <p className="text-xs uppercase tracking-wider text-muted-foreground">Seus pontos</p>
          <p className="text-xl font-display font-bold text-primary">{balance.toLocaleString("pt-BR")}</p>
        </div>
        <span className="text-[10px] uppercase tracking-wider text-muted-foreground">recompensas em breve</span>
      </div>

      <Button 
        variant="outline" 
        className="mt-3 w-full rounded-2xl border-dashed border-primary/40 bg-primary/5 hover:bg-primary/10 h-auto py-3 flex flex-col items-center gap-1"
        onClick={() => {
          toast.info("Simulando anúncio...");
          setTimeout(() => {
            award("ad_watched", "demo_ad");
            toast.success("Você ganhou 10 pontos!");
          }, 2000);
        }}
      >
        <div className="flex items-center gap-2 text-primary font-bold">
          <Sparkles className="h-4 w-4" /> Assistir anúncio
        </div>
        <span className="text-[10px] text-muted-foreground font-medium">+10 pontos por vídeo</span>
      </Button>

      <Link to="/conta/configuracoes" className="mt-3 flex items-center gap-3 rounded-2xl border border-border bg-card p-4 hover:bg-secondary">
        <SettingsIcon className="h-5 w-5 text-muted-foreground" />
        <div>
          <p className="font-semibold">Editar perfil</p>
          <p className="text-sm text-muted-foreground">Nome, telefone e contato</p>
        </div>
      </Link>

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
