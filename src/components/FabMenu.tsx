import { useState } from "react";
import { Link } from "@tanstack/react-router";
import { motion, AnimatePresence } from "framer-motion";
import { Plus, X, Video, Radio, MessageCircle, Settings, Headphones } from "lucide-react";

const ITEMS = [
  { to: "/postar", label: "Postar vídeo", Icon: Video },
  { to: "/lives", label: "Iniciar live", Icon: Radio },
  { to: "/mensagens", label: "Chat", Icon: MessageCircle },
  { to: "/conta/configuracoes", label: "Configurações", Icon: Settings },
  { to: "/conta", label: "Suporte", Icon: Headphones },
];

export function FabMenu() {
  const [open, setOpen] = useState(false);

  return (
    <>
      <AnimatePresence>
        {open && (
          <motion.button
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={() => setOpen(false)}
            className="fixed inset-0 z-40 bg-black/40 backdrop-blur-md md:hidden"
            aria-label="Fechar menu"
          />
        )}
      </AnimatePresence>

      <div className="fixed bottom-24 right-5 z-50 flex flex-col items-end gap-3 md:bottom-10 md:right-10">
        <AnimatePresence>
          {open &&
            ITEMS.map((item, i) => (
              <motion.div
                key={item.to + item.label}
                initial={{ opacity: 0, x: 20, scale: 0.7 }}
                animate={{ opacity: 1, x: 0, scale: 1 }}
                exit={{ opacity: 0, x: 20, scale: 0.7 }}
                transition={{ delay: i * 0.04, type: "spring", stiffness: 360, damping: 22 }}
                className="flex items-center gap-3"
              >
                <span className="rounded-full bg-white/95 px-3 py-1 text-sm font-semibold text-zinc-800 shadow-md backdrop-blur">
                  {item.label}
                </span>
                <Link
                  to={item.to}
                  onClick={() => setOpen(false)}
                  className="flex h-12 w-12 items-center justify-center rounded-full bg-white text-primary shadow-xl shadow-black/20 ring-1 ring-zinc-200 transition-transform active:scale-90"
                >
                  <item.Icon className="h-5 w-5" />
                </Link>
              </motion.div>
            ))}
        </AnimatePresence>

        <motion.button
          onClick={() => setOpen((v) => !v)}
          aria-label={open ? "Fechar menu" : "Abrir menu"}
          whileTap={{ scale: 0.9 }}
          animate={{ rotate: open ? 135 : 0 }}
          transition={{ type: "spring", stiffness: 360, damping: 18 }}
          className="flex h-14 w-14 items-center justify-center rounded-full bg-primary text-white shadow-xl shadow-primary/40 ring-4 ring-white"
        >
          {open ? <X className="h-7 w-7" /> : <Plus className="h-7 w-7" />}
        </motion.button>
      </div>
    </>
  );
}
