import { useEffect, useRef, useState } from "react";
import { ImageIcon, Maximize2 } from "lucide-react";
import { ProductGalleryDialog, type GalleryMedia } from "@/components/ProductGalleryDialog";

/**
 * Galeria estilo TikTok/Instagram: deslizar entre fotos e vídeos, indicador
 * de posição (1/8), miniaturas e zoom em tela cheia.
 */
export function ProductMediaCarousel({ media, title }: { media: string[]; title: string }) {
  const [index, setIndex] = useState(0);
  const [open, setOpen] = useState(false);
  const trackRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    setIndex(0);
  }, [media.length]);

  const onScroll = () => {
    const el = trackRef.current;
    if (!el) return;
    const i = Math.round(el.scrollLeft / Math.max(el.clientWidth, 1));
    setIndex(Math.min(Math.max(i, 0), Math.max(media.length - 1, 0)));
  };

  const goTo = (i: number) => {
    const el = trackRef.current;
    if (!el) return;
    el.scrollTo({ left: i * el.clientWidth, behavior: "smooth" });
    setIndex(i);
  };

  const isVideo = (src: string) => /\.(mp4|webm|mov)(\?|$)/i.test(src);

  if (media.length === 0) {
    return (
      <div className="flex aspect-square items-center justify-center rounded-3xl border border-border bg-card">
        <ImageIcon className="h-16 w-16 text-muted-foreground" />
      </div>
    );
  }

  return (
    <div className="flex flex-col gap-3">
      <div className="relative overflow-hidden rounded-3xl border border-border bg-white">
        <div
          ref={trackRef}
          onScroll={onScroll}
          className="flex snap-x snap-mandatory overflow-x-auto scrollbar-hide"
          style={{ scrollBehavior: "smooth" }}
        >
          {media.map((src, i) => (
            <div key={`${src}-${i}`} className="aspect-square w-full shrink-0 snap-center">
              {isVideo(src) ? (
                <video src={src} controls playsInline className="h-full w-full object-contain" />
              ) : (
                <img
                  src={src}
                  alt={`${title} — mídia ${i + 1}`}
                  loading={i === 0 ? "eager" : "lazy"}
                  decoding="async"
                  onClick={() => setOpen(true)}
                  className="h-full w-full cursor-zoom-in object-contain p-4"
                />
              )}
            </div>
          ))}
        </div>

        <span className="pointer-events-none absolute right-3 top-3 rounded-full bg-black/70 px-2.5 py-1 text-[11px] font-bold text-white">
          {index + 1}/{media.length}
        </span>

        <button
          type="button"
          onClick={() => setOpen(true)}
          className="absolute bottom-3 right-3 flex items-center gap-1 rounded-full bg-black/70 px-2.5 py-1 text-[11px] font-semibold text-white"
        >
          <Maximize2 className="h-3 w-3" /> Ampliar
        </button>

        {media.length > 1 && (
          <div className="pointer-events-none absolute bottom-3 left-1/2 flex -translate-x-1/2 gap-1.5">
            {media.slice(0, 8).map((_, i) => (
              <span
                key={i}
                className={`h-1.5 rounded-full transition-all ${i === index ? "w-4 bg-primary" : "w-1.5 bg-black/25"}`}
              />
            ))}
          </div>
        )}
      </div>

      {media.length > 1 && (
        <div className="flex gap-2 overflow-x-auto pb-1 scrollbar-hide">
          {media.map((src, i) => (
            <button
              key={`thumb-${i}`}
              onClick={() => goTo(i)}
              className={`h-16 w-16 shrink-0 overflow-hidden rounded-xl border-2 transition-all ${
                i === index ? "border-primary" : "border-transparent bg-muted/50"
              }`}
              aria-label={`Ir para mídia ${i + 1}`}
            >
              {isVideo(src) ? (
                <video src={src} muted className="h-full w-full object-cover" />
              ) : (
                <img src={src} alt="" loading="lazy" className="h-full w-full object-cover" />
              )}
            </button>
          ))}
        </div>
      )}

      <ProductGalleryDialog
        open={open}
        onOpenChange={setOpen}
        startIndex={index}
        media={media.map<GalleryMedia>((src) => ({ type: isVideo(src) ? "video" : "image", src }))}
      />
    </div>
  );
}
