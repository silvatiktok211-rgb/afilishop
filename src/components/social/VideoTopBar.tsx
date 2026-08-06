import { motion } from "framer-motion";

export type FeedTab = "para-voce" | "seguindo" | "produtos" | "lives" | "promocoes";

export const FEED_TABS: { id: FeedTab; label: string }[] = [
  { id: "para-voce", label: "Para você" },
  { id: "seguindo", label: "Seguindo" },
  { id: "produtos", label: "Produtos" },
  { id: "lives", label: "Lives" },
  { id: "promocoes", label: "Promoções" },
];

/**
 * Navegação de categorias do feed de vídeos, com sublinhado laranja animado.
 */
export function VideoTopBar({
  tab,
  onTab,
}: {
  tab: FeedTab;
  onTab: (t: FeedTab) => void;
}) {
  return (
    <div className="pointer-events-auto absolute inset-x-0 top-0 z-50 bg-gradient-to-b from-black/75 via-black/35 to-transparent pt-[env(safe-area-inset-top)]">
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
