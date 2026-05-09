import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { motion } from "framer-motion";
import { Checkbox } from "@/components/ui/checkbox";
import { useState, type FormEvent } from "react";
import { z } from "zod";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { lovable } from "@/integrations/lovable";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Label } from "@/components/ui/label";

export const Route = createFileRoute("/login")({
  head: () => ({ meta: [{ title: "Entrar — AfiliShop" }] }),
  component: LoginPage,
});

const schema = z.object({
  email: z.string().trim().email("Email inválido").max(255),
  password: z.string().min(6, "Mínimo 6 caracteres").max(72),
});

function LoginPage() {
  const navigate = useNavigate();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [loading, setLoading] = useState(false);
  const [acceptedTerms, setAcceptedTerms] = useState(true); // Default true for returning users, but required to be checked if unselected

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (!acceptedTerms) {
      toast.error("Você precisa aceitar os termos de uso para entrar.");
      return;
    }
    const parsed = schema.safeParse({ email, password });
    if (!parsed.success) { toast.error(parsed.error.issues[0].message); return; }
    setLoading(true);
    const { error } = await supabase.auth.signInWithPassword(parsed.data);
    setLoading(false);
    if (error) { toast.error(error.message); return; }
    toast.success("Bem-vindo de volta!");
    navigate({ to: "/" });
  };

  const onGoogle = async () => {
    if (!acceptedTerms) {
      toast.error("Você precisa aceitar os termos de uso para continuar.");
      return;
    }
    setLoading(true);
    const result = await lovable.auth.signInWithOAuth("google", { redirect_uri: window.location.origin });
    if (result.error) { toast.error("Erro ao entrar com Google"); setLoading(false); return; }
    if (result.redirected) return;
    navigate({ to: "/" });
  };

  return (
    <div className="mx-auto flex min-h-screen max-w-sm flex-col justify-center px-6 py-10">
      <motion.div
        initial={{ scale: 0.8, opacity: 0 }}
        animate={{ scale: 1, opacity: 1 }}
        transition={{ 
          type: "spring",
          stiffness: 260,
          damping: 20 
        }}
        className="mb-6 self-center"
      >
        <Link to="/" className="text-3xl font-display font-black tracking-tighter">
          <div className="flex flex-col items-center">
            <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-primary text-primary-foreground font-display font-black shadow-[0_8px_20px_-4px_rgba(249,115,22,0.4)] mb-2">
              AS
            </div>
            <span>AFILE<span className="text-primary">SHOP</span></span>
          </div>
        </Link>
      </motion.div>
      <h1 className="text-2xl font-display font-bold">Entrar</h1>
      <p className="mt-1 text-sm text-muted-foreground">Acesse sua conta para favoritar produtos.</p>

      <form onSubmit={onSubmit} className="mt-6 space-y-4">
        <div>
          <Label htmlFor="email">Email</Label>
          <Input id="email" type="email" autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
        </div>
        <div>
          <Label htmlFor="password">Senha</Label>
          <Input id="password" type="password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} required />
          <Link to="/recuperar-senha" className="mt-1 inline-block text-xs text-primary hover:underline">Esqueci minha senha</Link>
        </div>

        <div className="flex items-start space-x-2 py-1">
          <Checkbox 
            id="terms-login" 
            checked={acceptedTerms} 
            onCheckedChange={(checked) => setAcceptedTerms(!!checked)} 
          />
          <Label htmlFor="terms-login" className="text-[10px] leading-tight text-muted-foreground">
            Ao entrar, você concorda com nossos <Link to="/termos" className="text-primary font-bold hover:underline">Termos de Uso</Link>.
          </Label>
        </div>

        <Button type="submit" disabled={loading} className="w-full rounded-full h-11 font-semibold">
          {loading ? "Entrando..." : "Entrar"}
        </Button>
      </form>

      <div className="my-5 flex items-center gap-3 text-xs text-muted-foreground">
        <div className="h-px flex-1 bg-border" /> ou <div className="h-px flex-1 bg-border" />
      </div>

      <Button variant="outline" onClick={onGoogle} disabled={loading} className="w-full rounded-full h-11">
        Continuar com Google
      </Button>

      <p className="mt-6 text-center text-sm text-muted-foreground">
        Não tem conta?{" "}
        <Link to="/cadastro" className="font-semibold text-primary hover:underline">Cadastre-se</Link>
      </p>
    </div>
  );
}
