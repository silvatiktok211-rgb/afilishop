import { useEffect, useState, useRef } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { supabase } from "@/integrations/supabase/client";
import { Volume2, VolumeX } from "lucide-react";

type Banner = {
  id: string;
  type: string;
  media_url: string;
  title: string | null;
  subtitle: string | null;
  link_url: string | null;
};

export function HomeCarousel({ initialBanners }: { initialBanners?: Banner[] }) {
  const [banners, setBanners] = useState<Banner[] | null>(initialBanners || null);
  const [idx, setIdx] = useState(0);
  const [isMuted, setIsMuted] = useState(true);
  const timerRef = useRef<NodeJS.Timeout | null>(null);

  useEffect(() => {
    if (initialBanners) return;
    
    let isMounted = true;
    (async () => {
      try {
        const { data, error } = await supabase
          .from("banners")
          .select("id,type,media_url,title,subtitle,link_url")
          .order("sort_order", { ascending: true });
        
        if (error) {
          console.error("HomeCarousel: Error fetching banners:", error);
          if (isMounted) setBanners([]);
          return;
        }
        
        if (isMounted) {
          setBanners(data ?? []);
        }
      } catch (err) {
        console.error("HomeCarousel: Exception fetching banners:", err);
        if (isMounted) setBanners([]);
      }
    })();
    return () => { isMounted = false; };
  }, [initialBanners]);

  const goToNext = () => {
    if (!banners) return;
    setIdx((i) => (i + 1) % banners.length);
  };

  useEffect(() => {
    if (!banners || banners.length < 2) return;
    
    const currentBanner = banners[idx];
    
    if (timerRef.current) clearInterval(timerRef.current);

    if (currentBanner.type === "video") {
      return;
    }

    timerRef.current = setInterval(goToNext, 6000);
    
    return () => {
      if (timerRef.current) clearInterval(timerRef.current);
    };
  }, [banners, idx]);

  if (banners === null) {
    return <div className="mb-5 aspect-[16/7] w-full animate-pulse rounded-3xl bg-muted" />;
  }

  if (banners.length === 0) {
    return (
      <section className="mb-5 overflow-hidden rounded-3xl bg-gradient-to-br from-primary to-[oklch(0.74_0.18_50)] p-6 text-primary-foreground">
        <p className="text-xs font-semibold uppercase tracking-wider opacity-90">Curadoria</p>
        <h1 className="mt-1 text-2xl font-display font-bold leading-tight sm:text-3xl">
          As melhores ofertas, num só lugar.
        </h1>
        <p className="mt-2 max-w-md text-sm opacity-90">
          Produtos selecionados com link direto para a loja. Compre com tranquilidade.
        </p>
      </section>
    );
  }

  const current = banners[idx];

  const goTo = (i: number) => {
    if (!banners || banners.length === 0) return;
    const next = ((i % banners.length) + banners.length) % banners.length;
    setIdx(next);
  };

  const inner = (
    <AnimatePresence mode="wait">
      <motion.div
        key={current.id}
        initial={{ opacity: 0 }}
        animate={{ opacity: 1 }}
        exit={{ opacity: 0 }}
        transition={{ duration: 0.6, ease: "easeInOut" }}
        drag="x"
        dragConstraints={{ left: 0, right: 0 }}
        dragElastic={0.2}
        onDragEnd={(_, info) => {
          if (info.offset.x < -60) goTo(idx + 1);
          else if (info.offset.x > 60) goTo(idx - 1);
        }}
        className="absolute inset-0 cursor-grab active:cursor-grabbing will-change-transform"
      >
        {current.type === "video" ? (
          <video 
            src={current.media_url} 
            autoPlay 
            muted={isMuted}
            onEnded={goToNext}
            playsInline 
            loop
            preload="metadata"
            className="h-full w-full object-cover" 
            style={{ transform: 'translateZ(0)' }}
          />
        ) : (
          <img src={current.media_url} alt={current.title ?? ""} loading="eager" draggable={false} className="h-full w-full object-cover" />
        )}
        {(current.title || current.subtitle) && (
          <div className="absolute inset-0 flex flex-col justify-end bg-gradient-to-t from-black/70 via-black/20 to-transparent p-5 text-white pointer-events-none">
            {current.title && <h2 className="text-xl font-display font-bold leading-tight sm:text-2xl">{current.title}</h2>}
            {current.subtitle && <p className="mt-1 text-sm opacity-90">{current.subtitle}</p>}
          </div>
        )}
        {current.type === "video" && (
          <button
            onClick={(e) => {
              e.preventDefault();
              e.stopPropagation();
              setIsMuted(!isMuted);
            }}
            className="absolute top-4 right-4 z-20 flex h-9 w-9 items-center justify-center rounded-full bg-black/30 text-white backdrop-blur-md transition-colors hover:bg-black/50"
          >
            {isMuted ? <VolumeX className="h-4.5 w-4.5" /> : <Volume2 className="h-4.5 w-4.5" />}
          </button>
        )}
      </motion.div>
    </AnimatePresence>
  );

  return (
    <section className="mb-5">
      <div className="relative aspect-[16/7] w-full overflow-hidden rounded-3xl bg-muted shadow-sm">
        {current.link_url ? (
          <a href={current.link_url} target="_blank" rel="noopener noreferrer" className="block h-full w-full">
            {inner}
          </a>
        ) : (
          inner
        )}
        {banners.length > 1 && (
          <div className="absolute bottom-3 left-1/2 z-10 flex -translate-x-1/2 gap-1.5">
            {banners.map((_, i) => (
              <button
                key={i}
                onClick={() => setIdx(i)}
                aria-label={`Slide ${i + 1}`}
                className={`h-1.5 rounded-full transition-all duration-300 ${i === idx ? "w-6 bg-white" : "w-1.5 bg-white/60"}`}
              />
            ))}
          </div>
        )}
      </div>
    </section>
  );
}
