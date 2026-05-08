import { createFileRoute, useNavigate } from "@tanstack/react-router";
import { useEffect, useState, type FormEvent } from "react";
import { toast } from "sonner";
import { ArrowLeft, Save, Sparkles } from "lucide-react";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { usePoints } from "@/hooks/usePoints";
import { Button } from "@/components/ui/button";
import { VerificationBadge } from "@/components/VerificationBadge";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";

export const Route = createFileRoute("/_app/conta/configuracoes")({
  component: SettingsPage,
});

function SettingsPage() {
  const { user, profile, loading, refreshProfile } = useAuth();
  const { balance } = usePoints();
  const navigate = useNavigate();
  const [form, setForm] = useState({ display_name: "", phone: "" });
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!loading && !user) navigate({ to: "/login" });
  }, [loading, user, navigate]);

  useEffect(() => {
    if (!user) return;
    (async () => {
      const { data } = await supabase.from("profiles").select("display_name, phone").eq("id", user.id).maybeSingle();
      if (data) setForm({ display_name: data.display_name ?? "", phone: data.phone ?? "" });
    })();
  }, [user]);

  const onSave = async (e: FormEvent) => {
    e.preventDefault();
    if (!user) return;
    setSaving(true);
    const { error } = await supabase.from("profiles").update({
      display_name: form.display_name.trim() || null,
      phone: form.phone.trim() || null,
    }).eq("id", user.id);
    
    if (!error) await refreshProfile();
    
    setSaving(false);
    if (error) { toast.error(error.message); return; }
    toast.success("Perfil atualizado");
  };

  if (!user) return null;

  return (
    <div className="px-4 py-6 max-w-xl mx-auto">
      <div className="flex items-center gap-2 mb-4">
        <Button variant="ghost" size="icon" onClick={() => navigate({ to: "/conta" })}><ArrowLeft className="h-4 w-4" /></Button>
        <h1 className="text-2xl font-display font-bold">Minhas configurações</h1>
      </div>

      <div className="rounded-2xl border border-border bg-gradient-to-br from-primary/15 to-primary/5 p-4 mb-5 flex items-center gap-3">
        <div className="h-12 w-12 rounded-full bg-primary/20 flex items-center justify-center">
          <Sparkles className="h-6 w-6 text-primary" />
        </div>
        <div>
          <p className="text-xs uppercase tracking-wider text-muted-foreground">Seus pontos</p>
          <p className="text-2xl font-display font-bold text-primary">{balance.toLocaleString("pt-BR")}</p>
        </div>
      </div>

      <form onSubmit={onSave} className="rounded-2xl border border-border bg-card p-4 space-y-4">
        <div>
          <Label>Email</Label>
          <Input value={user.email ?? ""} disabled className="mt-1" />
        </div>
        <div>
          <Label className="flex items-center gap-2">
            Nome de exibição
            <VerificationBadge type={profile?.verification_type || "none"} />
          </Label>
          <Input value={form.display_name} onChange={(e) => setForm({ ...form, display_name: e.target.value })} placeholder="Seu nome" className="mt-1" />
        </div>
        <div>
          <Label>Telefone</Label>
          <Input value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} placeholder="(00) 00000-0000" className="mt-1" />
        </div>
        <Button type="submit" disabled={saving} className="w-full rounded-full">
          <Save className="mr-2 h-4 w-4" /> Salvar alterações
        </Button>
      </form>
    </div>
  );
}
