import { useEffect, useState } from "react";
import { ChevronLeft, ChevronRight, X } from "lucide-react";
import { Dialog, DialogContent } from "@/components/ui/dialog";

export type GalleryMedia = { type: "image" | "video"; src: string };

export function ProductGalleryDialog({
  media,
  open,
  onOpenChange,
  startIndex = 0,
}: {
  media: GalleryMedia[];
  open: boolean;
  onOpenChange: (v: boolean) => void;
  startIndex?: number;
}) {
  const [index, setIndex] = useState(startIndex);

  useEffect(() => {
    if (open) setIndex(Math.min(startIndex, Math.max(media.length - 1, 0)));
  }, [open, startIndex, media.length]);

  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "ArrowRight") setIndex((i) => Math.min(i + 1, media.length - 1));
      if (e.key === "ArrowLeft") setIndex((i) => Math.max(i - 1, 0));
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [open, media.length]);

  if (!media.length) return null;
  const current = media[index];

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-3xl w-[95vw] p-0 rounded-3xl overflow-hidden border-none bg-black/95">
        <button
          onClick={() => onOpenChange(false)}
          aria-label="Fechar"
          className="absolute right-3 top-3 z-20 h-9 w-9 rounded-full bg-white/10 hover:bg-white/20 text-white flex items-center justify-center backdrop-blur"
        >
          <X className="h-4 w-4" />
        </button>

        <div className="relative flex items-center justify-center aspect-square sm:aspect-[4/3] bg-black">
          {current.type === "video" ? (
            <video
              key={current.src}
              src={current.src}
              controls
              autoPlay
              playsInline
              className="max-h-full max-w-full"
            />
          ) : (
            <img
              key={current.src}
              src={current.src}
              alt=""
              className="max-h-full max-w-full object-contain"
            />
          )}

          {media.length > 1 && (
            <>
              <button
                onClick={() => setIndex((i) => Math.max(i - 1, 0))}
                disabled={index === 0}
                className="absolute left-2 top-1/2 -translate-y-1/2 h-10 w-10 rounded-full bg-white/10 hover:bg-white/20 text-white flex items-center justify-center backdrop-blur disabled:opacity-30"
              >
                <ChevronLeft className="h-5 w-5" />
              </button>
              <button
                onClick={() => setIndex((i) => Math.min(i + 1, media.length - 1))}
                disabled={index === media.length - 1}
                className="absolute right-2 top-1/2 -translate-y-1/2 h-10 w-10 rounded-full bg-white/10 hover:bg-white/20 text-white flex items-center justify-center backdrop-blur disabled:opacity-30"
              >
                <ChevronRight className="h-5 w-5" />
              </button>
              <div className="absolute bottom-3 left-1/2 -translate-x-1/2 px-3 py-1 rounded-full bg-black/60 text-white text-xs font-semibold">
                {index + 1} / {media.length}
              </div>
            </>
          )}
        </div>

        {media.length > 1 && (
          <div className="flex gap-2 overflow-x-auto p-3 bg-black/80">
            {media.map((m, i) => (
              <button
                key={i}
                onClick={() => setIndex(i)}
                className={`relative h-16 w-16 shrink-0 overflow-hidden rounded-lg border-2 transition-all ${
                  i === index ? "border-primary" : "border-transparent opacity-60 hover:opacity-100"
                }`}
              >
                {m.type === "video" ? (
                  <video src={m.src} className="h-full w-full object-cover" muted />
                ) : (
                  <img src={m.src} alt="" className="h-full w-full object-cover" />
                )}
                {m.type === "video" && (
                  <span className="absolute inset-0 flex items-center justify-center text-white text-xs font-bold bg-black/30">▶</span>
                )}
              </button>
            ))}
          </div>
        )}
      </DialogContent>
    </Dialog>
  );
}
