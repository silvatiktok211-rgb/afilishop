import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useState, type FormEvent } from "react";
import { Trash2, ArrowLeft, Tag, Plus } from "lucide-react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { slugify } from "@/lib/format";

type Cat = { id: string; name: string; slug: string; icon: string | null };

export const Route = createFileRoute("/_app/admin/categorias")({
  component: CategoriesAdmin,
});

function CategoriesAdmin() {
  const [cats, setCats] = useState<Cat[]>([]);
  const [name, setName] = useState("");
  const [icon, setIcon] = useState("");
  const [loading, setLoading] = useState(false);

  const load = async () => {
    try {
      const { data, error } = await supabase.from("categories").select("id,name,slug,icon").order("name");
      if (error) throw error;
      setCats((data as Cat[]) ?? []);
    } catch (err) {
      console.error("[CategoriesAdmin] Error loading:", err);
      toast.error("Erro ao carregar categorias");
    }
  };
  useEffect(() => { load(); }, []);

  const onAdd = async (e: FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return;
    setLoading(true);
    const { error } = await supabase.from("categories").insert({ 
      name: name.trim(), 
      slug: slugify(name),
      icon: icon.trim() || null 
    });
    setLoading(false);
    if (error) { toast.error(error.message); return; }
    setName("");
    setIcon("");
    toast.success("Categoria criada");
    load();
  };

  const onDelete = async (id: string) => {
    if (!confirm("Remover categoria?")) return;
    const { error } = await supabase.from("categories").delete().eq("id", id);
    if (error) { toast.error(error.message); return; }
    load();
  };

  return (
    <div className="px-4 py-4">
      <h1 className="mb-4 text-2xl font-display font-bold">Categorias</h1>
      <form onSubmit={onAdd} className="mb-4 flex gap-2">
        <Input placeholder="Nova categoria" value={name} onChange={(e) => setName(e.target.value)} />
        <Button type="submit" className="rounded-full">Adicionar</Button>
      </form>
      <div className="space-y-2">
        {cats.map((c) => (
          <div key={c.id} className="flex items-center gap-3 rounded-xl border border-border bg-card p-3">
            <div className="flex-1">
              <p className="font-medium">{c.name}</p>
              <p className="text-xs text-muted-foreground">{c.slug}</p>
            </div>
            <Button variant="ghost" size="icon" onClick={() => onDelete(c.id)}><Trash2 className="h-4 w-4 text-destructive" /></Button>
          </div>
        ))}
      </div>
    </div>
  );
}
