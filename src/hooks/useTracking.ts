import { useServerFn } from "@tanstack/react-start";
import { trackProductOutboundClick } from "@/lib/product-detail.functions";
import { getAnalyticsVisitorKey } from "@/lib/analytics-session";

export function useTracking() {
  const trackOutbound = useServerFn(trackProductOutboundClick);

  const trackClick = async (productId: string, storeName?: string) => {
    const visitorKey = getAnalyticsVisitorKey();
    if (!visitorKey) return;

    try {
      const result = await trackOutbound({
        data: {
          productId,
          visitorKey,
          storeName: storeName || "Direct",
        },
      });
      if (!result.ok) console.warn("Product click was not recorded");
    } catch (error) {
      console.warn("Product click tracking failed", error);
    }
  };

  return { trackClick };
}
