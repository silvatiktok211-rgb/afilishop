import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import { fetchMLProduct } from "./ml.functions";

const inputSchema = z.object({
  url: z.string().trim().url().max(2048).transform((value, ctx) => {
    const parsed = new URL(value);
    const hostname = parsed.hostname.toLowerCase();
    const blockedHost =
      hostname === "localhost" ||
      hostname === "0.0.0.0" ||
      hostname === "::1" ||
      hostname.endsWith(".local") ||
      /^(10\.|127\.|169\.254\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(hostname);
    if (parsed.protocol !== "https:" || blockedHost) {
      ctx.addIssue({ code: z.ZodIssueCode.custom, message: "Somente endereços HTTPS públicos são permitidos" });
      return z.NEVER;
    }
    return parsed.toString();
  }),
});

function isAllowedPublicHttpsUrl(value: string): boolean {
  try {
    const parsed = new URL(value);
    const hostname = parsed.hostname.toLowerCase();
    return (
      parsed.protocol === "https:" &&
      hostname !== "localhost" &&
      hostname !== "0.0.0.0" &&
      hostname !== "::1" &&
      !hostname.endsWith(".local") &&
      !/^(10\.|127\.|169\.254\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(hostname)
    );
  } catch {
    return false;
  }
}

export type ExtractedProduct = {
  title: string | null;
  description: string | null;
  image_url: string | null;
  images: string[];
  price: number | null;
  currency: string | null;
  store: string | null;
  source_url: string;
  final_url: string;
  original_affiliate_url?: string;
  free_shipping?: boolean;
  old_price?: number | null;
  discount_percentage?: number | null;
};

function decode(s: string): string {
  return s
    .replace(/&amp;/g, "&")
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&apos;/g, "'")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&nbsp;/g, " ")
    .replace(/&#(\d+);/g, (_, n) => String.fromCharCode(Number(n)))
    .replace(/&#x([0-9a-f]+);/gi, (_, n) => String.fromCharCode(parseInt(n, 16)));
}

function meta(html: string, key: "property" | "name", value: string): string | null {
  const v = value.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  const re1 = new RegExp(`<meta[^>]+${key}=["']${v}["'][^>]*content=["']([^"']+)["']`, "i");
  const re2 = new RegExp(`<meta[^>]+content=["']([^"']+)["'][^>]+${key}=["']${v}["']`, "i");
  const m = html.match(re1) || html.match(re2);
  return m ? decode(m[1]) : null;
}

function parsePrice(raw: string | null | number): number | null {
  if (raw == null) return null;
  if (typeof raw === "number") return isFinite(raw) ? raw : null;
  const cleaned = String(raw).replace(/[^\d,.\-]/g, "");
  if (!cleaned) return null;
  let normalized = cleaned;
  if (cleaned.includes(",") && cleaned.includes(".")) {
    normalized = cleaned.replace(/\./g, "").replace(",", ".");
  } else if (cleaned.includes(",")) {
    // BR style "10,99" -> 10.99
    if (/,\d{2}$/.test(cleaned)) normalized = cleaned.replace(/\./g, "").replace(",", ".");
    else normalized = cleaned.replace(/,/g, "");
  }
  const n = parseFloat(normalized);
  return isNaN(n) ? null : n;
}

type LdOut = {
  price: number | null;
  currency: string | null;
  title: string | null;
  image: string | null;
  images: string[];
  description: string | null;
  free_shipping: boolean;
  old_price: number | null;
};

function extractFromJsonLd(html: string): LdOut {
  const out: LdOut = { price: null, currency: null, title: null, image: null, images: [], description: null, free_shipping: false, old_price: null };
  const re = /<script[^>]+type=["']application\/ld\+json["'][^>]*>([\s\S]*?)<\/script>/gi;
  let m: RegExpExecArray | null;
  const seen = new Set();
  
  while ((m = re.exec(html)) !== null) {
    try {
      const raw = m[1].trim();
      const data = JSON.parse(raw);
      const items = Array.isArray(data) ? data : data["@graph"] ? data["@graph"] : [data];
      
      for (const it of items) {
        const stack: any[] = [it];
        while (stack.length) {
          const node = stack.pop();
          if (!node || typeof node !== "object" || seen.has(node)) continue;
          seen.add(node);
          
          const type = node["@type"];
          const isProduct = type === "Product" || (Array.isArray(type) && type.includes("Product")) || node.offers || node.sku;
          
          if (isProduct) {
            out.title = out.title ?? node.name ?? node.headline ?? null;
            out.description = out.description ?? node.description ?? null;
            
            const nodeImgs = Array.isArray(node.image) ? node.image : node.image ? [node.image] : [];
            for (const i of nodeImgs) {
              const url = typeof i === "string" ? i : (i.url || i.contentUrl);
              if (typeof url === "string") out.images.push(url);
            }
            
            if (!out.image && out.images.length) out.image = out.images[0];
            
            const offers = Array.isArray(node.offers) ? node.offers : node.offers ? [node.offers] : [];
            for (const offer of offers) {
               if (!offer) continue;
               out.price = out.price ?? parsePrice(offer.price ?? offer.lowPrice ?? null);
               out.currency = out.currency ?? offer.priceCurrency ?? null;
            }
          }
          
          if (seen.size > 500) break; // Safety limit
          
          for (const k of Object.keys(node)) {
            if (node[k] && typeof node[k] === "object") {
               if (stack.length < 100) stack.push(node[k]);
            }
          }
        }
      }
    } catch (e) { /* ignore */ }
  }
  return out;
}

function detectStore(url: string): string | null {
  const u = url.toLowerCase();
  if (/amazon\.|amzn\./.test(u)) return "Amazon";
  if (/mercadoliv|mercadolibre|mlstatic/.test(u)) return "Mercado Livre";
  if (/shopee\./.test(u)) return "Shopee";
  if (/shein\./.test(u)) return "Shein";
  if (/tiktok\.com|vt\.tiktok|shop\.tiktok/.test(u)) return "TikTok Shop";
  if (/magazineluiza|magalu|magalu\.cc/.test(u)) return "Magalu";
  if (/aliexpress\.|aliexpr/.test(u)) return "AliExpress";
  if (/americanas\./.test(u)) return "Americanas";
  if (/casasbahia/.test(u)) return "Casas Bahia";
  if (/kabum\./.test(u)) return "Kabum";
  if (/netshoes/.test(u)) return "Netshoes";
  return null;
}

// Store-specific extra extraction (regex on raw HTML / inline JSON)
function storeSpecific(html: string, store: string | null): Partial<LdOut> {
  const out: Partial<LdOut> & { images: string[] } = { images: [] };
  if (!store) return out;

  if (store === "Amazon") {
    const t = 
      html.match(/id="productTitle"[^>]*>([^<]+)</i) ||
      html.match(/meta\s+property="og:title"\s+content="([^"]+)"/i);
    if (t) out.title = decode(t[1]).trim();
    
    // Improved Amazon Price
    const p =
      html.match(/"priceAmount"\s*:\s*([\d.]+)/) ||
      html.match(/id="priceblock_(?:ourprice|dealprice|saleprice)"[^>]*>([^<]+)</i) ||
      html.match(/class="a-offscreen"[^>]*>([^<]+)</i) ||
      html.match(/<span[^>]*class="a-price-whole"[^>]*>([\d.,]+)<\/span>/i) ||
      html.match(/priceToPay[\s\S]*?class="a-offscreen"[^>]*>([^<]+)</i) ||
      html.match(/apexPriceToPay[\s\S]*?class="a-offscreen"[^>]*>([^<]+)</i) ||
      html.match(/class="a-price\s+a-text-price\s+a-size-medium\s+apexPriceToPay"[^>]*>[\s\S]*?class="a-offscreen"[^>]*>([^<]+)</i);
    if (p) out.price = parsePrice(p[1]);

    // Description from bullets or product description
    const d = html.match(/id="feature-bullets"[\s\S]*?<\/ul>/i) || html.match(/id="productDescription"[\s\S]*?<p>([\s\S]*?)<\/p>/i);
    if (d) {
      if (d[0].includes("a-list-item")) {
        const bullets = Array.from(d[0].matchAll(/<span[^>]*class="a-list-item"[^>]*>([\s\S]*?)<\/span>/gi))
          .map((b) => decode(b[1]).replace(/<[^>]+>/g, "").trim())
          .filter(Boolean);
        if (bullets.length) out.description = bullets.join("\n• ");
      } else {
        out.description = decode(d[1] || d[0]).replace(/<[^>]+>/g, "").trim();
      }
    }

    // Improved Amazon Images (all)
    const imgData = 
      html.match(/'colorImages':\s*({[\s\S]*?}),\s*'initial'/) || 
      html.match(/ImageBlockATF[\s\S]*?initial:\s*(\[[\s\S]*?\])/) ||
      html.match(/'initial':\s*(\[[\s\S]*?\])/);
    if (imgData) {
      try {
        const raw = imgData[1].replace(/'/g, '"');
        const j = JSON.parse(raw);
        const imgs: string[] = [];
        const process = (item: any) => {
          const url = item.hiRes || item.large || item.main?.url || (typeof item === 'string' ? item : null);
          if (url && typeof url === 'string') imgs.push(url.replace(/\._[^.]+\./, "."));
        };

        if (Array.isArray(j)) {
          j.forEach(process);
        } else {
          for (const k in j) {
            if (Array.isArray(j[k])) j[k].forEach(process);
            else if (typeof j[k] === 'object') process(j[k]);
          }
        }
        if (imgs.length) {
          out.images = Array.from(new Set(imgs));
          out.image = out.images[0];
        }
      } catch { /* ignore */ }
    } 
    
    if (!out.image) {
      const img = html.match(/"hiRes"\s*:\s*"([^"]+)"/) || html.match(/"large"\s*:\s*"([^"]+)"/) || html.match(/id="landingImage"[^>]+src="([^"]+)"/i);
      if (img) {
        const cleanImg = img[1].replace(/\\u002F/g, "/").replace(/\._[^.]+\./, ".");
        out.image = cleanImg;
        out.images = [cleanImg];
      }
    }
  }

  if (store === "Shopee") {
    // Shopee is harder because it's SSR/Hydrated. Try to find the JSON
    const m = html.match(/<script[^>]+id="__NEXT_DATA__"[^>]*>([\s\S]*?)<\/script>/) ||
              html.match(/<script[^>]*>[\s\S]*?window\.__INITIAL_STATE__\s*=\s*({[\s\S]*?});[\s\S]*?<\/script>/) ||
              html.match(/<script[^>]*>[\s\S]*?window\._DATA\s*=\s*({[\s\S]*?});[\s\S]*?<\/script>/);
    if (m) {
      try {
        const content = m[1].trim();
        const j = JSON.parse(content);
        
        // Comprehensive search for item data in Shopee JSON
        const findItem = (obj: any): any => {
          if (!obj || typeof obj !== "object") return null;
          if (obj.itemid && obj.shopid && (obj.name || obj.title)) return obj;
          if (obj.item && obj.item.itemid) return obj.item;
          for (const k in obj) {
            const res = findItem(obj[k]);
            if (res) return res;
          }
          return null;
        };

        const item = findItem(j);
        if (item) {
          out.title = out.title ?? item.name ?? item.title ?? null;
          out.description = out.description ?? item.description ?? null;
          const price = item.price ?? item.price_min ?? item.price_before_discount;
          if (price) out.price = parsePrice(price / 100000);
          
          const getImgUrl = (id: string) => id.startsWith("http") ? id : `https://cf.shopee.com.br/file/${id}`;
          if (item.image) out.image = getImgUrl(item.image);
          if (Array.isArray(item.images)) {
             out.images = item.images.map((i: string) => getImgUrl(i));
          } else if (item.image) {
             out.images = [getImgUrl(item.image)];
          }
        }
      } catch { /* ignore */ }
    }
    // Fallback selectors for Shopee if JSON fails
    if (!out.title) {
      const t = html.match(/<title>([^<]+)<\/title>/i);
      if (t) out.title = decode(t[1].split("|")[0]).trim();
    }
    if (!out.price) {
      const p = html.match(/"price":\s*([\d.]+)/) || html.match(/class="[^"]*price[^"]*"[^>]*>([\d.,]+)/i);
      if (p) out.price = parsePrice(p[1]);
    }
  }

  if (store === "Shein") {
    const p = 
      html.match(/"salePrice"\s*:\s*\{[^}]*"amount"\s*:\s*"([\d.,]+)"/) || 
      html.match(/"retailPrice"\s*:\s*\{[^}]*"amount"\s*:\s*"([\d.,]+)"/) ||
      html.match(/"price"\s*:\s*([\d.]+)/) ||
      html.match(/class="product-intro__head-mainprice"[^>]*>([\d.,]+)/);
    if (p) out.price = parsePrice(p[1]);
    
    const t = html.match(/"goods_name"\s*:\s*"([^"]+)"/) || html.match(/<title>([^<]+)<\/title>/i);
    if (t) out.title = decode(t[1].split("-")[0]).trim();
    
    const gallery = html.match(/"image_list"\s*:\s*(\[[^\]]+\])/) || html.match(/goods_img_list\s*:\s*(\[[^\]]+\])/);
    if (gallery) {
      try {
        const list = JSON.parse(gallery[1].replace(/'/g, '"'));
        out.images = list.map((i: any) => (i.origin_image || i.image_url || i).replace(/^\/\//, "https://"));
        if (!out.image && out.images?.length) out.image = out.images[0];
      } catch { /* ignore */ }
    }
    
    const d = html.match(/"description"\s*:\s*"([^"]+)"/) || html.match(/class="product-intro__description-content"[^>]*>([\s\S]*?)<\/div>/i);
    if (d) out.description = decode(d[1] || d[0]).replace(/<[^>]+>/g, "").trim();
  }

  if (store === "TikTok Shop") {
    const m = html.match(/<script[^>]+id="__UNIVERSAL_DATA_FOR_REHYDRATION__"[^>]*>([\s\S]*?)<\/script>/) ||
              html.match(/<script[^>]+id="SIGI_STATE"[^>]*>([\s\S]*?)<\/script>/);
    if (m) {
      try {
        const j = JSON.parse(m[1]);
        const stack: any[] = [j];
        const imgs: string[] = [];
        while (stack.length) {
          const n = stack.pop();
          if (!n || typeof n !== "object") continue;
          if (n.title && (n.price || n.sale_price)) {
            out.title = out.title ?? n.title;
            out.price = out.price ?? parsePrice(n.sale_price ?? n.price);
            if (n.images && Array.isArray(n.images)) {
               n.images.forEach((img: any) => {
                 const u = typeof img === 'string' ? img : img.url || img.src;
                 if (u) imgs.push(u);
               });
            }
            if (n.description) out.description = out.description ?? n.description;
          }
          for (const k of Object.keys(n)) if (n[k] && typeof n[k] === "object") stack.push(n[k]);
        }
        if (imgs.length) {
          out.images = Array.from(new Set(imgs));
          if (!out.image) out.image = out.images[0];
        }
      } catch { /* ignore */ }
    }
  }

  if (store === "AliExpress") {
    const jsonMatch = html.match(/_DATA_FOR_PRODUCT_\s*=\s*({[\s\S]*?});/);
    if (jsonMatch) {
      try {
        const j = JSON.parse(jsonMatch[1]);
        const item = j.productInfoComponent || j.item;
        if (item) {
          out.title = out.title ?? item.subject ?? item.title;
          const price = j.priceComponent?.discountPrice?.m_amt || j.priceComponent?.originalPrice?.m_amt;
          if (price) out.price = parsePrice(price);
          
          if (j.imageComponent?.imagePathList) {
             out.images = j.imageComponent.imagePathList.map((i: string) => i.startsWith("http") ? i : `https:${i}`);
             out.image = out.images[0];
          }
        }
      } catch { /* ignore */ }
    }
    if (!out.title) {
      const t = html.match(/<h1[^>]*>([\s\S]*?)<\/h1>/i);
      if (t) out.title = decode(t[1]).replace(/<[^>]+>/g, "").trim();
    }
    if (!out.price) {
      const p = html.match(/"salePrice"\s*:\s*"([\d.]+)"/) || html.match(/class="[^"]*price[^"]*"[^>]*>([\d.,]+)/i);
      if (p) out.price = parsePrice(p[1]);
    }
  }

  if (store === "Magalu") {
    const t = 
      html.match(/data-testid="heading-product-title"[^>]*>([^<]+)</i) || 
      html.match(/<h1[^>]*>([^<]+)<\/h1>/i) ||
      html.match(/meta\s+property="og:title"\s+content="([^"]+)"/i);
    if (t) out.title = decode(t[1]).trim();

    const p = 
      html.match(/data-testid="price-value"[^>]*>([^<]+)</i) || 
      html.match(/"price"\s*:\s*"?([\d.,]+)"?/) ||
      html.match(/class="price-tag-fraction"[^>]*>([^<]+)</i) ||
      html.match(/"priceAmount"\s*:\s*([\d.]+)/);
    if (p) out.price = parsePrice(p[1]);
    
    // Magalu Images
    const imgData = html.match(/window\.__PRELOADED_STATE__\s*=\s*({[\s\S]*?});/);
    if (imgData) {
      try {
        const state = JSON.parse(imgData[1]);
        // Magalu has products nested differently sometimes
        const product = state.product?.product || state.product;
        if (product?.images) {
          out.images = product.images.map((img: any) => (img.url || img.src)?.replace(/_[\d]+x[\d]+_/, "_")).filter(Boolean);
          if (out.images.length) out.image = out.images[0];
        }
      } catch { /* ignore */ }
    }
    
    if (!out.image) {
      const img = 
        html.match(/data-testid="image-selected-thumbnail"[^>]+src="([^"]+)"/i) || 
        html.match(/"image"\s*:\s*"([^"]+)"/) ||
        html.match(/meta\s+property="og:image"\s+content="([^"]+)"/i);
      if (img) {
        out.image = img[1];
        if (out.images.length === 0) out.images = [img[1]];
      }
    }
    
    const desc = 
      html.match(/data-testid="description-content"[^>]*>([\s\S]*?)<\/div>/i) || 
      html.match(/class="description__content"[^>]*>([\s\S]*?)<\/div>/i) ||
      html.match(/meta\s+name="description"\s+content="([^"]+)"/i);
    if (desc) out.description = decode(desc[1]).replace(/<[^>]+>/g, " ").trim();
  }

  if (store === "Mercado Livre") {
    out.free_shipping = html.includes("Frete grátis") || html.includes("Gratis") || html.includes("free-shipping");
    
    const t = 
      html.match(/class="ui-pdp-title">([^<]+)</i) || 
      html.match(/<h1[^>]*class="[^"]*title[^"]*"[^>]*>([^<]+)<\/h1>/i) ||
      html.match(/itemprop="name"[^>]*>([^<]+)</i);
    if (t) out.title = decode(t[1]).trim();
    
    // ML Price is complex, try multiple patterns
    const p = 
      html.match(/meta\s+property="item:price:amount"\s+content="([\d.]+)"/i) ||
      html.match(/meta\s+itemprop="price"\s+content="([\d.]+)"/i) ||
      html.match(/"price":\s*([\d.]+)/) ||
      html.match(/class="andes-money-amount__fraction"[^>]*>([\d.]+)</i);
    if (p) out.price = parsePrice(p[1]);
    
    const op = 
      html.match(/class="andes-money-amount__fraction"[\s\S]*?class="andes-money-amount__fraction">([\d.]+)</i) ||
      html.match(/class="ui-pdp-price__original-value"[\s\S]*?class="andes-money-amount__fraction">([\d.]+)</i);
    if (op) out.old_price = parsePrice(op[1]);

    // Images - ML often has images in window.__PRELOADED_STATE__ or in gallery tags
    const imgData = html.match(/window\.__PRELOADED_STATE__\s*=\s*({[\s\S]*?});/);
    if (imgData) {
      try {
        const state = JSON.parse(imgData[1]);
        const initialProps = state.initialProps || state.components;
        const stack = [initialProps];
        const imgs: string[] = [];
        const seen = new Set();
        while (stack.length) {
          const n = stack.pop();
          if (!n || typeof n !== "object" || seen.has(n)) continue;
          seen.add(n);
          
          if (n.pictures && Array.isArray(n.pictures)) {
            n.pictures.forEach((p: any) => {
              if (p.url) imgs.push(p.url.replace("-V.jpg", "-O.jpg").replace("-I.jpg", "-O.jpg").replace("-X.jpg", "-O.jpg"));
              if (p.secure_url) imgs.push(p.secure_url.replace("-V.jpg", "-O.jpg").replace("-I.jpg", "-O.jpg").replace("-X.jpg", "-O.jpg"));
            });
          }
          if (n.picture_config && n.picture_config.pictures) {
             n.picture_config.pictures.forEach((p: any) => {
              if (p.url) imgs.push(p.url.replace("-V.jpg", "-O.jpg"));
            });
          }
          
          if (seen.size > 500) break;
          for (const k in n) if (n[k] && typeof n[k] === "object") stack.push(n[k]);
        }
        if (imgs.length) {
          out.images = Array.from(new Set(imgs)).slice(0, 20);
          out.image = out.images[0];
        }
      } catch { /* ignore */ }
    }

    if (!out.images || out.images.length === 0) {
      // Fallback: look for data-zoom or src in figure/img tags
      const galleryImgs = Array.from(html.matchAll(/data-zoom="([^"]+)"/gi)).map(m => m[1]);
      if (galleryImgs.length) {
        out.images = Array.from(new Set(galleryImgs.map(i => i.replace("-V.jpg", "-O.jpg"))));
        out.image = out.images[0];
      }
    }

    const desc = html.match(/class="ui-pdp-description__content">([\s\S]*?)<\/div>/i) || html.match(/class="ui-pdp-description"[^>]*>([\s\S]*?)<\/div>/i);
    if (desc) out.description = decode(desc[1]).replace(/<br\s*\/?>/gi, "\n").replace(/<[^>]+>/g, " ").trim();
  }


  // Generic fallbacks for images and description
  if (!out.description) {
    const descSelectors = [
      /class="[^"]*description[^"]*"[^>]*>([\s\S]*?)<\/div>/i,
      /id="description"[^>]*>([\s\S]*?)<\/div>/i,
      /<article[^>]*>([\s\S]*?)<\/article>/i,
    ];
    for (const re of descSelectors) {
      const match = html.match(re);
      if (match) {
        const text = decode(match[1]).replace(/<[^>]+>/g, " ").trim();
        if (text.length > 50) {
          out.description = text;
          break;
        }
      }
    }
  }

  // Force search for more images if few were found
  if (out.images.length < 10) {
    const allImgs = Array.from(html.matchAll(/<img[^>]+(?:src|data-src|data-lazy|data-zoom|data-src-hq|data-old-hires)="([^"]+\.(?:jpg|jpeg|png|webp|avif)[^"]*)"/gi))
      .map(m => m[1])
      .filter(src => {
        const s = src.toLowerCase();
        // Skip common UI elements, tracking pixels, etc.
        if (s.includes("icon") || s.includes("logo") || s.includes("banner") || 
            s.includes("avatar") || s.startsWith("data:") || s.includes("loading") ||
            s.includes("placeholder") || s.includes("pixel") || s.includes("sprite")) {
          return false;
        }
        return true;
      })
      .map(src => {
        let clean = src.replace(/\\u002f/gi, "/").replace(/\\/g, "");
        if (clean.startsWith("//")) return "https:" + clean;
        if (clean.startsWith("/")) return clean; // relative path, usually won't work without base but we'll try to filter later
        return clean;
      })
      .filter(src => src.startsWith("http"));
    
    if (allImgs.length) {
      out.images = Array.from(new Set([...out.images, ...allImgs])).slice(0, 30);
    }
  }

  // Final cleanup for images
  out.images = out.images.filter(img => img && typeof img === 'string' && img.length > 10);
  if (!out.image && out.images.length) out.image = out.images[0];

  return out;
}

async function fetchHtml(url: string): Promise<{ html: string; finalUrl: string } | { error: string }> {
  console.log(`[Extract] Fetching URL: ${url}`);
  const controller = new AbortController();
  const timeoutId = setTimeout(() => controller.abort(), 15000); // 15s timeout

  try {
    let currentUrl = url;
    let res: Response | undefined;
    for (let redirects = 0; redirects <= 5; redirects += 1) {
      if (!isAllowedPublicHttpsUrl(currentUrl)) {
        clearTimeout(timeoutId);
        return { error: "O endereço informado não é permitido." };
      }
      res = await fetch(currentUrl, {
        signal: controller.signal,
        redirect: "manual",
        headers: {
        "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
        "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3;q=0.7",
        "Accept-Language": "pt-BR,pt;q=0.9,en-US;q=0.8,en;q=0.7",
        "Cache-Control": "no-cache",
        "Pragma": "no-cache",
        "Sec-Ch-Ua": '"Chromium";v="124", "Google Chrome";v="124", "Not-A.Brand";v="99"',
        "Sec-Ch-Ua-Mobile": "?0",
        "Sec-Ch-Ua-Platform": '"Windows"',
        "Sec-Fetch-Dest": "document",
        "Sec-Fetch-Mode": "navigate",
        "Sec-Fetch-Site": "none",
        "Sec-Fetch-User": "?1",
        },
      });
      if (![301, 302, 303, 307, 308].includes(res.status)) break;
      const location = res.headers.get("location");
      if (!location || redirects === 5) {
        clearTimeout(timeoutId);
        return { error: "O site redirecionou muitas vezes." };
      }
      currentUrl = new URL(location, currentUrl).toString();
    }
    
    clearTimeout(timeoutId);
    if (!res) return { error: "Não foi possível acessar o endereço." };
    
    if (!res.ok) {
      console.error(`[Extract] Fetch failed with status ${res.status} for ${url}`);
      return { error: `Erro de conexão (${res.status}). O site pode estar bloqueando o acesso automatizado.` };
    }
    
    const html = await res.text();
    console.log(`[Extract] Successfully fetched ${html.length} bytes from ${url}`);
    return { html, finalUrl: currentUrl };
  } catch (e) {
    clearTimeout(timeoutId);
    if (e instanceof Error && e.name === "AbortError") {
       return { error: "O site demorou muito para responder. Tente novamente ou use o link direto do produto." };
    }
    console.error(`[Extract] Exception fetching ${url}:`, e);
    return { error: e instanceof Error ? e.message : "Erro de conexão desconhecido" };
  }
}

export const extractProductFromUrl = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d) => inputSchema.parse(d))
  .handler(async ({ data, context }): Promise<{ ok: true; product: ExtractedProduct } | { ok: false; error: string }> => {
    const { supabase, userId } = context;
    
    // Authoritative admin check via user_roles (no email-based bypass)
    const { data: roleRow } = await supabase
      .from("user_roles")
      .select("role")
      .eq("user_id", userId)
      .eq("role", "admin")
      .maybeSingle();
    if (!roleRow) {
      console.warn(`[Extract] Unauthorized access attempt by ${userId}`);
      return { ok: false, error: "Acesso negado: Apenas administradores podem extrair links." };
    }

    let finalUrl = data.url;
    let html = "";
    let store = detectStore(data.url);

    // Special handling for Mercado Livre to avoid 403 Forbidden
    if (store === "Mercado Livre") {
      console.log(`[Extract] Mercado Livre detected. Using official API logic for: ${data.url}`);
      try {
        // Reuse the logic from ml.functions.ts which is already robust
        const p: any = await fetchMLProduct({ data: { url: data.url } });
        return {
          ok: true,
        product: {
          title: p.title || null,
          description: p.description || null,
          image_url: p.thumbnail || (p.images?.[0] ?? null),
          images: p.images || [],
          price: p.current_price != null ? Number(p.current_price) : null,
          currency: "BRL",
          store: "Mercado Livre",
          source_url: data.url,
          final_url: p.permalink || data.url,
          original_affiliate_url: data.url,
          free_shipping: p.free_shipping ?? false,
          old_price: p.original_price != null ? Number(p.original_price) : null,
          discount_percentage: p.discount_percentage || null,
        },
        };
      } catch (e: any) {
        console.error(`[Extract] Mercado Livre API fallback failed:`, e);
        // If API fails, we still try the HTML fetch as last resort
      }
    }

    const r = await fetchHtml(data.url);
    if ("error" in r) return { ok: false, error: r.error };
    html = r.html;
    finalUrl = r.finalUrl;
    store = detectStore(finalUrl) || detectStore(data.url);
    
    console.log(`[Extract] Store detected: ${store}`);
    
    const ld = extractFromJsonLd(html);
    const sp = storeSpecific(html, store);

    const title =
      sp.title ||
      meta(html, "property", "og:title") ||
      meta(html, "name", "twitter:title") ||
      meta(html, "name", "title") ||
      ld.title ||
      html.match(/<h1[^>]*>([\s\S]*?)<\/h1>/i)?.[1]?.replace(/<[^>]+>/g, "").trim() ||
      html.match(/itemprop="name"[^>]*>([^<]+)</i)?.[1]?.trim() ||
      (html.match(/<title>([^<]+)<\/title>/i)?.[1]?.trim() ?? null);

    const description =
      sp.description ||
      meta(html, "property", "og:description") ||
      meta(html, "name", "twitter:description") ||
      meta(html, "name", "description") ||
      ld.description ||
      html.match(/itemprop="description"[^>]*>([^<]+)</i)?.[1]?.trim() ||
      null;

    const image =
      sp.image ||
      meta(html, "property", "og:image:secure_url") ||
      meta(html, "property", "og:image") ||
      meta(html, "name", "twitter:image") ||
      ld.image ||
      html.match(/itemprop="image"[^>]+src="([^"]+)"/i)?.[1] ||
      null;

    const images = Array.from(new Set([
      ...(sp.images || []),
      ...ld.images,
      ...(image ? [image] : []),
    ])).filter(Boolean);

    const priceRaw =
      meta(html, "property", "product:price:amount") ||
      meta(html, "property", "og:price:amount") ||
      meta(html, "property", "product:sale_price:amount") ||
      html.match(/itemprop="price"[^>]*content="([\d.]+)"/i)?.[1] ||
      html.match(/itemprop="price"[^>]*>([\d.,]+)/i)?.[1] ||
      null;

    const currency =
      meta(html, "property", "product:price:currency") ||
      meta(html, "property", "og:price:currency") ||
      html.match(/itemprop="priceCurrency"[^>]*content="([^"]+)"/i)?.[1] ||
      ld.currency ||
      "BRL";

    const price = sp.price ?? parsePrice(priceRaw) ?? ld.price;
    const oldPrice = sp.old_price ?? ld.old_price ?? null;
    let discount = null;
    if (!title && !price && images.length === 0) {
      console.warn(`[Extract] No data found for ${finalUrl}`);
      return { ok: false, error: "Não foi possível extrair dados automaticamente deste link. Tente um link direto do produto ou preencha manualmente." };
    }

    console.log(`[Extract] Success: ${title} - Price: ${price}`);

    return {
      ok: true,
      product: {
        title: title?.replace(/^(Produto: |Comprar |Oferta: )/i, "").slice(0, 250) ?? null,
        description: description?.slice(0, 2000) ?? null,
        image_url: image,
        images: images.slice(0, 20),
        price,
        currency,
        store,
        source_url: data.url,
        final_url: finalUrl,
        original_affiliate_url: data.url,
        free_shipping: sp.free_shipping ?? ld.free_shipping ?? false,
        old_price: oldPrice,
        discount_percentage: discount,
      },
    };
  });
