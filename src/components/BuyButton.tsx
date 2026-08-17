import { ExternalLink } from "lucide-react";
import { Button } from "@/components/ui/button";
import { detectStore } from "@/lib/store-detector";
import { usePoints } from "@/hooks/usePoints";
import { useTracking } from "@/hooks/useTracking";

export function BuyButton({
  href,
  label = "Comprar agora",
  productId,
}: {
  href: string;
  label?: string;
  productId?: string;
}) {
  const { award } = usePoints();
  const { trackClick } = useTracking();

  const openStore = () => {
    if (!href) return;

    if (productId) {
      void trackClick(productId, detectStore(href).name);
      void award("store_visit", productId);
    }

    window.open(href, "_blank", "noopener,noreferrer");
  };

  return (
    <div className="flex-1">
      <Button
        type="button"
        onClick={openStore}
        size="lg"
        className="h-12 w-full rounded-full bg-gradient-to-r from-primary to-orange-600 text-base font-semibold shadow-lg shadow-primary/20 transition-all hover:-translate-y-0.5 hover:shadow-primary/30 active:translate-y-0 active:scale-[0.98]"
      >
        {label}
        <ExternalLink className="ml-2 h-4 w-4" />
      </Button>
    </div>
  );
}
