import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useRef, useState, type FormEvent } from "react";
import {
  Trash2,
  ArrowLeft,
  Plus,
  Edit,
  Save,
  X,
  Upload,
  Loader2,
  ShoppingBag,
  Shirt,
  Gamepad2,
  Home,
  Dumbbell,
  Briefcase,
  Sparkles,
  Smartphone,
  Footprints,
  Palette,
  BookOpen,
} from "lucide-react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { slugify } from "@/lib/format";
import { useAuth } from "@/hooks/useAuth";

type Cat = { id: string; name: string; slug: string; icon: string | null };

const ICON_OPTIONS = [
  { value: "icon:shopping-bag", label: "Compras", Icon: ShoppingBag },
  { value: "icon:shirt", label: "Moda", Icon: Shirt },
  { value: "icon:gamepad", label: "Games", Icon: Gamepad2 },
  { value: "icon:home", label: "Casa", Icon: Home },
  { value: "icon:dumbbell", label: "Esportes", Icon: Dumbbell },
  { value: "icon:briefcase", label: "Bolsas", Icon: Briefcase },
  { value: "icon:sparkles", label: "Beleza", Icon: Sparkles },
  { value: "icon:smartphone", label: "Eletrônicos", Icon: Smartphone },
  { value: "icon:footprints", label: "Calçados", Icon: Footprints },
  { value: "icon:palette", label: "Decoração", Icon: Palette },
  { value: "icon:book", label: "Papelaria", Icon: BookOpen },
];

const isImageValue = (value?: string | null) =>\n  !!value && /^(?:https?:\\/\\/|\\/)/i.test(value);

function CategoryVisual({
  value,
  fallback,
  className = "h-5 w-5",
}: {
  value?: string | null;
  fallback: string;
  className?: string;
}) {
  if (isImageValue(value))
    return (
      <img
        src={value!}
        alt=""
        className="h-full w-full object-contain p-1"
        loading="lazy"
        decoding="async"
      />
    );
  const option = ICON_OPTIONS.find((item) => item.value === value);
  if (option) return <option.Icon className={className} />;
  if (value) return <span className="text-lg leading-none">{value}</span>;
  return (
    <span className="text-lg font-bold leading-none text-muted-foreground">
      {fallback.slice(0, 1)}
    </span>
  );
}

export const Route = createFileRoute("/_app/admin/categorias")({
  component: CategoriesAdmin,
});

function CategoriesAdmin() {
  const { user, isAdmin, isEditor, loading: authLoading } = useAuth();
  const [cats, setCats] = useState<Cat[]>([]);
  const [name, setName] = useState("");
  const [icon, setIcon] = useState("");
  const [loading, setLoading] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [editingId, setEditingId] = useState<string | null>(null);
  const [editName, setEditName] = useState("");
  const [editIcon, setEditIcon] = useState("");
  const addFileRef = useRef<HTMLInputElement>(null);
  const editFileRef = useRef<HTMLInputElement>(null);
  const canManageCategories = isAdmin || isEditor;

  const load = async () => {
    try {
      const { data, error } = await supabase
        .from("categories")
        .select("id,name,slug,icon")
        .order("name");
      if (error) throw error;
      setCats((data as Cat[]) ?? []);
    } catch (err) {
      console.error("[CategoriesAdmin] Error loading:", err);
      toast.error("Erro ao carregar categorias");
    }
  };
  useEffect(() => {
    load();
  }, []);

  const onAdd = async (e: FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return;
    setLoading(true);
    const { error } = await supabase.from("categories").insert({
      name: name.trim(),
      slug: slugify(name),
      icon: icon.trim() || null,
    });
    setLoading(false);
    if (error) {
      toast.error(error.message);
      return;
    }
    setName("");
    setIcon("");
    toast.success("Categoria criada");
    load();
  };

  const uploadImage = async (file: File, onDone: (url: string) => void) => {
    if (!file.type.startsWith("image/")) {
      toast.error("Envie uma imagem válida");
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      toast.error("Imagem muito grande (máx. 5MB)");
      return;
    }
    setUploading(true);
    try {
      const ext = file.name.split(".").pop() || "jpg";
      const path = `categories/${user?.id ?? "staff"}/${Date.now()}-${Math.random().toString(36).slice(2)}.${ext}`;
      const { error } = await supabase.storage
        .from("banners")
        .upload(path, file, { contentType: file.type, cacheControl: "31536000" });
      if (error) throw error;
      const { data } = supabase.storage.from("banners").getPublicUrl(path);
      onDone(data.publicUrl);
      toast.success("Imagem da categoria enviada");
    } catch (err) {
      toast.error(err instanceof Error ? err.message : "Falha ao enviar imagem");
    } finally {
      setUploading(false);
    }
  };

  const startEdit = (cat: Cat) => {
    setEditingId(cat.id);
    setEditName(cat.name);
    setEditIcon(cat.icon || "");
  };

  const onSaveEdit = async () => {
    if (!editingId || !editName.trim()) return;
    const { error } = await supabase
      .from("categories")
      .update({
        name: editName.trim(),
        slug: slugify(editName),
        icon: editIcon.trim() || null,
      })
      .eq("id", editingId);
    if (error) {
      toast.error(error.message);
      return;
    }
    toast.success("Categoria atualizada");
    setEditingId(null);
    setEditName("");
    setEditIcon("");
    load();
  };

  const clearEditVisual = async (cat: Cat) => {
    if (editingId === cat.id) {
      setEditIcon("");
      return;
    }
    const { error } = await supabase.from("categories").update({ icon: null }).eq("id", cat.id);
    if (error) {
      toast.error(error.message);
      return;
    }
    toast.success("Visual removido");
    load();
  };

  const onDelete = async (id: string) => {
    if (!confirm("Remover categoria?")) return;
    const { error } = await supabase.from("categories").delete().eq("id", id);
    if (error) {
      toast.error(error.message);
      return;
    }
    load();
  };

  if (authLoading)
    return <div className="p-8 text-center text-muted-foreground">Carregando...</div>;

  if (!canManageCategories) {
    return (
      <div className="flex flex-col items-center justify-center min-h-[60vh] p-4 text-center">
        <h2 className="text-xl font-bold mb-2">Acesso Restrito</h2>
        <p className="text-muted-foreground mb-4">
          Você não tem permissão para acessar esta página.
        </p>
        <Button asChild>
          <Link to="/">Voltar ao Início</Link>
        </Button>
      </div>
    );
  }

  return (
    <div className="px-4 py-6 max-w-2xl mx-auto">
      <div className="mb-6 flex items-center gap-2">
        <Button asChild variant="ghost" size="icon">
          <Link to="/admin">
            <ArrowLeft className="h-4 w-4" />
          </Link>
        </Button>
        <div>
          <h1 className="text-2xl font-display font-bold leading-none mb-1">Categorias</h1>
          <p className="text-sm text-muted-foreground">Organize seus produtos em grupos</p>
        </div>
      </div>

      <form onSubmit={onAdd} className="mb-8 rounded-2xl border bg-card p-6 shadow-sm space-y-4">
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <div className="space-y-2">
            <label className="text-sm font-medium">Nome da Categoria</label>
            <Input
              placeholder="Ex: Eletrônicos"
              value={name}
              onChange={(e) => setName(e.target.value)}
              className="rounded-xl"
            />
          </div>
          <div className="space-y-2">
            <label className="text-sm font-medium">Emoji, ícone ou imagem</label>
            <Input
              placeholder="Ex: 📱 ou URL da imagem"
              value={icon}
              onChange={(e) => setIcon(e.target.value)}
              className="rounded-xl"
            />
          </div>
        </div>
        <div className="space-y-3">
          <input
            ref={addFileRef}
            type="file"
            accept="image/*"
            className="hidden"
            onChange={(e) => {
              const file = e.target.files?.[0];
              if (file) uploadImage(file, setIcon);
            }}
          />
          <div className="grid grid-cols-6 gap-2">
            {ICON_OPTIONS.slice(0, 6).map(({ value, Icon, label }) => (
              <button
                key={value}
                type="button"
                title={label}
                onClick={() => setIcon(value)}
                className="h-10 rounded-xl border bg-background flex items-center justify-center text-muted-foreground transition-colors hover:border-primary hover:text-primary"
              >
                <Icon className="h-4 w-4" />
              </button>
            ))}
          </div>
          <div className="flex items-center gap-3">
            <div className="h-12 w-12 overflow-hidden rounded-xl bg-secondary flex items-center justify-center text-primary">
              <CategoryVisual value={icon} fallback={name || "C"} />
            </div>
            <Button
              type="button"
              variant="outline"
              className="rounded-full"
              onClick={() => addFileRef.current?.click()}
              disabled={uploading}
            >
              {uploading ? (
                <Loader2 className="mr-2 h-4 w-4 animate-spin" />
              ) : (
                <Upload className="mr-2 h-4 w-4" />
              )}{" "}
              Upload de imagem
            </Button>
            {icon && (
              <Button type="button" variant="ghost" size="icon" onClick={() => setIcon("")}>
                <X className="h-4 w-4" />
              </Button>
            )}
          </div>
        </div>
        <Button type="submit" disabled={loading} className="w-full rounded-full font-bold h-11">
          {loading ? (
            "Adicionando..."
          ) : (
            <>
              <Plus className="mr-2 h-4 w-4" /> Adicionar Categoria
            </>
          )}
        </Button>
      </form>

      <div className="space-y-2">
        <h2 className="text-sm font-bold uppercase tracking-wider text-muted-foreground mb-3 px-1">
          Existentes
        </h2>
        <input
          ref={editFileRef}
          type="file"
          accept="image/*"
          className="hidden"
          onChange={(e) => {
            const file = e.target.files?.[0];
            if (file) uploadImage(file, setEditIcon);
          }}
        />
        {cats.length === 0 ? (
          <p className="text-center py-8 text-sm text-muted-foreground">
            Nenhuma categoria cadastrada.
          </p>
        ) : (
          cats.map((c) => (
            <div
              key={c.id}
              className="flex items-center gap-3 rounded-2xl border border-border bg-card p-3 group hover:border-primary/50 transition-colors"
            >
              <div className="h-10 w-10 shrink-0 overflow-hidden rounded-xl bg-secondary flex items-center justify-center text-primary">
                <CategoryVisual
                  value={editingId === c.id ? editIcon : c.icon}
                  fallback={editingId === c.id ? editName : c.name}
                />
              </div>
              <div className="flex-1 min-w-0">
                {editingId === c.id ? (
                  <div className="space-y-2">
                    <Input
                      value={editName}
                      onChange={(e) => setEditName(e.target.value)}
                      className="h-9 rounded-xl"
                    />
                    <div className="flex gap-2">
                      <Input
                        value={editIcon}
                        onChange={(e) => setEditIcon(e.target.value)}
                        placeholder="Emoji, ícone ou URL"
                        className="h-9 rounded-xl"
                      />
                      <Button
                        type="button"
                        variant="outline"
                        size="icon"
                        onClick={() => editFileRef.current?.click()}
                        disabled={uploading}
                      >
                        <Upload className="h-4 w-4" />
                      </Button>
                    </div>
                    <div className="flex flex-wrap gap-1.5">
                      {ICON_OPTIONS.map(({ value, Icon, label }) => (
                        <button
                          key={value}
                          type="button"
                          title={label}
                          onClick={() => setEditIcon(value)}
                          className="h-8 w-8 rounded-lg border bg-background flex items-center justify-center text-muted-foreground hover:border-primary hover:text-primary"
                        >
                          <Icon className="h-3.5 w-3.5" />
                        </button>
                      ))}
                    </div>
                  </div>
                ) : (
                  <>
                    <p className="font-bold text-sm">{c.name}</p>
                    <p className="text-[10px] text-muted-foreground uppercase font-bold tracking-tight">
                      {c.slug}
                    </p>
                  </>
                )}
              </div>
              {editingId === c.id ? (
                <div className="flex gap-1">
                  <Button variant="ghost" size="icon" onClick={() => clearEditVisual(c)}>
                    <X className="h-4 w-4" />
                  </Button>
                  <Button variant="ghost" size="icon" onClick={onSaveEdit}>
                    <Save className="h-4 w-4 text-primary" />
                  </Button>
                </div>
              ) : (
                <div className="flex gap-1 opacity-100 md:opacity-0 md:group-hover:opacity-100 transition-opacity">
                  <Button variant="ghost" size="icon" onClick={() => startEdit(c)}>
                    <Edit className="h-4 w-4" />
                  </Button>
                  {c.icon && (
                    <Button variant="ghost" size="icon" onClick={() => clearEditVisual(c)}>
                      <X className="h-4 w-4" />
                    </Button>
                  )}
                  {canManageCategories && (
                    <Button variant="ghost" size="icon" onClick={() => onDelete(c.id)}>
                      <Trash2 className="h-4 w-4 text-destructive" />
                    </Button>
                  )}
                </div>
              )}
            </div>
          ))
        )}
      </div>
    </div>
  );
}
