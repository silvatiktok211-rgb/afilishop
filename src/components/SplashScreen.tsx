import { motion, AnimatePresence } from "framer-motion";
import { useEffect, useState } from "react";
import { useSplashConfig } from "@/hooks/useVisualConfig";

export function SplashScreen({ onDone }: { onDone?: () => void }) {
  const [show, setShow] = useState(true);
  const splash = useSplashConfig();

  useEffect(() => {
    const t = setTimeout(() => {
      setShow(false);
      setTimeout(() => onDone?.(), 400);
    }, 2200);
    return () => clearTimeout(t);
  }, [onDone]);

  return (
    <AnimatePresence>
      {show && (
        <motion.div
          initial={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: 0.4 }}
          className="fixed inset-0 z-[100] flex items-center justify-center bg-background"
        >
          {splash.image_url ? (
            <motion.img
              initial={{ scale: 0.9, opacity: 0 }}
              animate={{ scale: 1, opacity: 1 }}
              transition={{ duration: 0.6, ease: [0.22, 1, 0.36, 1] }}
              src={splash.image_url}
              alt="Splash"
              className="max-h-[70vh] max-w-[80vw] object-contain"
            />
          ) : (
          <div className="flex flex-col items-center">
            <div className="flex items-baseline overflow-hidden">
              <motion.span
                initial={{ scale: 0.4, opacity: 0, rotate: -8 }}
                animate={{ scale: 1, opacity: 1, rotate: 0 }}
                transition={{ duration: 0.7, ease: [0.22, 1, 0.36, 1] }}
                className="font-display font-extrabold text-7xl text-primary"
                style={{ letterSpacing: "-0.04em" }}
              >
                A
              </motion.span>
              <motion.span
                initial={{ x: -20, opacity: 0 }}
                animate={{ x: 0, opacity: 1 }}
                transition={{ delay: 0.7, duration: 0.6, ease: [0.22, 1, 0.36, 1] }}
                className="font-display font-extrabold text-5xl text-foreground"
                style={{ letterSpacing: "-0.03em" }}
              >
                filishop
              </motion.span>
            </div>
            <motion.div
              initial={{ scaleX: 0, opacity: 0 }}
              animate={{ scaleX: 1, opacity: 1 }}
              transition={{ delay: 1.3, duration: 0.6, ease: "easeOut" }}
              className="mt-4 h-1 w-32 origin-left rounded-full bg-gradient-to-r from-primary to-primary/40"
            />
            <motion.p
              initial={{ opacity: 0, y: 6 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ delay: 1.6, duration: 0.4 }}
              className="mt-3 text-xs uppercase tracking-[0.3em] text-muted-foreground"
            >
              vitrine inteligente
            </motion.p>
          </div>
          )}
        </motion.div>
      )}
    </AnimatePresence>
  );
}
