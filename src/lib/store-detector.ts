// Detects affiliate store from URL and provides display info + deep links.
export type StoreInfo = {
  key: string;
  name: string;
  color: string; // hex/oklch fallback for badge bg
  appScheme?: (url: string) => string | null; // returns deep link if available
};

const STORES: Array<{ match: RegExp; info: StoreInfo }> = [
  {
    match: /mercadoliv|mercadolibre|mlstatic/i,
    info: {
      key: "mercadolivre",
      name: "Mercado Livre",
      color: "#FFE600",
    },
  },
  {
    match: /amazon\.|amzn\./i,
    info: {
      key: "amazon",
      name: "Amazon",
      color: "#FF9900",
      appScheme: (u) => `com.amazon.mobile.shopping://${u.replace(/^https?:\/\//, "")}`,
    },
  },
  {
    match: /shopee\./i,
    info: {
      key: "shopee",
      name: "Shopee",
      color: "#EE4D2D",
    },
  },
  {
    match: /tiktok\.com\/.*shop|shop\.tiktok|vt\.tiktok/i,
    info: { key: "tiktok", name: "TikTok Shop", color: "#000000" },
  },
  { match: /shein\./i, info: { key: "shein", name: "Shein", color: "#000000" } },
  { match: /aliexpress\.|aliexpr/i, info: { key: "aliexpress", name: "AliExpress", color: "#E62E04" } },
  { match: /magazineluiza|magalu/i, info: { key: "magalu", name: "Magalu", color: "#0086FF" } },
  { match: /americanas\./i, info: { key: "americanas", name: "Americanas", color: "#E60014" } },
  { match: /casasbahia/i, info: { key: "casasbahia", name: "Casas Bahia", color: "#003DA5" } },
  { match: /kabum\./i, info: { key: "kabum", name: "Kabum", color: "#0060B1" } },
  { match: /netshoes/i, info: { key: "netshoes", name: "Netshoes", color: "#542193" } },
];

export function detectStore(url: string): StoreInfo {
  if (!url) return { key: "generic", name: "loja parceira", color: "#888888" };
  try {
    const host = new URL(url).hostname;
    for (const s of STORES) if (s.match.test(host) || s.match.test(url)) return s.info;
    return { key: "generic", name: host.replace(/^www\./, ""), color: "#888888" };
  } catch {
    return { key: "generic", name: "loja parceira", color: "#888888" };
  }
}
