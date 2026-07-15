import { useEffect, useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { Link } from "@tanstack/react-router";
import { Crown } from "lucide-react";
import { Button } from "@/components/ui/button";

type Banner = {
  id: string;
  type: string;
  media_url: string;
  title: string | null;
  subtitle: string | null;
  link_url: string | null;
};

const DEFAULT_SLIDES = [
  {
    title: "Afiliados Premium",
    subtitle: "Descubra os melhores produtos publicados pelos nossos criadores verificados.",
    cta: "Ver Produtos Premium",
    href: "/dashboard-vip",
  },
  {
    title: "Ofertas exclusivas",
    subtitle: "Cupons, frete grátis e descontos selecionados por afiliados VIP.",
    cta: "Explorar ofertas",
    href: "/busca",
  },
  {
    title: "Torne-se VIP",
    subtitle: "Publique seus links, ganhe destaque e aumente sua comissão.",
    cta: "Conhecer planos",
    href: "/planos",
  },
];

export function PremiumHeroCarousel({ banners }: { banners?: Banner[] }) {
  const hasBanners = !!banners && banners.length > 0;
  const slides = hasBanners
    ? banners!.map((b) => ({
        title: b.title || "Vitrine dos Afiliados",
        subtitle: b.subtitle || "Os melhores achados dos nossos criadores.",
        cta: "Ver mais",
        href: b.link_url || "/dashboard-vip",
        media_url: b.media_url,
        type: b.type,
      }))
    : DEFAULT_SLIDES;

  const [idx, setIdx] = useState(0);

  useEffect(() => {
    if (slides.length <= 1) return;
    const t = setInterval(() => setIdx((i) => (i + 1) % slides.length), 5500);
    return () => clearInterval(t);
  }, [slides.length]);

  const slide = slides[idx];
  const isExternal = /^https?:\/\//.test(slide.href);

  return (
    <div className="relative overflow-hidden rounded-[24px] shadow-lg shadow-orange-500/20 min-h-[220px] sm:min-h-[240px]">
      <div className="absolute inset-0 bg-gradient-to-br from-[#FF7A1A] via-[#FF6A00] to-[#FF9A3D]" />
      {/* dotted overlay */}
      <div className="absolute inset-0 opacity-15 [background-image:radial-gradient(circle_at_1px_1px,white_1px,transparent_0)] [background-size:18px_18px]" />

      <AnimatePresence mode="wait">
        <motion.div
          key={idx}
          initial={{ opacity: 0, x: 30 }}
          animate={{ opacity: 1, x: 0 }}
          exit={{ opacity: 0, x: -30 }}
          transition={{ duration: 0.45, ease: "easeOut" }}
          className="relative flex items-center gap-4 p-5 sm:p-6 min-h-[220px] sm:min-h-[240px]"
        >
          <div className="relative z-10 flex-1 text-white max-w-[65%]">
            <div className="inline-flex items-center gap-1.5 rounded-full bg-white/15 backdrop-blur px-2.5 py-1 text-[10px] font-bold uppercase tracking-wider">
              <Crown className="h-3 w-3 text-yellow-300" fill="currentColor" />
              Vitrine dos
            </div>
            <h2 className="mt-2 font-display font-black leading-[1.05] text-[26px] sm:text-4xl">
              {slide.title.split(" ").slice(0, -1).join(" ")}{" "}
              <span className="text-yellow-300">{slide.title.split(" ").slice(-1)}</span>
            </h2>
            <p className="mt-2 text-[13px] sm:text-sm text-white/90 leading-snug line-clamp-3">
              {slide.subtitle}
            </p>
            {isExternal ? (
              <a href={slide.href} target="_blank" rel="noopener noreferrer">
                <Button className="mt-3 rounded-full bg-white text-primary hover:bg-white/90 font-bold gap-1.5 h-9 px-4">
                  <Crown className="h-4 w-4" /> {slide.cta}
                </Button>
              </a>
            ) : (
              <Link to={slide.href}>
                <Button className="mt-3 rounded-full bg-white text-primary hover:bg-white/90 font-bold gap-1.5 h-9 px-4">
                  <Crown className="h-4 w-4" /> {slide.cta}
                </Button>
              </Link>
            )}
          </div>

          {/* right visual */}
          <div className="relative z-0 hidden sm:block flex-shrink-0 w-40 h-40">
            {"media_url" in slide && slide.media_url ? (
              (slide as any).type === "video" ? (
                <video src={(slide as any).media_url} autoPlay muted loop playsInline className="h-full w-full object-cover rounded-2xl" />
              ) : (
                <img src={(slide as any).media_url} alt="" className="h-full w-full object-cover rounded-2xl" />
              )
            ) : (
              <div className="relative h-full w-full">
                <div className="absolute right-2 top-2 h-24 w-24 rounded-full bg-yellow-300/40 blur-2xl" />
                <div className="absolute right-4 bottom-2 grid h-28 w-20 place-items-center rounded-2xl bg-black/80 text-yellow-300 shadow-xl rotate-6">
                  <Crown className="h-10 w-10" fill="currentColor" />
                </div>
              </div>
            )}
          </div>
        </motion.div>
      </AnimatePresence>

      {/* indicators */}
      <div className="absolute bottom-3 left-1/2 -translate-x-1/2 flex gap-1.5 z-20">
        {slides.map((_, i) => (
          <button
            key={i}
            onClick={() => setIdx(i)}
            aria-label={`Ir para slide ${i + 1}`}
            className={`h-1.5 rounded-full transition-all ${i === idx ? "w-6 bg-white" : "w-1.5 bg-white/50"}`}
          />
        ))}
      </div>
    </div>
  );
}
