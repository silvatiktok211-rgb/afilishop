import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useState, type FormEvent, useEffect } from "react";
import { useAuth } from "@/hooks/useAuth";
import { Checkbox } from "@/components/ui/checkbox";
import { z } from "zod";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Label } from "@/components/ui/label";

export const Route = createFileRoute("/cadastro")({
  head: () => {
    const url = "https://afilishop.lovable.app/cadastro";
    const title = "Criar conta — AfiliShop";
    const desc = "Crie sua conta grátis na AfiliShop: salve favoritos, siga criadores, ganhe pontos e publique seus links de afiliado.";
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

  component: SignupPage,
});

const schema = z.object({
  name: z.string().trim().min(2, "Informe seu nome").max(80),
  email: z.string().trim().email("Email inválido").max(255),
  password: z.string().min(6, "Senha deve ter ao menos 6 caracteres").max(72),
});

function SignupPage() {
  const navigate = useNavigate();
  const [form, setForm] = useState({ name: "", email: "", password: "" });
  const [acceptedTerms, setAcceptedTerms] = useState(true);
  const [loading, setLoading] = useState(false);
  const { user, profile, loading: authLoading, getDashboardRoute } = useAuth() as any;

  useEffect(() => {
    if (!authLoading && user && profile) {
      const route = getDashboardRoute();
      window.location.replace(route);
    }
  }, [user, profile, authLoading, navigate, getDashboardRoute]);

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (!acceptedTerms) {
      toast.error("Você precisa aceitar os termos de uso.");
      return;
    }
    const parsed = schema.safeParse(form);
    if (!parsed.success) { toast.error(parsed.error.issues[0].message); return; }
    setLoading(true);
    const { error } = await supabase.auth.signUp({
      email: parsed.data.email,
      password: parsed.data.password,
      options: {
        emailRedirectTo: window.location.origin,
        data: { display_name: parsed.data.name },
      },
    });
    setLoading(false);
    if (error) { toast.error(error.message); return; }
    toast.success("Conta criada! Você já pode entrar.");
    navigate({ to: "/" });
  };

  const onGoogle = async () => {
    if (!acceptedTerms) {
      toast.error("Você precisa aceitar os termos de uso antes de continuar.");
      return;
    }
    setLoading(true);
    try {
      const { data, error } = await supabase.auth.signInWithOAuth({
        provider: "google",
        options: {
          redirectTo: `${window.location.origin}/`,
          queryParams: { prompt: "select_account" },
        },
      });
      if (error) throw error;
      if (!data.url) {
        throw new Error("Não foi possível abrir a autenticação. Tente novamente.");
      }
      window.location.assign(data.url);
    } catch (err: any) {
      console.error("Google signup error:", err);
      toast.error(err.message || "Erro ao entrar com Google");
      setLoading(false);
    }
  };

  return (
    <div className="mx-auto flex min-h-screen max-w-sm flex-col justify-center px-6 py-10">
      <Link to="/" className="mb-6 self-center text-2xl font-display font-bold text-primary">AfiliShop</Link>
      <h1 className="text-2xl font-display font-bold">Criar conta</h1>
      <p className="mt-1 text-sm text-muted-foreground">Salve favoritos e receba ofertas.</p>

      <form onSubmit={onSubmit} className="mt-6 space-y-4">
        <div>
          <Label htmlFor="name">Nome</Label>
          <Input id="name" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} required />
        </div>
        <div>
          <Label htmlFor="email">Email</Label>
          <Input id="email" type="email" autoComplete="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} required />
        </div>
        <div>
          <Label htmlFor="password">Senha</Label>
          <Input id="password" type="password" autoComplete="new-password" value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} required />
        </div>

        <div className="flex items-center space-x-2 py-2 bg-secondary/30 p-3 rounded-xl border border-border/50">
          <Checkbox 
            id="terms" 
            checked={acceptedTerms} 
            onCheckedChange={(checked) => setAcceptedTerms(!!checked)} 
            className="h-5 w-5 border-2"
          />
          <Label htmlFor="terms" className="text-[11px] leading-tight text-muted-foreground cursor-pointer select-none">
            Eu aceito os <Link to="/termos" className="text-primary font-bold hover:underline">Termos de Uso</Link> e a Política de Privacidade.
          </Label>
        </div>

        <Button type="submit" disabled={loading} className="w-full rounded-full h-11 font-semibold">
          {loading ? "Criando..." : "Criar conta"}
        </Button>
      </form>

      <div className="my-5 flex items-center gap-3 text-xs text-muted-foreground">
        <div className="h-px flex-1 bg-border" /> ou <div className="h-px flex-1 bg-border" />
      </div>
      <Button variant="outline" onClick={onGoogle} className="w-full rounded-full h-11">Continuar com Google</Button>

      <p className="mt-6 text-center text-sm text-muted-foreground">
        Já tem conta?{" "}
        <Link to="/login" className="font-semibold text-primary hover:underline">Entrar</Link>
      </p>
    </div>
  );
}
