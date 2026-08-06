import { useState, type FormEvent } from "react";
import { Link, useNavigate } from "@tanstack/react-router";
import { motion } from "framer-motion";
import { Search } from "lucide-react";
import { NotificationBell } from "@/components/NotificationBell";
import afilishopDark from "@/assets/afilishop-dark.png.asset.json";

export type FeedTab = "para-voce" | "seguindo" | "produtos" | "lives" | "promocoes";

export const FEED_TABS: { id: FeedTab; label: string }[] = [
  { id: "para-voce", label: "Para você" },
  { id: "seguindo", label: "Seguindo" },
  { id: "produtos", label: "Produtos" },
  { id: "lives", label: "Lives" },
  { id: "promocoes", label: "Promoções" },
];

/**
 * Barra superior do feed de vídeos: logo, busca, notificações e categorias
 * horizontais com sublinhado laranja animado (Framer Motion).
 */
export function VideoTopBar({
  tab,
  onTab,
}: {
  tab: FeedTab;
  onTab: (t: FeedTab) => void;
}) {
  const navigate = useNavigate();
  const [q, setQ] = useState("");

  const onSearch = (e: FormEvent) => {
    e.preventDefault();
    if (q.trim()) navigate({ to: "/busca", search: { q: q.trim() } });
  };

  return (
    <div className="pointer-events-auto absolute inset-x-0 top-0 z-50 bg-gradient-to-b from-black/85 via-black/45 to-transparent pt-[env(safe-area-inset-top)]">
      <div className="flex items-center gap-2 px-3 pt-2">
        <Link to="/" aria-label="Início" className="shrink-0">
          <img src={afilishopDark.url} alt="AfiliShop" className="h-7 w-auto object-contain" />
        </Link>

        <form onSubmit={onSearch} className="relative min-w-0 flex-1">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-white/60" />
          <input
            value={q}
            onChange={(e) => setQ(e.target.value)}
            placeholder="Buscar produtos, vídeos ou criadores"
            className="h-9 w-full rounded-full border border-white/15 bg-white/10 pl-9 pr-3 text-xs text-white placeholder:text-white/55 backdrop-blur-md focus:outline-none focus:ring-1 focus:ring-primary/60"
          />
        </form>

        <div className="shrink-0 text-white [&_svg]:text-white">
          <NotificationBell />
        </div>
      </div>

      <div className="mt-1 flex gap-1 overflow-x-auto px-2 pb-2 scrollbar-hide">
        {FEED_TABS.map((t) => {
          const active = t.id === tab;
          return (
            <button
              key={t.id}
              type="button"
              onClick={() => onTab(t.id)}
              className={`relative shrink-0 px-3 py-1.5 text-sm transition-colors ${
                active ? "font-black text-white" : "font-medium text-white/60"
              }`}
            >
              {t.label}
              {active && (
                <motion.span
                  layoutId="feed-tab-underline"
                  transition={{ type: "spring", stiffness: 480, damping: 34 }}
                  className="absolute inset-x-2 -bottom-0.5 h-[3px] rounded-full bg-primary"
                />
              )}
            </button>
          );
        })}
      </div>
    </div>
  );
}
