import { useEffect, useRef, useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { Link } from "@tanstack/react-router";
import { Crown, Volume2, VolumeX } from "lucide-react";
import { Button } from "@/components/ui/button";

type Banner = {
  id: string;
  type: string;
  media_url: string;
  title: string | null;
  subtitle: string | null;
  link_url: string | null;
};

const DEFAULT_SLIDES: Banner[] = [
  {
    id: "d1",
    type: "none",
    media_url: "",
    title: "Afiliados Premium",
    subtitle: "Descubra os melhores produtos publicados pelos nossos criadores verificados.",
    link_url: "/dashboard-vip",
  },
  {
    id: "d2",
    type: "none",
    media_url: "",
    title: "Ofertas exclusivas",
    subtitle: "Cupons, frete grátis e descontos selecionados por afiliados VIP.",
    link_url: "/busca",
  },
  {
    id: "d3",
    type: "none",
    media_url: "",
    title: "Torne-se VIP",
    subtitle: "Publique seus links, ganhe destaque e aumente sua comissão.",
    link_url: "/planos",
  },
];

export function PremiumHeroCarousel({ banners }: { banners?: Banner[] }) {
  const slides = banners && banners.length > 0 ? banners : DEFAULT_SLIDES;
  const [idx, setIdx] = useState(0);
  const [muted, setMuted] = useState(true);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);

  useEffect(() => {
    if (idx > slides.length - 1) setIdx(0);
  }, [slides.length, idx]);

  const slide = slides[Math.min(idx, slides.length - 1)];
  const isVideo = slide.type === "video" && !!slide.media_url;
  const hasMedia = !!slide.media_url;

  const next = () => setIdx((i) => (i + 1) % slides.length);

  useEffect(() => {
    if (slides.length <= 1) return;
    if (isVideo) return; // vídeo avança ao terminar
    if (timer.current) clearTimeout(timer.current);
    timer.current = setTimeout(next, 5500);
    return () => { if (timer.current) clearTimeout(timer.current); };
  }, [idx, slides.length, isVideo]);

  const href = slide.link_url || "/dashboard-vip";
  const isExternal = /^https?:\/\//.test(href);

  const content = (
    <>
      {hasMedia ? (
        isVideo ? (
          <video
            key={slide.id}
            src={slide.media_url}
            autoPlay
            muted={muted}
            playsInline
            onEnded={next}
            preload="metadata"
            className="absolute inset-0 h-full w-full object-cover"
          />
        ) : (
          <img
            src={slide.media_url}
            alt={slide.title ?? "Destaque"}
            loading={idx === 0 ? "eager" : "lazy"}
            decoding="async"
            fetchPriority={idx === 0 ? "high" : "auto"}
            draggable={false}
            className="absolute inset-0 h-full w-full object-cover"
          />
        )
      ) : (
        <>
          <div className="absolute inset-0 bg-gradient-to-br from-[#FF7A1A] via-[#FF6A00] to-[#FF9A3D]" />
          <div className="absolute inset-0 opacity-15 [background-image:radial-gradient(circle_at_1px_1px,white_1px,transparent_0)] [background-size:18px_18px]" />
        </>
      )}

      {(slide.title || slide.subtitle) && (
        <div className="absolute inset-0 flex flex-col justify-end bg-gradient-to-t from-black/75 via-black/25 to-transparent p-5 sm:p-6">
          <div className="inline-flex w-fit items-center gap-1.5 rounded-full bg-white/15 px-2.5 py-1 text-[10px] font-bold uppercase tracking-wider text-white backdrop-blur">
            <Crown className="h-3 w-3 text-yellow-300" fill="currentColor" />
            Vitrine dos Afiliados
          </div>
          {slide.title && (
            <h2 className="mt-2 max-w-[80%] font-display text-[24px] font-black leading-[1.05] text-white sm:text-4xl">
              {slide.title}
            </h2>
          )}
          {slide.subtitle && (
            <p className="mt-1.5 max-w-[85%] text-[13px] leading-snug text-white/90 line-clamp-2 sm:text-sm">
              {slide.subtitle}
            </p>
          )}
          <Button className="mt-3 h-9 w-fit gap-1.5 rounded-full bg-white px-4 font-bold text-primary hover:bg-white/90">
            <Crown className="h-4 w-4" /> Ver mais
          </Button>
        </div>
      )}
    </>
  );

  return (
    <div className="relative min-h-[220px] overflow-hidden rounded-[24px] bg-muted shadow-lg shadow-orange-500/20 sm:min-h-[240px]">
      <AnimatePresence mode="wait">
        <motion.div
          key={slide.id}
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: 0.45, ease: "easeOut" }}
          className="absolute inset-0"
        >
          {isExternal ? (
            <a href={href} target="_blank" rel="noopener noreferrer" className="block h-full w-full">
              {content}
            </a>
          ) : (
            <Link to={href} className="block h-full w-full">
              {content}
            </Link>
          )}
        </motion.div>
      </AnimatePresence>

      {/* espaçador para manter altura */}
      <div className="pointer-events-none min-h-[220px] w-full sm:min-h-[240px]" />

      {isVideo && (
        <button
          type="button"
          onClick={(e) => { e.preventDefault(); e.stopPropagation(); setMuted((m) => !m); }}
          aria-label={muted ? "Ativar som" : "Desativar som"}
          className="absolute right-3 top-3 z-20 grid h-9 w-9 place-items-center rounded-full bg-black/35 text-white backdrop-blur transition-colors hover:bg-black/55"
        >
          {muted ? <VolumeX className="h-4 w-4" /> : <Volume2 className="h-4 w-4" />}
        </button>
      )}

      {slides.length > 1 && (
        <div className="absolute bottom-3 left-1/2 z-20 flex -translate-x-1/2 gap-1.5">
          {slides.map((_, i) => (
            <button
              key={i}
              onClick={() => setIdx(i)}
              aria-label={`Ir para slide ${i + 1}`}
              className={`h-1.5 rounded-full transition-all ${i === idx ? "w-6 bg-white" : "w-1.5 bg-white/50"}`}
            />
          ))}
        </div>
      )}
    </div>
  );
}

