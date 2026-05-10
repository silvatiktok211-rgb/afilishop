import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { motion } from "framer-motion";
import { Checkbox } from "@/components/ui/checkbox";
import { useState, type FormEvent, useEffect } from "react";
import { ShieldCheck, ArrowRight, Loader2, AlertCircle, Phone } from "lucide-react";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { AnimatePresence } from "framer-motion";
import { z } from "zod";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { lovable } from "@/integrations/lovable";
import { useAuth } from "@/hooks/useAuth";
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
  const [acceptedTerms, setAcceptedTerms] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [banned, setBanned] = useState<"suspended" | "banned" | null>(null);

  const { user: authUser, loading: authLoading } = useAuth();

  useEffect(() => {
    if (!authLoading && authUser) {
      console.log("LoginPage: User already logged in, checking role for redirect");
      const checkRoleAndRedirect = async () => {
        const { data: prof } = await supabase.from("profiles").select("role, is_admin").eq("id", authUser.id).maybeSingle();
        const isAdmin = prof?.role === "admin" || prof?.is_admin || authUser.email === "silvatiktok211@gmail.com";
        
        if (isAdmin) {
          navigate({ to: "/admin" });
        } else {
          navigate({ to: "/" });
        }
      };
      checkRoleAndRedirect();
    }
  }, [authUser, authLoading, navigate]);

  useEffect(() => {
    let isMounted = true;
    
    // Timeout de segurança para não ficar preso no loading
    const timeout = setTimeout(() => {
      if (isMounted && loading) {
        setLoading(false);
      }
    }, 10000);

    return () => {
      isMounted = false;
      clearTimeout(timeout);
    };
  }, [loading]);

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setBanned(null);
    if (!acceptedTerms) {
      toast.error("Você precisa aceitar os termos de uso para entrar.");
      return;
    }
    const parsed = schema.safeParse({ email, password });
    if (!parsed.success) { 
      const msg = parsed.error.issues[0].message;
      toast.error(msg); 
      setError(msg);
      return; 
    }
    setLoading(true);
    try {
      const { data: authData, error: authErr } = await supabase.auth.signInWithPassword(parsed.data);
      if (authErr) throw authErr;

      if (authData.user) {
        console.log("Login: Success for user", authData.user.id);
        const { data: prof } = await supabase.from("profiles").select("status, role, is_admin").eq("id", authData.user.id).maybeSingle();
        
        if (prof?.status === "suspended" || prof?.status === "banned") {
          setBanned(prof.status as "suspended" | "banned");
          await supabase.auth.signOut();
          setLoading(false);
          return;
        }

        const isAdmin = prof?.role === "admin" || prof?.is_admin || authData.user.email === "silvatiktok211@gmail.com";
        toast.success("Bem-vindo de volta!");
        setLoading(false);
        
        if (isAdmin) {
          window.location.replace("/admin");
        } else {
          window.location.replace("/");
        }
      }
    } catch (err: any) {
      console.error("Login error:", err);
      setError(err.message || "Erro desconhecido ao entrar");
      setLoading(false); // Garantir que o loading pare em caso de erro
    }
  };

  const onGoogle = async () => {
    setError(null);
    if (!acceptedTerms) {
      toast.error("Você precisa aceitar os termos de uso antes de continuar.");
      return;
    }
    setLoading(true);
    try {
      console.log("Login: Starting Google login with Supabase (Managed)...");
      const { error } = await supabase.auth.signInWithOAuth({
        provider: 'google',
        options: {
          redirectTo: window.location.origin,
        },
      });
      
      if (error) throw error;
    } catch (err: any) {
      console.error("Google login error:", err);
      setError("Erro ao tentar entrar com o Google.");
      toast.error("Erro ao entrar com Google");
      setLoading(false);
    }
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

      <AnimatePresence>
        {(error || banned) && (
          <motion.div initial={{ opacity: 0, y: -10 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -10 }} className="mt-4">
            <Alert variant="destructive" className="rounded-2xl bg-destructive/5 border-destructive/20">
              <AlertCircle className="h-4 w-4" />
              <AlertTitle className="font-bold">
                {banned === "suspended" ? "Conta Suspensa" : banned === "banned" ? "Conta Banida" : "Erro ao entrar"}
              </AlertTitle>
              <AlertDescription className="text-xs">
                {banned 
                  ? "Esta conta foi restrita por violar nossos termos. Por favor, entre em contato com nosso suporte amigável para resolver isso." 
                  : error}
              </AlertDescription>
              {banned && (
                <Button variant="outline" size="sm" className="mt-3 w-full rounded-full h-8 text-xs gap-1.5" asChild>
                  <a href="https://wa.me/5500000000000" target="_blank" rel="noreferrer">
                    <Phone className="h-3 w-3" /> Falar com suporte
                  </a>
                </Button>
              )}
            </Alert>
          </motion.div>
        )}
      </AnimatePresence>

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

        <div className="flex items-center space-x-2 py-2 bg-secondary/30 p-3 rounded-xl border border-border/50">
          <Checkbox 
            id="terms-login" 
            checked={acceptedTerms} 
            onCheckedChange={(checked) => setAcceptedTerms(!!checked)} 
            className="h-5 w-5 border-2"
          />
          <Label htmlFor="terms-login" className="text-[11px] leading-tight text-muted-foreground cursor-pointer select-none">
            Li e aceito os <Link to="/termos" className="text-primary font-bold hover:underline">Termos de Uso</Link>.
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

      <div className="mt-10 text-center">
        <p className="text-sm text-muted-foreground mb-3">Não tem uma conta?</p>
        <Button variant="outline" asChild className="w-full rounded-full h-11 border-primary/20 hover:bg-primary/5 text-primary font-bold">
          <Link to="/cadastro">Criar minha conta gratuita</Link>
        </Button>
      </div>
    </div>
  );
}
