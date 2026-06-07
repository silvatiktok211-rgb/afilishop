import { toast } from "sonner";
import { X } from "lucide-react";

type PushToastData = {
  title: string;
  body?: string;
  image?: string;
  url?: string;
  icon?: string;
};

function PushToastCard({
  id,
  title,
  body,
  image,
  url,
  icon,
}: PushToastData & { id: string | number }) {
  const dismiss = () => toast.dismiss(id);
  const open = () => {
    if (url) window.location.href = url;
    dismiss();
  };

  const logoSrc = icon || "/icons/icon-192x192.png";

  return (
    <div
      role="alert"
      className="pointer-events-auto w-[360px] max-w-[calc(100vw-2rem)] overflow-hidden rounded-2xl bg-primary/15 backdrop-blur-xl ring-1 ring-primary/25 shadow-[0_20px_60px_-15px_hsl(var(--primary)/0.45)]"
    >
      {/* Header strip — Airbnb-style */}
      <div className="flex items-center justify-between gap-2 px-3.5 pt-3 pb-2">
        <div className="flex items-center gap-2 min-w-0">
          <div className="flex h-7 w-7 shrink-0 items-center justify-center overflow-hidden rounded-md bg-primary ring-1 ring-primary/40 shadow-sm">
            <img
              src={logoSrc}
              alt="Afilishop"
              className="h-full w-full object-cover"
              onError={(e) => {
                const t = e.currentTarget as HTMLImageElement;
                t.style.display = "none";
              }}
            />
          </div>
          <span className="truncate text-[12px] font-bold uppercase tracking-[0.12em] text-foreground/70">
            AFILISHOP
          </span>
        </div>
        <div className="flex items-center gap-1.5">
          <span className="text-[11px] font-medium text-foreground/60">agora</span>
          <button
            onClick={dismiss}
            aria-label="Fechar"
            className="flex h-6 w-6 items-center justify-center rounded-full text-foreground/50 transition-colors hover:bg-foreground/10 hover:text-foreground"
          >
            <X className="h-3 w-3" />
          </button>
        </div>
      </div>

      {/* Body — large, readable, Airbnb-style */}
      <button onClick={open} className="block w-full px-4 pb-4 text-left">
        <p className="text-[15px] font-bold leading-snug text-foreground">{title}</p>
        {body && (
          <p className="mt-1 text-[14px] leading-snug text-foreground/85 line-clamp-3">
            {body}
          </p>
        )}
        {image && (
          <img
            src={image}
            alt=""
            className="mt-2.5 h-28 w-full rounded-xl object-cover ring-1 ring-foreground/10"
          />
        )}
      </button>
    </div>
  );
}

export function showPushToast(data: PushToastData) {
  toast.custom((id) => <PushToastCard id={id} {...data} />, {
    duration: 7000,
  });
}
