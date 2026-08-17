import { useEffect, useRef, type ReactNode } from "react";
import { motion } from "framer-motion";
import { Link } from "@tanstack/react-router";
import { Radio, Search } from "lucide-react";

export type FeedTab =
  | "para-voce"
  | "seguindo"
  | "produtos"
  | "lives"
  | "promocoes"
  | "cupons";

export const FEED_TABS: { id: FeedTab; label: string }[] = [
  { id: "lives", label: "LIVE" },
  { id: "promocoes", label: "Achadinhos" },
  { id: "cupons", label: "Cupons" },
  { id: "seguindo", label: "Seguindo" },
  { id: "produtos", label: "Produtos" },
  { id: "para-voce", label: "Para você" },
];

/** Navegação enxuta do feed, inspirada no ritmo visual do TikTok. */
export function VideoTopBar({
  tab,
  onTab,
  rightSlot,
}: {
  tab: FeedTab;
  onTab: (t: FeedTab) => void;
  rightSlot?: ReactNode;
}) {
  const tabRefs = useRef<Partial<Record<FeedTab, HTMLButtonElement | null>>>({});

  useEffect(() => {
    tabRefs.current[tab]?.scrollIntoView({
      behavior: "smooth",
      block: "nearest",
      inline: "center",
    });
  }, [tab]);

  return (
    <div className="pointer-events-auto absolute inset-x-0 top-0 z-50 bg-black/95 pt-[env(safe-area-inset-top)] text-white">
      <div className="flex h-12 items-center">
        <div className="min-w-0 flex-1 overflow-x-auto scrollbar-hide">
          <div className="flex min-w-max items-center px-2">
            {FEED_TABS.map((item) => {
              const active = item.id === tab;
              return (
                <button
                  key={item.id}
                  ref={(element) => {
                    tabRefs.current[item.id] = element;
                  }}
                  type="button"
                  onClick={() => onTab(item.id)}
                  className={`relative flex h-12 shrink-0 items-center gap-1 px-2.5 text-sm transition-colors ${
                    active ? "font-black text-white" : "font-semibold text-white/55"
                  }`}
                >
                  {item.id === "lives" && <Radio className="h-4 w-4" strokeWidth={2.4} />}
                  {item.label}
                  {active && (
                    <motion.span
                      layoutId="feed-tab-underline"
                      transition={{ type: "spring", stiffness: 480, damping: 34 }}
                      className="absolute bottom-0 left-1/2 h-0.5 w-6 -translate-x-1/2 rounded-full bg-white"
                    />
                  )}
                </button>
              );
            })}
          </div>
        </div>

        <div className="flex h-full shrink-0 items-center bg-black pl-1 pr-2">
          <Link
            to="/busca"
            search={{ q: "" }}
            aria-label="Pesquisar"
            className="grid h-10 w-9 place-items-center text-white transition-opacity active:opacity-60"
          >
            <Search className="h-6 w-6" strokeWidth={2.2} />
          </Link>
          {rightSlot}
        </div>
      </div>
    </div>
  );
}
