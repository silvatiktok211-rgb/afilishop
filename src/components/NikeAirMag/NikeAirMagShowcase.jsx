import { useState, useRef, useCallback, useEffect } from "react";
import { supabase } from "@/integrations/supabase/client";

const DEFAULT_VIDEO_SRC = "/videos/Nike_Air_Mag_deconstructed_floating.mp4";

const DEFAULT_CONFIG = {
  title: "NIKE AIR MAG",
  tag: "Anatomy",
  footer: "toque nos pontos",
  videoFormat: "wide", // 'square' | 'portrait' | 'wide'
  accentColor: "#FF6B00",
  bgColor: "#080808",
  videoUrl: null,
  dots: [
    { id: 1, label: "Auto-Lace", x: 58, y: 52, color: "#FFFFFF", labelColor: "#FFFFFF", size: 14 },
    { id: 2, label: "LED Strip", x: 22, y: 38, color: "#00CFFF", labelColor: "#FFFFFF", size: 14 },
    { id: 3, label: "Upper Shell", x: 44, y: 22, color: "#FFFFFF", labelColor: "#FFFFFF", size: 14 },
    { id: 4, label: "Air Sole", x: 72, y: 72, color: "#FFFFFF", labelColor: "#FFFFFF", size: 14 },
  ],
};

const FORMAT_RATIO = {
  square: "1 / 1",
  portrait: "4 / 5",
  wide: "16 / 9",
};

function useIsMobile() {
  const [isMobile, setIsMobile] = useState(false);
  useEffect(() => {
    const mql = window.matchMedia("(max-width: 767px)");
    const update = () => setIsMobile(mql.matches);
    update();
    mql.addEventListener("change", update);
    return () => mql.removeEventListener("change", update);
  }, []);
  return isMobile;
}

export default function NikeAirMagShowcase({ configOverride = null, interactive = true }) {
  const [config, setConfig] = useState(configOverride ?? DEFAULT_CONFIG);
  const [parallax, setParallax] = useState({ x: 0, y: 0 });
  const [videoFailed, setVideoFailed] = useState(false);
  const stageRef = useRef(null);
  const isMobile = useIsMobile();

  // Sync external config (used by admin preview)
  useEffect(() => {
    if (configOverride) setConfig(configOverride);
  }, [configOverride]);

  // Load from site_settings if no override
  useEffect(() => {
    if (configOverride) return;
    let mounted = true;
    const merge = (val) => ({ ...DEFAULT_CONFIG, ...(val || {}), dots: val?.dots?.length ? val.dots : DEFAULT_CONFIG.dots });
    const load = async () => {
      const [{ data: anatomyRow }, { data: videoRow }] = await Promise.all([
        supabase.from("site_settings").select("value").eq("key", "anatomy_showcase").maybeSingle(),
        supabase.from("site_settings").select("value").eq("key", "nike_air_mag_video").maybeSingle(),
      ]);
      const merged = merge(anatomyRow?.value);
      if (!merged.videoUrl && videoRow?.value?.url) merged.videoUrl = videoRow.value.url;
      if (mounted) {
        setConfig(merged);
        setVideoFailed(false);
      }
    };
    load();
    const channel = supabase
      .channel("anatomy-showcase")
      .on(
        "postgres_changes",
        { event: "*", schema: "public", table: "site_settings", filter: "key=eq.anatomy_showcase" },
        (payload) => {
          const merged = merge(payload.new?.value);
          setConfig((c) => ({ ...merged, videoUrl: merged.videoUrl ?? c.videoUrl }));
          setVideoFailed(false);
        }
      )
      .on(
        "postgres_changes",
        { event: "*", schema: "public", table: "site_settings", filter: "key=eq.nike_air_mag_video" },
        (payload) => {
          const url = payload.new?.value?.url;
          if (url) {
            setConfig((c) => ({ ...c, videoUrl: c.videoUrl || url }));
            setVideoFailed(false);
          }
        }
      )
      .subscribe();
    return () => {
      mounted = false;
      supabase.removeChannel(channel);
    };
  }, [configOverride]);

  const handleMouseMove = useCallback((e) => {
    if (isMobile || !interactive) return;
    const rect = stageRef.current?.getBoundingClientRect();
    if (!rect) return;
    const mx = e.clientX - rect.left;
    const my = e.clientY - rect.top;
    setParallax({
      x: ((mx - rect.width / 2) / rect.width) * 16,
      y: ((my - rect.height / 2) / rect.height) * 12,
    });
  }, [isMobile, interactive]);

  const handleMouseLeave = useCallback(() => setParallax({ x: 0, y: 0 }), []);

  const videoSrc = config.videoUrl || DEFAULT_VIDEO_SRC;
  const ratio = FORMAT_RATIO[config.videoFormat] || FORMAT_RATIO.wide;

  return (
    <div
      ref={stageRef}
      onMouseMove={handleMouseMove}
      onMouseLeave={handleMouseLeave}
      style={{
        position: "relative",
        width: "100%",
        aspectRatio: ratio,
        maxHeight: isMobile ? 480 : 620,
        background: config.bgColor || "#080808",
        overflow: "hidden",
        borderRadius: 16,
        fontFamily: "'SF Pro Display', system-ui, sans-serif",
      }}
    >
      <div style={{
        position: "absolute", top: 0, left: 0, right: 0,
        padding: "20px 24px", display: "flex",
        alignItems: "center", justifyContent: "space-between", zIndex: 20,
      }}>
        <span style={{ fontSize: 11, letterSpacing: "0.25em", color: "rgba(255,255,255,0.55)", textTransform: "uppercase" }}>
          {config.title}
        </span>
        <span style={{
          fontSize: 9, letterSpacing: "0.15em",
          padding: "4px 12px",
          border: `0.5px solid ${config.accentColor}55`,
          color: config.accentColor,
          borderRadius: 20,
          textTransform: "uppercase",
        }}>
          {config.tag}
        </span>
      </div>

      <div
        style={{
          position: "absolute", inset: 0,
          display: "flex", alignItems: "center", justifyContent: "center",
          transform: isMobile || !interactive ? "none" : `translate(${parallax.x}px, ${parallax.y}px)`,
          transition: "transform 0.08s linear",
          willChange: "transform",
          background: videoFailed
            ? "radial-gradient(circle at 50% 50%, #1a1a1f 0%, #050507 70%)"
            : "transparent",
        }}
      >
        {!videoFailed && videoSrc && (
          <video
            key={videoSrc}
            src={videoSrc}
            autoPlay loop muted playsInline preload="metadata"
            onError={() => setVideoFailed(true)}
            style={{ width: "100%", height: "100%", objectFit: "contain", position: "absolute", inset: 0 }}
          />
        )}
        {videoFailed && (
          <span style={{ color: "rgba(255,255,255,0.3)", fontSize: 12, letterSpacing: "0.2em", textTransform: "uppercase" }}>
            Sem vídeo carregado
          </span>
        )}

        {config.dots?.map((d) => (
          <DotMarker key={d.id} dot={d} accent={config.accentColor} isMobile={isMobile} />
        ))}
      </div>

      <p style={{
        position: "absolute", bottom: 20, left: 24,
        fontSize: 10, letterSpacing: "0.1em",
        color: "rgba(255,255,255,0.35)", margin: 0,
      }}>
        {config.footer}
      </p>

      <style>{`
        @keyframes ringPulse {
          0%{opacity:0.8;transform:scale(1)}
          100%{opacity:0;transform:scale(1.8)}
        }
      `}</style>
    </div>
  );
}

function DotMarker({ dot, accent, isMobile }) {
  const [hovered, setHovered] = useState(false);
  const size = dot.size || 14;
  return (
    <div
      onMouseEnter={() => setHovered(true)}
      onMouseLeave={() => setHovered(false)}
      style={{
        position: "absolute",
        left: `${dot.x}%`, top: `${dot.y}%`,
        transform: "translate(-50%,-50%)",
        zIndex: 30,
        display: "flex", alignItems: "center", gap: 10,
        cursor: "pointer",
      }}
    >
      <div style={{ position: "relative", width: size, height: size, flexShrink: 0 }}>
        <div style={{
          position: "absolute", inset: -6,
          border: `1px solid ${dot.color}55`,
          borderRadius: "50%",
          animation: "ringPulse 2s ease-out infinite",
          animationDelay: `${(dot.id % 5) * 0.4}s`,
        }} />
        <div style={{
          width: "100%", height: "100%",
          border: `1.5px solid ${hovered ? accent : dot.color}`,
          borderRadius: "50%",
          background: hovered ? `${accent}22` : "transparent",
          display: "flex", alignItems: "center", justifyContent: "center",
          transition: "all 0.2s",
          transform: hovered ? "scale(1.15)" : "scale(1)",
        }}>
          <div style={{ width: size * 0.35, height: size * 0.35, background: dot.color, borderRadius: "50%" }} />
        </div>
      </div>
      <span style={{
        fontSize: isMobile ? 12 : 11,
        letterSpacing: "0.07em",
        color: dot.labelColor || "#FFFFFF",
        opacity: hovered ? 1 : 0.7,
        whiteSpace: "nowrap",
        pointerEvents: "none",
        transition: "opacity 0.2s",
        textShadow: "0 1px 4px rgba(0,0,0,0.6)",
      }}>
        {dot.label}
      </span>
    </div>
  );
}
