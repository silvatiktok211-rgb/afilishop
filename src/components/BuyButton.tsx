import { useState } from "react";
import { ExternalLink, ShieldCheck } from "lucide-react";
import { motion } from "framer-motion";
import { Button } from "@/components/ui/button";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";

export function BuyButton({ href, label = "Comprar agora" }: { href: string; label?: string }) {
  const [open, setOpen] = useState(false);

  let host = "loja parceira";
  try {
    host = new URL(href).hostname.replace(/^www\./, "");
  } catch {
    /* noop */
  }

  const confirm = () => {
    window.open(href, "_blank", "noopener,noreferrer");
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
            <div className="mx-auto mb-2 flex h-12 w-12 items-center justify-center rounded-full bg-success/10">
              <ShieldCheck className="h-6 w-6 text-success animate-pulse" />
            </div>
            <AlertDialogTitle className="text-center">Redirecionamento oficial</AlertDialogTitle>
            <AlertDialogDescription className="text-center">
              Você será redirecionado para o site oficial da loja <strong>{host}</strong> para finalizar a compra com segurança.
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter className="sm:justify-center">
            <AlertDialogCancel className="rounded-full">Cancelar</AlertDialogCancel>
            <AlertDialogAction onClick={confirm} className="rounded-full bg-primary">
              Continuar para a loja
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </>
  );
}
