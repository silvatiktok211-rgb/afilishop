import { AnimatePresence, motion } from "framer-motion";
import { useEffect, useState } from "react";
import { AFILISHOP_SPLASH_IMAGE } from "@/assets/splash/splash-image";

export function SplashScreen({ onDone }: { onDone?: () => void }) {
  const [show, setShow] = useState(true);
  const [imageFailed, setImageFailed] = useState(false);

  useEffect(() => {
    const reduceMotion = window.matchMedia(
      "(prefers-reduced-motion: reduce)",
    ).matches;
    const duration = reduceMotion ? 250 : 1400;

    const timer = window.setTimeout(() => {
      setShow(false);
      window.setTimeout(() => onDone?.(), 350);
    }, duration);

    return () => window.clearTimeout(timer);
  }, [onDone]);

  const handleTap = () => {
    setShow(false);
    window.setTimeout(() => onDone?.(), 200);
  };

  return (
    <AnimatePresence>
      {show && (
        <motion.div
          initial={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: 0.4 }}
          onClick={handleTap}
          className="fixed inset-0 z-[100] flex items-center justify-center overflow-hidden bg-[#ff6a00] cursor-pointer"
        >
          {!imageFailed ? (
            <motion.img
              initial={{ scale: 1.01, opacity: 0 }}
              animate={{ scale: 1, opacity: 1 }}
              transition={{
                duration: 0.5,
                ease: [0.22, 1, 0.36, 1],
              }}
              src={AFILISHOP_SPLASH_IMAGE}
              alt="Bem-vindo ao AfiliShop"
              decoding="async"
              fetchPriority="high"
              draggable={false}
              onError={() => setImageFailed(true)}
              className="block h-full w-full max-h-full max-w-full select-none object-contain"
            />
          ) : (
            <motion.div
              initial={{ opacity: 0, scale: 0.96 }}
              animate={{ opacity: 1, scale: 1 }}
              className="flex flex-col items-center justify-center px-6 text-center text-white"
            >
              <span className="font-display text-7xl font-extrabold">A</span>
              <span className="mt-2 font-display text-4xl font-extrabold">
                AfiliShop
              </span>
              <span className="mt-3 text-sm font-medium text-white/85">
                Simples. Rápido. Para você.
              </span>
            </motion.div>
          )}
        </motion.div>
      )}
    </AnimatePresence>
  );
}
