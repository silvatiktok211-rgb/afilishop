/**
 * Google Play Billing via Digital Goods API (TWA / Chrome on Android).
 * Docs: https://developer.chrome.com/docs/android/trusted-web-activity/integration-guide#digital-goods-api
 */

const PLAY_BILLING_URL = "https://play.google.com/billing";

// Map internal plan code -> Google Play SKU
export const PLAN_TO_SKU: Record<string, string> = {
  empreendedor: "empreendedor_monthly",
  professional: "profissional_monthly",
  dominante: "dominante_monthly",
};

export type DGSService = {
  getDetails: (skus: string[]) => Promise<Array<{ itemId: string; price: { value: string; currency: string }; title: string }>>;
  listPurchases?: () => Promise<Array<{ itemId: string; purchaseToken: string }>>;
  consume?: (purchaseToken: string) => Promise<void>;
};

declare global {
  interface Window {
    getDigitalGoodsService?: (paymentMethod: string) => Promise<DGSService>;
    PaymentRequest?: any;
  }
}

export function isAndroidTWA(): boolean {
  if (typeof window === "undefined") return false;
  const ua = navigator.userAgent || "";
  // TWA usually runs in Chrome on Android. We also check for the DGS feature.
  return /Android/i.test(ua) && typeof window.getDigitalGoodsService === "function";
}

export async function getPlayBillingService(): Promise<DGSService | null> {
  if (typeof window === "undefined" || !window.getDigitalGoodsService) return null;
  try {
    return await window.getDigitalGoodsService(PLAY_BILLING_URL);
  } catch (e) {
    console.warn("[PlayBilling] getDigitalGoodsService failed:", e);
    return null;
  }
}

/**
 * Launch the Play Billing purchase flow for a given SKU.
 * Returns the purchaseToken on success, null on cancel.
 */
export async function purchaseSku(sku: string): Promise<{ purchaseToken: string } | null> {
  if (!window.PaymentRequest) throw new Error("PaymentRequest API indisponível");

  const methodData = [
    {
      supportedMethods: PLAY_BILLING_URL,
      data: { sku },
    },
  ];

  const details = {
    total: {
      label: "Assinatura",
      amount: { currency: "BRL", value: "0" }, // Play Store overrides with real price
    },
  };

  const request = new window.PaymentRequest(methodData, details);
  const response = await request.show();
  const purchaseToken: string =
    response.details?.purchaseToken || response.details?.token || "";
  await response.complete("success");
  if (!purchaseToken) return null;
  return { purchaseToken };
}
