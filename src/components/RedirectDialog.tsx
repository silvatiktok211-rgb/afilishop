import { useState } from "react";
import { ExternalLink, ShieldCheck, Smartphone, Globe } from "lucide-react";
import { motion } from "framer-motion";
import { Button } from "@/components/ui/button";
import {
  AlertDialog,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";
import { detectStore } from "@/lib/store-detector";

export function BuyButton({ href, label = "Comprar agora" }: { href: string; label?: string }) {
  const [open, setOpen] = useState(false);
  const store = detectStore(href);

  const openWeb = () => {
    window.open(href, "_blank", "noopener,noreferrer");
    setOpen(false);
  };
  const openApp = () => {
    const deep = store.appScheme?.(href);
    if (!deep) return openWeb();
    // Try deep link, fallback to web after timeout
    const timer = setTimeout(openWeb, 1200);
    window.location.href = deep;
    setTimeout(() => clearTimeout(timer), 1500);
    setOpen(false);
  };

  return (
    <>
      <motion.div whileTap={{ scale: 0.97 }} className="flex-1">
        <Button
          onClick={() => setOpen(true)}
          size="lg"
          className="w-full rounded-full font-semibold h-12 text-base bg-gradient-to-r from-primary to-[oklch(0.74_0.18_50)] shadow-[0_8px_24px_-8px_oklch(0.68_0.19_42_/_0.55)] hover:opacity-95"
        >
          {label}
          <ExternalLink className="ml-2 h-4 w-4" />
        </Button>
      </motion.div>

      <AlertDialog open={open} onOpenChange={setOpen}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <div
              className="mx-auto mb-2 flex h-14 w-14 items-center justify-center rounded-full text-white font-bold text-sm shadow-md"
              style={{ background: store.color }}
            >
              {store.name.slice(0, 2).toUpperCase()}
            </div>
            <AlertDialogTitle className="text-center">
              Você está sendo redirecionado para nosso parceiro {store.name}
            </AlertDialogTitle>
            <AlertDialogDescription className="text-center flex items-center justify-center gap-1.5">
              <ShieldCheck className="h-4 w-4 text-success" />
              Ambiente seguro — link oficial verificado
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter className="sm:flex-col sm:gap-2 sm:space-x-0">
            {store.appScheme && (
              <Button onClick={openApp} className="w-full rounded-full" size="lg">
                <Smartphone className="mr-2 h-4 w-4" /> Abrir no app {store.name}
              </Button>
            )}
            <Button onClick={openWeb} variant="outline" className="w-full rounded-full" size="lg">
              <Globe className="mr-2 h-4 w-4" /> Abrir no navegador
            </Button>
            <AlertDialogCancel className="rounded-full mt-1">Cancelar</AlertDialogCancel>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </>
  );
}
