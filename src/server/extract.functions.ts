import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";

const inputSchema = z.object({
  url: z.string().trim().url().max(2048),
});

export type ExtractedProduct = {
  title: string | null;
  description: string | null;
  image_url: string | null;
  price: number | null;
  currency: string | null;
  source_url: string;
  final_url: string;
};

function decode(s: string): string {
  return s
    .replace(/&amp;/g, "&")
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&#(\d+);/g, (_, n) => String.fromCharCode(Number(n)));
}

function meta(html: string, key: "property" | "name", value: string): string | null {
  const re = new RegExp(
    `<meta[^>]+${key}=["']${value.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")}["'][^>]*content=["']([^"']+)["']`,
    "i"
  );
  const m = html.match(re) || html.match(
    new RegExp(`<meta[^>]+content=["']([^"']+)["'][^>]+${key}=["']${value}["']`, "i")
  );
  return m ? decode(m[1]) : null;
}

function parsePrice(raw: string | null): number | null {
  if (!raw) return null;
  // remove currency symbols, keep digits and , .
  const cleaned = raw.replace(/[^\d,.\-]/g, "");
  if (!cleaned) return null;
  // If both "," and "." present, assume "." is thousands and "," decimal (BR)
  let normalized = cleaned;
  if (cleaned.includes(",") && cleaned.includes(".")) {
    normalized = cleaned.replace(/\./g, "").replace(",", ".");
  } else if (cleaned.includes(",")) {
    normalized = cleaned.replace(",", ".");
  }
  const n = parseFloat(normalized);
  return isNaN(n) ? null : n;
}

function extractFromJsonLd(html: string): { price: number | null; currency: string | null; title: string | null; image: string | null; description: string | null } {
  const out = { price: null as number | null, currency: null as string | null, title: null as string | null, image: null as string | null, description: null as string | null };
  const re = /<script[^>]+type=["']application\/ld\+json["'][^>]*>([\s\S]*?)<\/script>/gi;
  let m: RegExpExecArray | null;
  while ((m = re.exec(html)) !== null) {
    try {
      const data = JSON.parse(m[1].trim());
      const items = Array.isArray(data) ? data : [data];
      for (const it of items) {
        const stack = [it];
        while (stack.length) {
          const node = stack.pop();
          if (!node || typeof node !== "object") continue;
          const type = node["@type"];
          const isProduct = type === "Product" || (Array.isArray(type) && type.includes("Product"));
          if (isProduct) {
            out.title = out.title ?? node.name ?? null;
            out.description = out.description ?? node.description ?? null;
            const img = Array.isArray(node.image) ? node.image[0] : node.image;
            if (typeof img === "string") out.image = out.image ?? img;
            const offers = Array.isArray(node.offers) ? node.offers[0] : node.offers;
            if (offers) {
              out.price = out.price ?? parsePrice(String(offers.price ?? offers.lowPrice ?? ""));
              out.currency = out.currency ?? (offers.priceCurrency ?? null);
            }
          }
          for (const k of Object.keys(node)) {
            if (node[k] && typeof node[k] === "object") stack.push(node[k]);
          }
        }
      }
    } catch { /* ignore bad JSON */ }
  }
  return out;
}

export const extractProductFromUrl = createServerFn({ method: "POST" })
  .inputValidator((d) => inputSchema.parse(d))
  .handler(async ({ data }): Promise<{ ok: true; product: ExtractedProduct } | { ok: false; error: string }> => {
    try {
      const res = await fetch(data.url, {
        redirect: "follow",
        headers: {
          "User-Agent": "Mozilla/5.0 (compatible; AfiliShopBot/1.0)",
          "Accept": "text/html,application/xhtml+xml",
          "Accept-Language": "pt-BR,pt;q=0.9,en;q=0.8",
        },
      });
      if (!res.ok) return { ok: false, error: `Falha ao acessar URL (${res.status})` };
      const html = await res.text();

      const ld = extractFromJsonLd(html);

      const title =
        meta(html, "property", "og:title") ||
        meta(html, "name", "twitter:title") ||
        ld.title ||
        (html.match(/<title>([^<]+)<\/title>/i)?.[1]?.trim() ?? null);

      const description =
        meta(html, "property", "og:description") ||
        meta(html, "name", "description") ||
        ld.description ||
        null;

      const image =
        meta(html, "property", "og:image:secure_url") ||
        meta(html, "property", "og:image") ||
        meta(html, "name", "twitter:image") ||
        ld.image ||
        null;

      const priceRaw =
        meta(html, "property", "product:price:amount") ||
        meta(html, "property", "og:price:amount");
      const currency =
        meta(html, "property", "product:price:currency") ||
        meta(html, "property", "og:price:currency") ||
        ld.currency ||
        "BRL";

      const price = parsePrice(priceRaw) ?? ld.price;

      return {
        ok: true,
        product: {
          title: title?.slice(0, 250) ?? null,
          description: description?.slice(0, 2000) ?? null,
          image_url: image,
          price,
          currency,
          source_url: data.url,
          final_url: res.url || data.url,
        },
      };
    } catch (e) {
      const msg = e instanceof Error ? e.message : "Erro desconhecido";
      return { ok: false, error: `Não foi possível extrair: ${msg}` };
    }
  });
