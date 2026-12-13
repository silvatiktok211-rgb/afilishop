import { z } from "zod";

export const GIFT_CATALOG_BUCKET = "gift-catalog";
export const GIFT_API_BASE_PATH = "/api/public/gifts/v1";
export const GIFT_RATE_LIMIT_PER_MINUTE = 120;
export const MAX_GIFT_FILE_BYTES = 25 * 1024 * 1024;
export const MAX_GIFT_ICON_BYTES = 2 * 1024 * 1024;
export const MAX_GIFT_MANIFEST_BYTES = 32 * 1024;

export const GIFT_FILE_RULES = {
  "gift.mp4": { contentType: "video/mp4", maxBytes: MAX_GIFT_FILE_BYTES },
  "gift_lite.mp4": { contentType: "video/mp4", maxBytes: MAX_GIFT_FILE_BYTES },
  "gift.svga": { contentType: "application/octet-stream", maxBytes: MAX_GIFT_FILE_BYTES },
  "gift_lite.svga": { contentType: "application/octet-stream", maxBytes: MAX_GIFT_FILE_BYTES },
  "gift.vap.mp4": { contentType: "video/mp4", maxBytes: MAX_GIFT_FILE_BYTES },
  "gift_lite.vap.mp4": { contentType: "video/mp4", maxBytes: MAX_GIFT_FILE_BYTES },
  "icon.png": { contentType: "image/png", maxBytes: MAX_GIFT_ICON_BYTES },
  "config.json": { contentType: "application/json", maxBytes: MAX_GIFT_MANIFEST_BYTES },
} as const;

export type GiftFileName = keyof typeof GIFT_FILE_RULES;

export const giftSlugSchema = z.string().regex(/^[a-z0-9]+(?:-[a-z0-9]+)*$/).min(2).max(64);
export const giftVersionSchema = z.number().int().min(1).max(10_000);
export const sha256Schema = z.string().regex(/^[a-f0-9]{64}$/);

const relativeAssetSchema = z.string().refine(
  (value) => /^[a-z0-9][a-z0-9_.-]*$/.test(value) && !value.includes(".."),
  "Asset must be a simple file name",
);

export const giftManifestSchema = z.object({
  id: z.string().uuid(),
  name: z.string().trim().min(1).max(60),
  priceCoins: z.number().int().min(0).max(1_000_000),
  durationMs: z.number().int().min(100).max(15_000),
  type: z.string().trim().min(1).max(30),
  canvas: z.object({
    width: z.number().int().min(1).max(4096),
    height: z.number().int().min(1).max(4096),
  }).strict(),
  area: z.string().trim().min(1).max(30),
  hasAudio: z.boolean(),
  version: giftVersionSchema,
  animation: relativeAssetSchema,
  lite: relativeAssetSchema.optional(),
  peakStartMs: z.number().int().min(0).max(15_000).optional(),
  peakEndMs: z.number().int().min(0).max(15_000).optional(),
  sha256: z.record(z.string(), sha256Schema),
}).passthrough();

export type GiftManifest = z.infer<typeof giftManifestSchema>;

export const giftRegistrationSchema = z.object({
  id: z.string().uuid(),
  slug: giftSlugSchema,
  name: z.string().trim().min(1).max(60),
  costPoints: z.number().int().min(0).max(1_000_000),
  sortOrder: z.number().int().min(0).max(9999).default(0),
  emoji: z.string().max(8).nullable().optional(),
  version: giftVersionSchema,
  manifestUrl: z.string().url().max(1000),
  iconUrl: z.string().url().max(1000),
  animationUrl: z.string().url().max(1000),
}).strict();

export const giftPatchSchema = z.object({
  name: z.string().trim().min(1).max(60).optional(),
  costPoints: z.number().int().min(0).max(1_000_000).optional(),
  sortOrder: z.number().int().min(0).max(9999).optional(),
  emoji: z.string().max(8).nullable().optional(),
  slug: giftSlugSchema.optional(),
  version: giftVersionSchema.optional(),
  manifestUrl: z.string().url().max(1000).optional(),
  iconUrl: z.string().url().max(1000).optional(),
  animationUrl: z.string().url().max(1000).optional(),
}).strict().refine((value) => Object.keys(value).length > 0, "Empty patch");

export type GiftRegistration = z.infer<typeof giftRegistrationSchema>;

export function isGiftFileName(value: string): value is GiftFileName {
  return Object.hasOwn(GIFT_FILE_RULES, value);
}

export function giftObjectPath(slug: string, version: number, fileName: string) {
  return `gifts/${slug}/v${version}/${fileName}`;
}

export function expectedGiftUrlPath(slug: string, version: number, fileName: string) {
  return `/storage/v1/object/public/${GIFT_CATALOG_BUCKET}/${giftObjectPath(slug, version, fileName)}`;
}

export function assertGiftAssetUrl(urlValue: string, slug: string, version: number, fileName: string) {
  const url = new URL(urlValue);
  if (url.protocol !== "https:" || url.username || url.password || url.search || url.hash) {
    throw new Error("invalid_asset_url");
  }
  if (url.pathname !== expectedGiftUrlPath(slug, version, fileName)) {
    throw new Error("asset_url_mismatch");
  }
  return url;
}

export function manifestAssetNames(manifest: GiftManifest): GiftFileName[] {
  const names: GiftFileName[] = ["icon.png", manifest.animation as GiftFileName];
  if (manifest.lite) names.push(manifest.lite as GiftFileName);
  return [...new Set(names)];
}

export function validateGiftManifest(input: unknown, expected?: { id?: string; version?: number }) {
  const manifest = giftManifestSchema.parse(input);
  if (expected?.id && manifest.id !== expected.id) throw new Error("manifest_id_mismatch");
  if (expected?.version && manifest.version !== expected.version) throw new Error("manifest_version_mismatch");
  const primary = ["gift.mp4", "gift.vap.mp4", "gift.svga"];
  const lite = ["gift_lite.mp4", "gift_lite.vap.mp4", "gift_lite.svga"];
  if (!primary.includes(manifest.animation) || (manifest.lite && !lite.includes(manifest.lite))) throw new Error("unsupported_manifest_asset");
  if (manifest.lite && manifest.lite !== manifest.animation.replace("gift.", "gift_lite.")) throw new Error("invalid_lite_format");
  if (!["pequeno", "medio", "grande", "premium"].includes(manifest.type) || !["inferior", "centro", "tela_inteira"].includes(manifest.area)) throw new Error("invalid_gift_layout");
  if (manifest.type === "grande" && manifest.area !== "inferior" || manifest.area === "tela_inteira" && manifest.type !== "premium") throw new Error("invalid_gift_layout");
  if (manifest.durationMs < 300 || manifest.canvas.width > 2160 || manifest.canvas.height > 2160) throw new Error("invalid_gift_dimensions");
  if (manifest.animation === "gift.mp4" && (manifest.durationMs < 1000 || manifest.area !== "inferior" || !["grande", "premium"].includes(manifest.type) || manifest.canvas.width < 360 || manifest.canvas.height < 360 || manifest.canvas.width > 1920 || manifest.canvas.height > 1920)) throw new Error("invalid_cinematic_layout");
  const peakStart = manifest.peakStartMs ?? Math.floor(manifest.durationMs / 4);
  const peakEnd = manifest.peakEndMs ?? Math.floor(manifest.durationMs * 3 / 4);
  if (peakStart < 0 || peakEnd <= peakStart || peakEnd > manifest.durationMs) throw new Error("invalid_peak");
  if (Object.keys(manifest.sha256).length !== manifestAssetNames(manifest).length) throw new Error("unexpected_asset_hash");
  for (const fileName of manifestAssetNames(manifest)) {
    if (!isGiftFileName(fileName)) throw new Error("unsupported_manifest_asset");
    if (!manifest.sha256[fileName]) throw new Error("missing_asset_hash");
  }
  return manifest;
}

export function safeErrorCode(error: unknown, fallback = "invalid_request") {
  if (error instanceof z.ZodError) return "invalid_payload";
  if (error instanceof Error && /^[a-z0-9_]{2,60}$/.test(error.message)) return error.message;
  return fallback;
}
