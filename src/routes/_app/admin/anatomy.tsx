import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useRef, useState, useCallback } from "react";
import { Plus, X, Save, Check, Upload, Trash2, Square, RectangleVertical, RectangleHorizontal } from "lucide-react";
import { toast } from "sonner";
import { supabase } from "@/integrations/supabase/client";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Tabs, TabsList, TabsTrigger, TabsContent } from "@/components/ui/tabs";
import { Slider } from "@/components/ui/slider";
import NikeAirMagShowcase from "@/components/NikeAirMag";

export const Route = createFileRoute("/_app/admin/anatomy")({
  component: AnatomyAdmin,
});

const SETTING_KEY = "anatomy_showcase";
const VIDEO_KEY = "nike_air_mag_video";
const ACCENT = "#FF6B00";

type Dot = {
  id: number;
  label: string;
  x: number;
  y: number;
  color: string;
  labelColor: string;
  size: number;
};

type Config = {
  title: string;
  tag: string;
  footer: string;
  videoFormat: "square" | "portrait" | "wide";
  accentColor: string;
  bgColor: string;
  videoUrl: string | null;
  dots: Dot[];
};

const DEFAULT: Config = {
  title: "NIKE AIR MAG",
  tag: "Anatomy",
  footer: "toque nos pontos",
  videoFormat: "wide",
  accentColor: "#FF6B00",
  bgColor: "#080808",
  videoUrl: null,
  dots: [
    { id: 1, label: "Componente 01", x: 50, y: 50, color: "#FFFFFF", labelColor: "#FFFFFF", size: 14 },
  ],
};

function AnatomyAdmin() {
  const [config, setConfig] = useState<Config>(DEFAULT);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [saving, setSaving] = useState(false);
  const [savedFlash, setSavedFlash] = useState(false);
  const [uploading, setUploading] = useState(false);
  const fileRef = useRef<HTMLInputElement>(null);
  const previewRef = useRef<HTMLDivElement>(null);
  const dragRef = useRef<{ id: number } | null>(null);

  useEffect(() => {
    (async () => {
      const [{ data: row }, { data: vRow }] = await Promise.all([
        supabase.from("site_settings").select("value").eq("key", SETTING_KEY).maybeSingle(),
        supabase.from("site_settings").select("value").eq("key", VIDEO_KEY).maybeSingle(),
      ]);
      const v = (row?.value as Partial<Config>) ?? {};
      const merged: Config = {
        ...DEFAULT,
        ...v,
        dots: v.dots && v.dots.length ? v.dots : DEFAULT.dots,
        videoUrl: v.videoUrl ?? ((vRow?.value as any)?.url as string) ?? null,
      };
      setConfig(merged);
      setSelectedId(merged.dots[0]?.id ?? null);
    })();
  }, []);

  const selectedDot = config.dots.find((d) => d.id === selectedId) ?? null;

  const updateDot = (id: number, patch: Partial<Dot>) => {
    setConfig((c) => ({ ...c, dots: c.dots.map((d) => (d.id === id ? { ...d, ...patch } : d)) }));
  };

  const addDot = () => {
    const id = Math.max(0, ...config.dots.map((d) => d.id)) + 1;
    const newDot: Dot = {
      id, label: `Componente ${String(id).padStart(2, "0")}`,
      x: 50, y: 50, color: "#FFFFFF", labelColor: "#FFFFFF", size: 14,
    };
    setConfig((c) => ({ ...c, dots: [...c.dots, newDot] }));
    setSelectedId(id);
  };

  const removeDot = (id: number) => {
    setConfig((c) => ({ ...c, dots: c.dots.filter((d) => d.id !== id) }));
    if (selectedId === id) setSelectedId(null);
  };

  const onDotMouseDown = (e: React.MouseEvent, id: number) => {
    e.preventDefault();
    e.stopPropagation();
    setSelectedId(id);
    dragRef.current = { id };
  };

  const onPreviewMouseMove = useCallback((e: React.MouseEvent) => {
    if (!dragRef.current || !previewRef.current) return;
    const rect = previewRef.current.getBoundingClientRect();
    const x = Math.max(0, Math.min(100, ((e.clientX - rect.left) / rect.width) * 100));
    const y = Math.max(0, Math.min(100, ((e.clientY - rect.top) / rect.height) * 100));
    updateDot(dragRef.current.id, { x: Math.round(x * 10) / 10, y: Math.round(y * 10) / 10 });
  }, []);

  const onPreviewMouseUp = () => { dragRef.current = null; };

  const handleVideoUpload = async (file: File) => {
    if (!file.type.startsWith("video/")) {
      toast.error("Selecione um vídeo válido.");
      return;
    }
    setUploading(true);
    try {
      const ext = file.name.split(".").pop() || "mp4";
      const path = `anatomy/${Date.now()}.${ext}`;
      const { error } = await supabase.storage.from("videos").upload(path, file, { contentType: file.type });
      if (error) throw error;
      const { data: pub } = supabase.storage.from("videos").getPublicUrl(path);
      setConfig((c) => ({ ...c, videoUrl: pub.publicUrl }));
      toast.success("Vídeo carregado. Não esqueça de salvar.");
    } catch (e: any) {
      toast.error(e.message || "Falha no upload.");
    } finally {
      setUploading(false);
    }
  };

  const onSave = async () => {
    setSaving(true);
    try {
      const { error } = await supabase
        .from("site_settings")
        .upsert({ key: SETTING_KEY, value: config as any }, { onConflict: "key" });
      if (error) throw error;
      if (config.videoUrl) {
        await supabase
          .from("site_settings")
          .upsert({ key: VIDEO_KEY, value: { url: config.videoUrl } as any }, { onConflict: "key" });
      }
      toast.success("Configuração salva!");
      setSavedFlash(true);
      setTimeout(() => setSavedFlash(false), 2000);
    } catch (e: any) {
      toast.error(e.message || "Falha ao salvar.");
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="min-h-screen" style={{ background: "#050810", color: "#fff", fontFamily: "'Space Mono', ui-monospace, monospace" }}>
      <header className="flex items-center justify-between px-6 py-4 border-b" style={{ borderColor: "#1f2937" }}>
        <div className="flex items-center gap-3">
          <div className="h-9 w-9 rounded-md flex items-center justify-center font-bold" style={{ background: ACCENT, color: "#000" }}>A</div>
          <div>
            <div className="font-bold tracking-wider">
              AFILE<span style={{ color: ACCENT }}>SHOP</span>
            </div>
            <div className="text-[10px] uppercase tracking-[0.25em] opacity-50">Painel Anatomy · Admin</div>
          </div>
        </div>
        <Button
          onClick={onSave}
          disabled={saving}
          className="rounded-md font-bold"
          style={{
            background: savedFlash ? "#10b981" : ACCENT,
            color: "#000",
            transition: "background 0.2s",
          }}
        >
          {savedFlash ? <><Check className="h-4 w-4 mr-2" /> SALVO</> : <><Save className="h-4 w-4 mr-2" /> {saving ? "SALVANDO..." : "SALVAR"}</>}
        </Button>
      </header>

      <div className="flex flex-col md:flex-row gap-4 p-4 md:p-6">
        <aside className="w-full md:w-[340px] shrink-0 rounded-xl p-4" style={{ background: "#111827", border: "1px solid #1f2937" }}>
          <Tabs defaultValue="pontos">
            <TabsList className="grid grid-cols-3 w-full" style={{ background: "#0a0f1a" }}>
              <TabsTrigger value="pontos">Pontos</TabsTrigger>
              <TabsTrigger value="video">Vídeo</TabsTrigger>
              <TabsTrigger value="cores">Cores</TabsTrigger>
            </TabsList>

            <TabsContent value="pontos" className="space-y-3 mt-4">
              <div className="space-y-1.5 max-h-[260px] overflow-y-auto pr-1">
                {config.dots.map((d) => (
                  <div
                    key={d.id}
                    onClick={() => setSelectedId(d.id)}
                    className="flex items-center gap-2 px-3 py-2 rounded-md cursor-pointer text-xs"
                    style={{
                      background: selectedId === d.id ? `${ACCENT}11` : "#0a0f1a",
                      border: `1px solid ${selectedId === d.id ? ACCENT : "#1f2937"}`,
                    }}
                  >
                    <span className="h-3 w-3 rounded-full shrink-0" style={{ background: d.color, border: "1px solid #fff3" }} />
                    <span className="flex-1 truncate">{d.label}</span>
                    <span className="opacity-50 text-[10px]">{d.x.toFixed(0)},{d.y.toFixed(0)}</span>
                    <button onClick={(e) => { e.stopPropagation(); removeDot(d.id); }} className="opacity-60 hover:opacity-100">
                      <X className="h-3.5 w-3.5" />
                    </button>
                  </div>
                ))}
              </div>
              <Button onClick={addDot} variant="outline" className="w-full rounded-md" style={{ borderColor: ACCENT, color: ACCENT, background: "transparent" }}>
                <Plus className="h-4 w-4 mr-1" /> ADICIONAR
              </Button>

              {selectedDot && (
                <div className="space-y-3 pt-3 mt-3 border-t" style={{ borderColor: "#1f2937" }}>
                  <FieldLabel>Etiqueta</FieldLabel>
                  <DarkInput value={selectedDot.label} onChange={(v) => updateDot(selectedDot.id, { label: v })} />

                  <div className="grid grid-cols-2 gap-2">
                    <div>
                      <FieldLabel>X (%)</FieldLabel>
                      <DarkInput type="number" value={String(selectedDot.x)} onChange={(v) => updateDot(selectedDot.id, { x: clamp(+v, 0, 100) })} />
                    </div>
                    <div>
                      <FieldLabel>Y (%)</FieldLabel>
                      <DarkInput type="number" value={String(selectedDot.y)} onChange={(v) => updateDot(selectedDot.id, { y: clamp(+v, 0, 100) })} />
                    </div>
                  </div>

                  <ColorRow label="Cor do ponto" value={selectedDot.color} onChange={(v) => updateDot(selectedDot.id, { color: v })} />
                  <ColorRow label="Cor do texto" value={selectedDot.labelColor} onChange={(v) => updateDot(selectedDot.id, { labelColor: v })} />

                  <div>
                    <FieldLabel>Tamanho ({selectedDot.size}px)</FieldLabel>
                    <Slider min={6} max={28} step={1} value={[selectedDot.size]} onValueChange={([v]) => updateDot(selectedDot.id, { size: v })} />
                  </div>
                </div>
              )}
            </TabsContent>

            <TabsContent value="video" className="space-y-3 mt-4">
              <FieldLabel>Formato</FieldLabel>
              <div className="grid grid-cols-3 gap-2">
                <FormatCard active={config.videoFormat === "square"} onClick={() => setConfig((c) => ({ ...c, videoFormat: "square" }))} icon={<Square className="h-5 w-5" />} name="Quadrado" ratio="1:1" />
                <FormatCard active={config.videoFormat === "portrait"} onClick={() => setConfig((c) => ({ ...c, videoFormat: "portrait" }))} icon={<RectangleVertical className="h-5 w-5" />} name="Retrato" ratio="4:5" />
                <FormatCard active={config.videoFormat === "wide"} onClick={() => setConfig((c) => ({ ...c, videoFormat: "wide" }))} icon={<RectangleHorizontal className="h-5 w-5" />} name="Paisagem" ratio="16:9" />
              </div>

              <FieldLabel>Título</FieldLabel>
              <DarkInput value={config.title} onChange={(v) => setConfig((c) => ({ ...c, title: v }))} />

              <FieldLabel>Tag</FieldLabel>
              <DarkInput value={config.tag} onChange={(v) => setConfig((c) => ({ ...c, tag: v }))} />

              <FieldLabel>Rodapé</FieldLabel>
              <DarkInput value={config.footer} onChange={(v) => setConfig((c) => ({ ...c, footer: v }))} />

              <FieldLabel>Vídeo</FieldLabel>
              <input ref={fileRef} type="file" accept="video/mp4,video/webm,video/quicktime" hidden onChange={(e) => e.target.files?.[0] && handleVideoUpload(e.target.files[0])} />
              <div
                onClick={() => fileRef.current?.click()}
                className="rounded-md border-2 border-dashed flex flex-col items-center justify-center py-6 cursor-pointer text-xs text-center px-3"
                style={{ borderColor: "#374151", background: "#0a0f1a" }}
              >
                <Upload className="h-5 w-5 mb-2 opacity-60" />
                <span className="opacity-80">{uploading ? "Enviando..." : "Arraste seu vídeo aqui ou clique para selecionar"}</span>
                <span className="opacity-40 mt-1">MP4 · WebM · MOV</span>
              </div>
              {config.videoUrl && (
                <div className="space-y-2">
                  <video src={config.videoUrl} autoPlay loop muted playsInline className="w-full rounded-md bg-black aspect-video" />
                  <Button variant="ghost" size="sm" className="w-full text-xs opacity-70" onClick={() => setConfig((c) => ({ ...c, videoUrl: null }))}>
                    <Trash2 className="h-3 w-3 mr-1" /> Remover vídeo
                  </Button>
                </div>
              )}
            </TabsContent>

            <TabsContent value="cores" className="space-y-3 mt-4">
              <ColorRow label="Cor de destaque" value={config.accentColor} onChange={(v) => setConfig((c) => ({ ...c, accentColor: v }))} />
              <ColorRow label="Fundo do showcase" value={config.bgColor} onChange={(v) => setConfig((c) => ({ ...c, bgColor: v }))} />

              <FieldLabel>Tema rápido</FieldLabel>
              <div className="grid grid-cols-3 gap-2">
                <ThemeCard name="Dark" bg="#0a0f1a" card="#111827" active={config.bgColor === "#0a0f1a"} onClick={() => setConfig((c) => ({ ...c, bgColor: "#0a0f1a" }))} />
                <ThemeCard name="Midnight" bg="#050a10" card="#0d1520" active={config.bgColor === "#050a10"} onClick={() => setConfig((c) => ({ ...c, bgColor: "#050a10" }))} />
                <ThemeCard name="Charcoal" bg="#141414" card="#1c1c1c" active={config.bgColor === "#141414"} onClick={() => setConfig((c) => ({ ...c, bgColor: "#141414" }))} />
              </div>
            </TabsContent>
          </Tabs>
        </aside>

        <main className="flex-1 rounded-xl p-4" style={{ background: "#111827", border: "1px solid #1f2937" }}>
          <div className="text-[10px] uppercase tracking-[0.25em] opacity-50 mb-3">Pré-visualização · arraste os pontos</div>
          <div
            ref={previewRef}
            onMouseMove={onPreviewMouseMove}
            onMouseUp={onPreviewMouseUp}
            onMouseLeave={onPreviewMouseUp}
            className="relative"
            style={{ userSelect: "none" }}
          >
            <NikeAirMagShowcase configOverride={config} interactive={false} />
            <div className="absolute inset-0 pointer-events-none">
              {config.dots.map((d) => (
                <div
                  key={d.id}
                  onMouseDown={(e) => onDotMouseDown(e, d.id)}
                  className="absolute pointer-events-auto"
                  style={{
                    left: `${d.x}%`, top: `${d.y}%`,
                    width: Math.max(28, d.size + 18),
                    height: Math.max(28, d.size + 18),
                    transform: "translate(-50%,-50%)",
                    cursor: "grab",
                    borderRadius: "50%",
                    boxShadow: selectedId === d.id ? `0 0 0 2px ${ACCENT}, 0 0 18px ${ACCENT}66` : "none",
                  }}
                />
              ))}
            </div>
          </div>
        </main>
      </div>
    </div>
  );
}

function clamp(n: number, min: number, max: number) {
  if (Number.isNaN(n)) return min;
  return Math.min(max, Math.max(min, n));
}

function FieldLabel({ children }: { children: React.ReactNode }) {
  return <Label className="text-[10px] uppercase tracking-[0.18em] opacity-60">{children}</Label>;
}

function DarkInput({ value, onChange, type = "text" }: { value: string; onChange: (v: string) => void; type?: string }) {
  return (
    <Input
      type={type}
      value={value}
      onChange={(e) => onChange(e.target.value)}
      className="h-9 text-xs"
      style={{ background: "#1f2937", borderColor: "#374151", color: "#fff" }}
    />
  );
}

function ColorRow({ label, value, onChange }: { label: string; value: string; onChange: (v: string) => void }) {
  return (
    <div>
      <FieldLabel>{label}</FieldLabel>
      <div className="flex items-center gap-2 mt-1">
        <input
          type="color"
          value={value}
          onChange={(e) => onChange(e.target.value)}
          className="h-9 w-10 rounded-md cursor-pointer border-0 bg-transparent p-0"
          style={{ background: "#1f2937" }}
        />
        <Input
          value={value}
          onChange={(e) => onChange(e.target.value)}
          className="h-9 text-xs flex-1 font-mono"
          style={{ background: "#1f2937", borderColor: "#374151", color: "#fff" }}
        />
      </div>
    </div>
  );
}

function FormatCard({ active, onClick, icon, name, ratio }: { active: boolean; onClick: () => void; icon: React.ReactNode; name: string; ratio: string }) {
  return (
    <button
      onClick={onClick}
      className="rounded-md p-2 flex flex-col items-center gap-1 text-[10px] transition-all"
      style={{
        background: active ? `${ACCENT}11` : "#0a0f1a",
        border: `1px solid ${active ? ACCENT : "#1f2937"}`,
        color: active ? ACCENT : "#fff",
      }}
    >
      {icon}
      <span className="font-bold">{name}</span>
      <span className="opacity-60">{ratio}</span>
    </button>
  );
}

function ThemeCard({ name, bg, card, active, onClick }: { name: string; bg: string; card: string; active: boolean; onClick: () => void }) {
  return (
    <button
      onClick={onClick}
      className="rounded-md p-2 flex flex-col gap-1 transition-all"
      style={{ border: `1px solid ${active ? ACCENT : "#1f2937"}` }}
    >
      <div className="h-8 rounded-sm overflow-hidden flex">
        <div style={{ background: bg, width: "60%" }} />
        <div style={{ background: card, width: "40%" }} />
      </div>
      <span className="text-[10px] font-bold" style={{ color: active ? ACCENT : "#fff" }}>{name}</span>
    </button>
  );
}
