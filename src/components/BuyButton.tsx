import { useState, useEffect } from "react";
import { ExternalLink, Lock } from "lucide-react";
import { motion, AnimatePresence } from "framer-motion";
import { Button } from "@/components/ui/button";
import {
  AlertDialog,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";
import { detectStore } from "@/lib/store-detector";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { usePoints } from "@/hooks/usePoints";
import { loadShared } from "@/lib/shared-store";

type RedirectAd = { enabled?: boolean; media_url?: string; link_url?: string; alt?: string };

export function BuyButton({ href, label = "Comprar agora", productId }: { href: string; label?: string; productId?: string }) {
  const [open, setOpen] = useState(false);
  const [connecting, setConnecting] = useState(false);
  const [ad, setAd] = useState<RedirectAd | null>(null);
  const { user } = useAuth();
  const { award } = usePoints();
  const store = detectStore(href);

  useEffect(() => {
    // Shared cache so multiple buy buttons on a page share one request.
    void loadShared<RedirectAd | null>(
      "content_settings:redirect_ad",
      async () => {
        const { data } = await supabase
          .from("content_settings")
          .select("value")
          .eq("key", "redirect_ad")
          .maybeSingle();
        return (data?.value as RedirectAd) ?? null;
      },
      300_000,
    )
      .then((value) => setAd(value))
      .catch(() => undefined);
  }, []);


  const showAd = !!(ad?.enabled && ad.media_url);
  const delay = showAd ? 2500 : 1200;

  const confirm = async () => {
    setConnecting(true);
    if (productId && user?.id) {
      supabase.from("product_clicks").insert({
        product_id: productId,
        user_id: user.id,
        store_name: store.name,
      }).then(({ error }) => {
        if (error) console.error(error);
        else award("purchase", productId);
      });
    }
    setTimeout(() => {
      window.open(href, "_blank", "noopener,noreferrer");
      setOpen(false);
      setConnecting(false);
    }, delay);
  };


  return (
    <>
      <motion.div whileTap={{ scale: 0.97 }} className="flex-1">
        <Button
          onClick={() => setOpen(true)}
          size="lg"
          className="w-full rounded-full font-semibold h-12 text-base bg-gradient-to-r from-primary to-orange-600 shadow-lg shadow-primary/20 hover:shadow-primary/30 transition-all hover:-translate-y-0.5"
        >
          {label}
          <ExternalLink className="ml-2 h-4 w-4" />
        </Button>
      </motion.div>

      <AlertDialog open={open} onOpenChange={(v) => !connecting && setOpen(v)}>
        <AlertDialogContent className="max-w-[380px] rounded-[32px] overflow-hidden border-none p-0 bg-white dark:bg-zinc-900">
          <div className="p-8 flex flex-col items-center text-center">
            <AnimatePresence mode="wait">
              {!connecting ? (
                <motion.div 
                  key="confirm"
                  initial={{ opacity: 0, scale: 0.9 }}
                  animate={{ opacity: 1, scale: 1 }}
                  exit={{ opacity: 0, scale: 0.9 }}
                  className="w-full"
                >
                  <div 
                    className="mx-auto mb-6 flex h-20 w-20 items-center justify-center rounded-3xl text-white text-2xl font-bold shadow-xl"
                    style={{ background: store.color }}
                  >
                    {store.name.slice(0, 2).toUpperCase()}
                  </div>
                  <AlertDialogHeader>
                    <AlertDialogTitle className="text-xl font-display font-bold">Ir para a {store.name}?</AlertDialogTitle>
                    <p className="mt-2 text-sm text-muted-foreground leading-relaxed">
                      Você será redirecionado para finalizar sua compra no site oficial com total segurança.
                    </p>
                  </AlertDialogHeader>
                  <div className="mt-8 flex flex-col gap-3">
                    <Button onClick={confirm} className="w-full h-12 rounded-2xl bg-primary text-primary-foreground font-bold text-base shadow-lg shadow-primary/20">
                      Continuar para a loja
                    </Button>
                    <AlertDialogCancel className="w-full h-12 rounded-2xl border-none bg-secondary hover:bg-secondary/80 text-secondary-foreground font-semibold m-0">
                      Cancelar
                    </AlertDialogCancel>
                  </div>
                </motion.div>
              ) : (
                <motion.div 
                  key="connecting"
                  initial={{ opacity: 0, y: 20 }}
                  animate={{ opacity: 1, y: 0 }}
                  className="py-6 flex flex-col items-center"
                >
                  <div className="relative mb-8">
                    <motion.div 
                      animate={{ rotate: 360 }}
                      transition={{ duration: 2, repeat: Infinity, ease: "linear" }}
                      className="h-24 w-24 rounded-full border-4 border-primary/10 border-t-primary"
                    />
                    <div className="absolute inset-0 flex items-center justify-center">
                      <Lock className="h-8 w-8 text-primary animate-pulse" />
                    </div>
                  </div>
                  <h3 className="text-lg font-bold mb-2">Estamos criptografando sua conexão</h3>
                  <p className="text-sm text-muted-foreground leading-relaxed max-w-[260px]">
                    Estamos levando você com segurança até <strong>{store.name}</strong>.
                  </p>
                  <div className="mt-6 flex gap-1">
                    {[0, 1, 2].map((i) => (
                      <motion.div
                        key={i}
                        animate={{ opacity: [0.3, 1, 0.3] }}
                        transition={{ duration: 1, repeat: Infinity, delay: i * 0.2 }}
                        className="h-1.5 w-1.5 rounded-full bg-primary"
                      />
                    ))}
                  </div>
                  {showAd && ad?.media_url && (
                    <a
                      href={ad.link_url || "#"}
                      target={ad.link_url ? "_blank" : undefined}
                      rel="noopener noreferrer"
                      className="mt-6 block w-full overflow-hidden rounded-2xl border border-border bg-muted"
                    >
                      <img
                        src={ad.media_url}
                        alt={ad.alt || "Anúncio"}
                        className="w-full h-auto max-h-40 object-cover"
                      />
                      <span className="block text-[10px] uppercase tracking-widest text-muted-foreground text-center py-1">
                        Publicidade
                      </span>
                    </a>
                  )}
                </motion.div>
              )}
            </AnimatePresence>
          </div>
        </AlertDialogContent>
      </AlertDialog>
    </>
  );
}
