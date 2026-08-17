import { motion, AnimatePresence } from "framer-motion";
import { useEffect, useState } from "react";
import { useSplashConfig } from "@/hooks/useVisualConfig";

export function SplashScreen({ onDone }: { onDone?: () => void }) {
  const [show, setShow] = useState(true);
  const splash = useSplashConfig();

  useEffect(() => {
    if (splash.loading) return;
    // Mantém a identidade visual sem bloquear desnecessariamente a primeira interação.
    const reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    const duration = reduceMotion ? 250 : splash.enabled && splash.image_url ? 1400 : 850;
    const t = setTimeout(() => {
      setShow(false);
      setTimeout(() => onDone?.(), 350);
    }, duration);
    return () => clearTimeout(t);
  }, [onDone, splash.loading, splash.enabled, splash.image_url]);

  const handleTap = () => {
    setShow(false);
    setTimeout(() => onDone?.(), 200);
  };

  const showCustomImage = splash.enabled && splash.image_url;

  return (
    <AnimatePresence>
      {show && (
        <motion.div
          initial={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: 0.4 }}
          onClick={handleTap}
          className="fixed inset-0 z-[100] flex items-center justify-center bg-background cursor-pointer"
        >
          {showCustomImage ? (
            <motion.img
              initial={{ scale: 1.02, opacity: 0 }}
              animate={{ scale: 1, opacity: 1 }}
              transition={{ duration: 0.6, ease: [0.22, 1, 0.36, 1] }}
              src={splash.image_url}
              alt="Splash"
              decoding="async"
              fetchPriority="high"
              className="h-full w-full object-cover"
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
                  transition={{ delay: 0.5, duration: 0.6, ease: [0.22, 1, 0.36, 1] }}
                  className="font-display font-extrabold text-5xl text-foreground"
                  style={{ letterSpacing: "-0.03em" }}
                >
                  filishop
                </motion.span>
              </div>
              <motion.div
                initial={{ scaleX: 0, opacity: 0 }}
                animate={{ scaleX: 1, opacity: 1 }}
                transition={{ delay: 0.9, duration: 0.5, ease: "easeOut" }}
                className="mt-4 h-1 w-32 origin-left rounded-full bg-gradient-to-r from-primary to-primary/40"
              />
            </div>
          )}
        </motion.div>
      )}
    </AnimatePresence>
  );
}

