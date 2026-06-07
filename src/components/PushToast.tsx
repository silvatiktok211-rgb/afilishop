import { toast } from "sonner";
import { BellRing, X, ExternalLink } from "lucide-react";

type PushToastData = {
  title: string;
  body?: string;
  image?: string;
  url?: string;
};

function PushToastCard({ id, title, body, image, url }: PushToastData & { id: string | number }) {
  const dismiss = () => toast.dismiss(id);
  const open = () => {
    if (url) window.location.href = url;
    dismiss();
  };

  return (
    <div
      className="pointer-events-auto w-[360px] max-w-[calc(100vw-2rem)] overflow-hidden rounded-2xl border border-white/10 bg-card shadow-[0_20px_60px_-15px_rgba(243,115,53,0.45)]"
      role="alert"
    >
      {/* Gradient accent strip */}
      <div className="h-1 w-full bg-gradient-to-r from-[#F37335] via-[#FF5E3A] to-[#FDC830]" />

      <div className="flex items-start gap-3 p-3.5">
        {/* Logo */}
        <div className="relative shrink-0">
          <div className="absolute inset-0 rounded-xl bg-gradient-to-br from-[#F37335] to-[#FF5E3A] opacity-30 blur-md" />
          <div className="relative flex h-11 w-11 items-center justify-center overflow-hidden rounded-xl bg-gradient-to-br from-[#F37335] to-[#FF5E3A] ring-2 ring-white/10">
            <img
              src="/icons/icon-192x192.png"
              alt="Afilishop"
              className="h-full w-full object-cover"
              onError={(e) => {
                (e.currentTarget as HTMLImageElement).style.display = "none";
              }}
            />
            <BellRing className="absolute h-5 w-5 text-white opacity-0" />
          </div>
        </div>

        {/* Content */}
        <button
          onClick={open}
          className="flex-1 cursor-pointer text-left"
        >
          <div className="flex items-center gap-1.5">
            <span className="text-[11px] font-bold uppercase tracking-wider text-[#F37335]">
              Afilishop
            </span>
            <span className="text-[10px] text-muted-foreground">• agora</span>
          </div>
          <p className="mt-0.5 line-clamp-1 text-sm font-bold text-foreground">
            {title}
          </p>
          {body && (
            <p className="mt-0.5 line-clamp-2 text-xs leading-snug text-muted-foreground">
              {body}
            </p>
          )}
          {url && url !== "/" && (
            <span className="mt-1.5 inline-flex items-center gap-1 text-[10px] font-semibold text-[#F37335]">
              Abrir <ExternalLink className="h-2.5 w-2.5" />
            </span>
          )}
        </button>

        {/* Optional image preview */}
        {image && (
          <button onClick={open} className="shrink-0">
            <img
              src={image}
              alt=""
              className="h-12 w-12 rounded-lg object-cover ring-1 ring-border"
            />
          </button>
        )}

        {/* Close */}
        <button
          onClick={dismiss}
          aria-label="Fechar"
          className="-mr-1 -mt-1 flex h-7 w-7 shrink-0 items-center justify-center rounded-full text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
        >
          <X className="h-3.5 w-3.5" />
        </button>
      </div>
    </div>
  );
}

export function showPushToast(data: PushToastData) {
  toast.custom(
    (id) => <PushToastCard id={id} {...data} />,
    { duration: 7000 },
  );
}
