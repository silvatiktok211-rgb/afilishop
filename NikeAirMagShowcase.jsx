import { useState, useRef, useCallback } from "react";

// ─── DADOS DOS HOTSPOTS ───────────────────────────────────────────────────────
// Ajuste x/y (%) para alinhar com as partes do seu vídeo
const HOTSPOTS = [
  {
    id: 0,
    x: 58, y: 52,
    label: "Auto-Lace",
    tag: "Componente 01",
    title: "Auto-Lace System",
    body: "Motores embutidos com sensores de pressão que ajustam o cadarço automaticamente ao calçar o tênis.",
    specs: [
      { label: "Material", value: "Nylon Weave" },
      { label: "Tecnologia", value: "Self-Lacing v2" },
      { label: "Peso", value: "18g" },
    ],
  },
  {
    id: 1,
    x: 22, y: 38,
    label: "LED Strip",
    tag: "Componente 02",
    title: "LED Strip",
    body: "Faixa de LEDs integrada à lateral que reage ao movimento, criando o icônico brilho azul do Air Mag.",
    specs: [
      { label: "Material", value: "Policarbonato" },
      { label: "Tecnologia", value: "Motion Reactive" },
      { label: "Peso", value: "4g" },
    ],
  },
  {
    id: 2,
    x: 44, y: 22,
    label: "Upper Shell",
    tag: "Componente 03",
    title: "Upper Shell",
    body: "Estrutura superior em material sintético termoformado, combinando rigidez estrutural com leveza extrema.",
    specs: [
      { label: "Material", value: "TPU Sintético" },
      { label: "Tecnologia", value: "Thermoform Fit" },
      { label: "Peso", value: "62g" },
    ],
  },
  {
    id: 3,
    x: 72, y: 72,
    label: "Air Sole",
    tag: "Componente 04",
    title: "Air Sole Unit",
    body: "Câmara de ar pressurizado Nike que absorve impactos e distribui energia de retorno em cada passo.",
    specs: [
      { label: "Material", value: "Borracha/PU" },
      { label: "Tecnologia", value: "Full-Length Air" },
      { label: "Peso", value: "85g" },
    ],
  },
];

// ─── COMPONENTE PRINCIPAL ─────────────────────────────────────────────────────
export default function NikeAirMagShowcase() {
  const [activeHotspot, setActiveHotspot] = useState(null);
  const [parallax, setParallax] = useState({ x: 0, y: 0 });
  const [cursorPos, setCursorPos] = useState({ x: -100, y: -100 });
  const [onHotspot, setOnHotspot] = useState(false);
  const stageRef = useRef(null);

  // Parallax + cursor customizado
  const handleMouseMove = useCallback((e) => {
    const rect = stageRef.current?.getBoundingClientRect();
    if (!rect) return;
    const mx = e.clientX - rect.left;
    const my = e.clientY - rect.top;
    setCursorPos({ x: mx, y: my });
    setParallax({
      x: ((mx - rect.width / 2) / rect.width) * 20,
      y: ((my - rect.height / 2) / rect.height) * 14,
    });
  }, []);

  const handleMouseLeave = useCallback(() => {
    setParallax({ x: 0, y: 0 });
    setCursorPos({ x: -100, y: -100 });
  }, []);

  const active = HOTSPOTS.find((h) => h.id === activeHotspot) ?? null;

  return (
    <div
      ref={stageRef}
      onMouseMove={handleMouseMove}
      onMouseLeave={handleMouseLeave}
      style={{
        position: "relative",
        width: "100%",
        height: "560px",
        background: "#080808",
        overflow: "hidden",
        borderRadius: "16px",
        cursor: "none",
        fontFamily: "'SF Pro Display', system-ui, sans-serif",
      }}
    >
      {/* ── Cursor customizado ── */}
      <div
        style={{
          position: "absolute",
          left: cursorPos.x,
          top: cursorPos.y,
          width: onHotspot ? 44 : 26,
          height: onHotspot ? 44 : 26,
          border: "1.5px solid rgba(255,255,255,0.7)",
          borderRadius: "50%",
          transform: "translate(-50%,-50%)",
          pointerEvents: "none",
          transition: "width 0.2s, height 0.2s",
          zIndex: 50,
        }}
      />

      {/* ── Top bar ── */}
      <div
        style={{
          position: "absolute",
          top: 0, left: 0, right: 0,
          padding: "20px 24px",
          display: "flex",
          alignItems: "center",
          justifyContent: "space-between",
          zIndex: 20,
        }}
      >
        <span style={{ fontSize: 11, letterSpacing: "0.25em", color: "rgba(255,255,255,0.35)", textTransform: "uppercase" }}>
          Nike Air Mag
        </span>
        <span style={{
          fontSize: 9, letterSpacing: "0.15em",
          padding: "4px 12px",
          border: "0.5px solid rgba(255,255,255,0.15)",
          borderRadius: 20,
          color: "rgba(255,255,255,0.4)",
        }}>
          Anatomy
        </span>
      </div>

      {/* ── Camada do vídeo com parallax ── */}
      <div
        style={{
          position: "absolute",
          inset: 0,
          display: "flex",
          alignItems: "center",
          justifyContent: "center",
          transform: `translate(${parallax.x}px, ${parallax.y}px)`,
          transition: "transform 0.08s linear",
          willChange: "transform",
        }}
      >
        {/*
          ╔══════════════════════════════════════════════════════════╗
          ║  SUBSTITUA src="" pela URL do seu vídeo no Lovable/CDN  ║
          ╚══════════════════════════════════════════════════════════╝
        */}
        <video
          src=""
          autoPlay
          loop
          muted
          playsInline
          style={{
            width: "100%",
            height: "100%",
            objectFit: "contain",
            position: "absolute",
            inset: 0,
          }}
        />

        {/* Glow embaixo do tênis */}
        <div style={{
          position: "absolute",
          bottom: 60,
          left: "50%",
          transform: "translateX(-50%)",
          width: 340,
          height: 32,
          background: "radial-gradient(ellipse, rgba(60,140,255,0.3) 0%, transparent 70%)",
          borderRadius: "50%",
          animation: "pulseGlow 2.5s ease-in-out infinite",
        }} />

        {/* ── Hotspots ── */}
        {HOTSPOTS.map((h) => (
          <HotspotMarker
            key={h.id}
            hotspot={h}
            isActive={activeHotspot === h.id}
            onClick={() => setActiveHotspot(h.id === activeHotspot ? null : h.id)}
            onEnter={() => setOnHotspot(true)}
            onLeave={() => setOnHotspot(false)}
          />
        ))}
      </div>

      {/* ── Painel lateral de detalhes ── */}
      <DetailPanel hotspot={active} onClose={() => setActiveHotspot(null)} />

      {/* ── Hint ── */}
      <p style={{
        position: "absolute",
        bottom: 20, left: 24,
        fontSize: 10,
        letterSpacing: "0.1em",
        color: "rgba(255,255,255,0.2)",
        margin: 0,
      }}>
        passe o mouse • clique nos pontos
      </p>

      <style>{`
        @keyframes pulseGlow {
          0%,100%{opacity:0.5;transform:translateX(-50%) scaleX(1)}
          50%{opacity:1;transform:translateX(-50%) scaleX(1.1)}
        }
        @keyframes ringPulse {
          0%{opacity:0.8;transform:scale(1)}
          100%{opacity:0;transform:scale(1.8)}
        }
      `}</style>
    </div>
  );
}

// ─── HOTSPOT MARKER ───────────────────────────────────────────────────────────
function HotspotMarker({ hotspot, isActive, onClick, onEnter, onLeave }) {
  const [hovered, setHovered] = useState(false);

  return (
    <div
      onClick={onClick}
      onMouseEnter={() => { setHovered(true); onEnter(); }}
      onMouseLeave={() => { setHovered(false); onLeave(); }}
      style={{
        position: "absolute",
        left: `${hotspot.x}%`,
        top: `${hotspot.y}%`,
        transform: "translate(-50%,-50%)",
        cursor: "none",
        zIndex: 30,
        display: "flex",
        alignItems: "center",
        gap: 10,
      }}
    >
      {/* Anel pulsante */}
      <div style={{ position: "relative", width: 32, height: 32, flexShrink: 0 }}>
        <div style={{
          position: "absolute",
          inset: -6,
          border: "1px solid rgba(255,255,255,0.25)",
          borderRadius: "50%",
          animation: "ringPulse 2s ease-out infinite",
          animationDelay: `${hotspot.id * 0.4}s`,
        }} />
        <div style={{
          width: "100%", height: "100%",
          border: `1.5px solid ${hovered || isActive ? "#fff" : "rgba(255,255,255,0.7)"}`,
          borderRadius: "50%",
          background: hovered || isActive ? "rgba(255,255,255,0.12)" : "transparent",
          display: "flex",
          alignItems: "center",
          justifyContent: "center",
          transition: "all 0.2s",
          transform: hovered ? "scale(1.15)" : "scale(1)",
        }}>
          <div style={{ width: 8, height: 8, background: "#fff", borderRadius: "50%" }} />
        </div>
      </div>

      {/* Label flutuante */}
      <span style={{
        fontSize: 11,
        letterSpacing: "0.07em",
        color: hovered || isActive ? "rgba(255,255,255,0.9)" : "rgba(255,255,255,0.45)",
        whiteSpace: "nowrap",
        pointerEvents: "none",
        transition: "color 0.2s",
      }}>
        {hotspot.label}
      </span>
    </div>
  );
}

// ─── PAINEL DE DETALHES ───────────────────────────────────────────────────────
function DetailPanel({ hotspot, onClose }) {
  const isOpen = hotspot !== null;

  return (
    <div style={{
      position: "absolute",
      right: 0, top: 0, bottom: 0,
      width: 268,
      background: "rgba(6,6,8,0.97)",
      borderLeft: "0.5px solid rgba(255,255,255,0.07)",
      padding: "28px 24px",
      display: "flex",
      flexDirection: "column",
      gap: 18,
      transform: isOpen ? "translateX(0)" : "translateX(100%)",
      transition: "transform 0.35s cubic-bezier(0.25,0.46,0.45,0.94)",
      zIndex: 40,
    }}>
      {/* Fechar */}
      <button
        onClick={onClose}
        style={{
          position: "absolute",
          top: 18, right: 18,
          width: 28, height: 28,
          border: "0.5px solid rgba(255,255,255,0.15)",
          borderRadius: "50%",
          background: "transparent",
          color: "rgba(255,255,255,0.4)",
          fontSize: 12,
          cursor: "pointer",
          display: "flex", alignItems: "center", justifyContent: "center",
        }}
      >
        ✕
      </button>

      {hotspot && (
        <>
          <div>
            <p style={{ fontSize: 9, letterSpacing: "0.2em", color: "rgba(255,255,255,0.3)", marginBottom: 6, textTransform: "uppercase" }}>
              {hotspot.tag}
            </p>
            <h2 style={{ fontSize: 22, fontWeight: 600, color: "#fff", letterSpacing: "-0.02em", lineHeight: 1.2, margin: 0 }}>
              {hotspot.title}
            </h2>
          </div>

          <p style={{ fontSize: 13, lineHeight: 1.75, color: "rgba(255,255,255,0.45)", margin: 0, flex: 1 }}>
            {hotspot.body}
          </p>

          <div>
            {hotspot.specs.map((s) => (
              <div key={s.label} style={{
                display: "flex",
                justifyContent: "space-between",
                alignItems: "center",
                padding: "10px 0",
                borderTop: "0.5px solid rgba(255,255,255,0.06)",
              }}>
                <span style={{ fontSize: 11, color: "rgba(255,255,255,0.3)", letterSpacing: "0.05em" }}>{s.label}</span>
                <span style={{ fontSize: 12, color: "rgba(255,255,255,0.7)", fontWeight: 500 }}>{s.value}</span>
              </div>
            ))}
          </div>
        </>
      )}
    </div>
  );
}
