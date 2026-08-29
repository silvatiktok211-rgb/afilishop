import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useState } from "react";
import { Loader2, Trash2 } from "lucide-react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";

// The generated route tree is refreshed by the TanStack/Vite build. This cast
// lets the earlier standalone TypeScript check discover the new file safely.
export const Route = createFileRoute("/excluir-conta" as never)({ component: DeleteAccountPage });

function DeleteAccountPage() {
  const { user, loading, signOut } = useAuth();
  const navigate = useNavigate();
  const [confirmation, setConfirmation] = useState("");
  const [deleting, setDeleting] = useState(false);
  const [message, setMessage] = useState("");

  const deleteAccount = async () => {
    if (!user || confirmation.trim().toUpperCase() !== "EXCLUIR") return;
    setDeleting(true);
    setMessage("");
    const { error } = await supabase.rpc("delete_user_account");
    if (error) {
      setMessage(error.message || "Não foi possível excluir a conta.");
      setDeleting(false);
      return;
    }
    await signOut();
    await navigate({ to: "/" });
  };

  return (
    <main className="min-h-screen bg-background px-4 py-10 text-foreground">
      <article className="mx-auto max-w-xl space-y-6 rounded-3xl border border-border bg-card p-6 shadow-sm sm:p-10">
        <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-red-500/10 text-red-500"><Trash2 /></div>
        <div><h1 className="text-3xl font-black">Excluir conta AfiliShop</h1><p className="mt-2 text-muted-foreground">Este é o canal externo oficial para remover sua conta e os dados vinculados ao site e ao aplicativo.</p></div>

        {loading ? <Loader2 className="h-6 w-6 animate-spin text-primary" /> : !user ? (
          <div className="space-y-4 rounded-2xl bg-muted p-5">
            <p className="text-sm">Entre com a mesma conta que deseja excluir. Por segurança, a exclusão só pode ser confirmada pelo titular autenticado.</p>
            <Link to="/login" className="inline-flex rounded-full bg-primary px-5 py-2.5 text-sm font-bold text-primary-foreground">Entrar para continuar</Link>
          </div>
        ) : (
          <div className="space-y-4">
            <div className="rounded-2xl bg-muted p-4"><p className="text-xs text-muted-foreground">Conta conectada</p><p className="font-bold">{user.email}</p></div>
            <p className="text-sm leading-relaxed text-muted-foreground">A exclusão é permanente e remove perfil, sessão, preferências e dados da conta conforme as regras aplicáveis. Digite <strong>EXCLUIR</strong> para confirmar.</p>
            <Input value={confirmation} onChange={(event) => setConfirmation(event.target.value)} placeholder="Digite EXCLUIR" />
            <Button variant="destructive" className="h-12 w-full rounded-full" disabled={deleting || confirmation.trim().toUpperCase() !== "EXCLUIR"} onClick={deleteAccount}>
              {deleting && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}Excluir conta definitivamente
            </Button>
          </div>
        )}
        {message && <p className="rounded-xl bg-red-500/10 p-3 text-sm text-red-600">{message}</p>}
        <div className="flex flex-wrap gap-4 text-sm font-bold"><Link to={"/privacidade" as never} className="text-primary">Política de Privacidade</Link><Link to="/" className="text-primary">Voltar ao início</Link></div>
      </article>
    </main>
  );
}
