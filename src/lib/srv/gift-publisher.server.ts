import { createHash, timingSafeEqual } from "node:crypto";
import { z } from "zod";
import {
  GIFT_API_BASE_PATH,
  GIFT_FILE_RULES,
  GIFT_RATE_LIMIT_PER_MINUTE,
  MAX_GIFT_FILE_BYTES,
  assertGiftAssetUrl,
  expectedGiftUrlPath,
  giftObjectPath,
  giftPatchSchema,
  giftRegistrationSchema,
  isGiftFileName,
  manifestAssetNames,
  safeErrorCode,
  sha256Schema,
  validateGiftManifest,
  type GiftManifest,
} from "@/lib/gift-publish-contract";
import {
  GiftStoreError,
  type GiftCatalogRow,
  type GiftPublisherStore,
} from "@/lib/srv/gift-publisher-store.server";

type Environment = Record<string, string | undefined>;
type AuditMetadata = {
  operation: string;
  gift_id?: string | null;
  gift_slug?: string | null;
  version?: number | null;
  object_path?: string | null;
};
type RoutedResult = { response: Response; audit: AuditMetadata };

const noStoreHeaders = {
  "cache-control": "no-store",
  "x-content-type-options": "nosniff",
};

function json(status: number, body: unknown, requestId: string, extraHeaders?: Record<string, string>) {
  return Response.json(body, {
    status,
    headers: { ...noStoreHeaders, "x-request-id": requestId, ...extraHeaders },
  });
}

function tokenMatches(received: string, expected: string) {
  const left = createHash("sha256").update(received).digest();
  const right = createHash("sha256").update(expected).digest();
  return timingSafeEqual(left, right);
}

function routePath(request: Request) {
  const pathname = new URL(request.url).pathname;
  if (!pathname.startsWith(GIFT_API_BASE_PATH)) return "";
  return pathname.slice(GIFT_API_BASE_PATH.length).replace(/^\/+|\/+$/g, "");
}

async function readJson(request: Request) {
  const length = Number(request.headers.get("content-length") || 0);
  if (length > 64 * 1024) throw new GiftStoreError(413, "payload_too_large");
  try {
    return await request.json();
  } catch {
    throw new GiftStoreError(400, "invalid_json");
  }
}

function giftResponse(gift: GiftCatalogRow) {
  return {
    id: gift.id,
    name: gift.name,
    emoji: gift.emoji,
    iconUrl: gift.image_url,
    manifestUrl: gift.video_url,
    costPoints: gift.cost_points,
    sortOrder: gift.sort_order,
    isActive: gift.is_active,
    createdAt: gift.created_at,
    updatedAt: gift.updated_at,
  };
}

function validateAnimationUrl(urlValue: string, slug: string, version: number, store: GiftPublisherStore) {
  const url = new URL(urlValue);
  const prefix = expectedGiftUrlPath(slug, version, "").replace(/\/$/, "/");
  if (url.protocol !== "https:" || url.username || url.password || url.search || url.hash || !url.pathname.startsWith(prefix)) {
    throw new GiftStoreError(400, "asset_url_mismatch");
  }
  const fileName = url.pathname.slice(prefix.length);
  if (!isGiftFileName(fileName) || fileName === "icon.png" || fileName === "config.json") {
    throw new GiftStoreError(400, "invalid_animation_url");
  }
  assertCanonicalAssetUrl(store, urlValue, slug, version, fileName);
}

function assertCanonicalAssetUrl(store: GiftPublisherStore, value: string, slug: string, version: number, name: string) {
  const url = assertGiftAssetUrl(value, slug, version, name);
  // Never fetch caller-selected origins. The URL must match this project's own storage.
  if (url.href !== new URL(store.assetUrl(giftObjectPath(slug, version, name))).href) {
    throw new GiftStoreError(400, "asset_origin_mismatch");
  }
}

function validateRegistrationUrls(data: {
  slug: string;
  version: number;
  manifestUrl: string;
  iconUrl: string;
  animationUrl: string;
}, store: GiftPublisherStore) {
  try {
    assertCanonicalAssetUrl(store, data.manifestUrl, data.slug, data.version, "config.json");
    assertCanonicalAssetUrl(store, data.iconUrl, data.slug, data.version, "icon.png");
    validateAnimationUrl(data.animationUrl, data.slug, data.version, store);
  } catch (error) {
    if (error instanceof GiftStoreError) throw error;
    throw new GiftStoreError(400, safeErrorCode(error, "invalid_asset_url"));
  }
}

async function uploadAsset(request: Request, store: GiftPublisherStore, requestId: string): Promise<RoutedResult> {
  const length = Number(request.headers.get("content-length") || 0);
  if (length > MAX_GIFT_FILE_BYTES + 1024 * 1024) throw new GiftStoreError(413, "payload_too_large");
  let form: FormData;
  try {
    form = await request.formData();
  } catch {
    throw new GiftStoreError(400, "invalid_multipart");
  }
  const slug = z.string().regex(/^[a-z0-9]+(?:-[a-z0-9]+)*$/).min(2).max(64).parse(form.get("slug"));
  const version = z.coerce.number().int().min(1).max(10_000).parse(form.get("version"));
  const expectedHash = sha256Schema.parse(String(form.get("sha256") || "").toLowerCase());
  const file = form.get("file");
  if (!(file instanceof File)) throw new GiftStoreError(400, "file_required");
  if (!isGiftFileName(file.name)) throw new GiftStoreError(400, "unsupported_file_name");
  const rule = GIFT_FILE_RULES[file.name];
  if (file.size <= 0 || file.size > rule.maxBytes) throw new GiftStoreError(413, "invalid_file_size");
  const bytes = await file.arrayBuffer();
  const actualHash = createHash("sha256").update(new Uint8Array(bytes)).digest("hex");
  if (actualHash !== expectedHash) throw new GiftStoreError(400, "sha256_mismatch");
  if (file.name === "config.json") {
    let manifest: unknown;
    try {
      manifest = JSON.parse(new TextDecoder().decode(bytes));
    } catch {
      throw new GiftStoreError(400, "invalid_manifest_json");
    }
    try {
      validateGiftManifest(manifest, { version });
    } catch (error) {
      throw new GiftStoreError(400, safeErrorCode(error, "invalid_manifest"));
    }
  }
  const path = giftObjectPath(slug, version, file.name);
  const url = await store.uploadAsset({ path, bytes, contentType: rule.contentType });
  return {
    response: json(201, {
      ok: true,
      asset: { path, url, fileName: file.name, bytes: file.size, sha256: actualHash },
    }, requestId),
    audit: { operation: "upload_asset", gift_slug: slug, version, object_path: path },
  };
}

async function registerGift(request: Request, store: GiftPublisherStore, requestId: string): Promise<RoutedResult> {
  const parsed = giftRegistrationSchema.parse(await readJson(request));
  validateRegistrationUrls(parsed, store);
  if (await store.getGift(parsed.id)) throw new GiftStoreError(409, "gift_already_exists");
  const gift = await store.insertGift({
    id: parsed.id,
    name: parsed.name,
    emoji: parsed.emoji ?? "🎁",
    image_url: parsed.iconUrl,
    video_url: parsed.manifestUrl,
    cost_points: parsed.costPoints,
    sort_order: parsed.sortOrder,
    is_active: false,
  });
  return {
    response: json(201, { ok: true, gift: giftResponse(gift), publicationState: "inactive" }, requestId),
    audit: { operation: "register_gift", gift_id: gift.id, gift_slug: parsed.slug, version: parsed.version },
  };
}

async function patchGift(id: string, request: Request, store: GiftPublisherStore, requestId: string): Promise<RoutedResult> {
  const parsed = giftPatchSchema.parse(await readJson(request));
  const existing = await store.getGift(id);
  if (!existing) throw new GiftStoreError(404, "gift_not_found");
  const assetKeys = ["slug", "version", "manifestUrl", "iconUrl", "animationUrl"] as const;
  const suppliedAssetKeys = assetKeys.filter((key) => parsed[key] !== undefined);
  if (suppliedAssetKeys.length > 0 && suppliedAssetKeys.length !== assetKeys.length) {
    throw new GiftStoreError(400, "incomplete_asset_update");
  }
  const update: Record<string, unknown> = { updated_at: new Date().toISOString() };
  if (parsed.name !== undefined) update.name = parsed.name;
  if (parsed.costPoints !== undefined) update.cost_points = parsed.costPoints;
  if (parsed.sortOrder !== undefined) update.sort_order = parsed.sortOrder;
  if (parsed.emoji !== undefined) update.emoji = parsed.emoji;
  let slug: string | undefined;
  let version: number | undefined;
  if (suppliedAssetKeys.length === assetKeys.length) {
    const assets = parsed as typeof parsed & {
      slug: string;
      version: number;
      manifestUrl: string;
      iconUrl: string;
      animationUrl: string;
    };
    validateRegistrationUrls(assets, store);
    slug = assets.slug;
    version = assets.version;
    update.video_url = assets.manifestUrl;
    update.image_url = assets.iconUrl;
  }
  if (suppliedAssetKeys.length > 0 || parsed.name !== undefined || parsed.costPoints !== undefined) {
    update.is_active = false;
  }
  const gift = await store.updateGift(id, update);
  return {
    response: json(200, { ok: true, gift: giftResponse(gift) }, requestId),
    audit: { operation: "update_gift", gift_id: id, gift_slug: slug, version },
  };
}

async function readLimited(response: Response, maxBytes: number) {
  if (!response.ok) throw new GiftStoreError(409, "asset_not_available");
  const declared = Number(response.headers.get("content-length") || 0);
  if (declared > maxBytes) throw new GiftStoreError(409, "asset_too_large");
  if (!response.body) throw new GiftStoreError(409, "invalid_asset_size");
  const reader = response.body.getReader();
  const chunks: Uint8Array[] = [];
  let total = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      total += value.byteLength;
      if (total > maxBytes) {
        await reader.cancel();
        throw new GiftStoreError(409, "asset_too_large");
      }
      chunks.push(value);
    }
  } finally { reader.releaseLock(); }
  if (!total) throw new GiftStoreError(409, "invalid_asset_size");
  const bytes = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) { bytes.set(chunk, offset); offset += chunk.byteLength; }
  return bytes.buffer;
}

async function fetchAsset(fetcher: typeof fetch, url: string, maxBytes: number, accept: string) {
  let response: Response;
  try {
    response = await fetcher(url, {
      redirect: "manual",
      signal: AbortSignal.timeout(20_000),
      headers: { accept },
      cache: "no-store",
    });
  } catch {
    throw new GiftStoreError(409, "asset_not_available");
  }
  if (response.status >= 300 && response.status < 400) throw new GiftStoreError(409, "asset_redirect_rejected");
  return readLimited(response, maxBytes);
}

function giftLocation(gift: GiftCatalogRow, store: GiftPublisherStore) {
  if (!gift.video_url || !gift.image_url) throw new GiftStoreError(409, "manifest_or_icon_missing");
  const url = new URL(gift.video_url);
  const match = url.pathname.match(/\/gift-catalog\/gifts\/([a-z0-9-]+)\/v(\d+)\/config\.json$/);
  if (!match?.[1] || !match[2]) throw new GiftStoreError(409, "invalid_catalog_location");
  const slug = match[1];
  const version = Number(match[2]);
  assertCanonicalAssetUrl(store, gift.video_url, slug, version, "config.json");
  assertCanonicalAssetUrl(store, gift.image_url, slug, version, "icon.png");
  return { slug, version, manifestUrl: gift.video_url };
}

async function activateGift(id: string, store: GiftPublisherStore, fetcher: typeof fetch, requestId: string): Promise<RoutedResult> {
  const gift = await store.getGift(id);
  if (!gift) throw new GiftStoreError(404, "gift_not_found");
  let location: { slug: string; version: number; manifestUrl: string } | undefined;
  try {
    location = giftLocation(gift, store);
    const manifestBytes = await fetchAsset(fetcher, location.manifestUrl, GIFT_FILE_RULES["config.json"].maxBytes, "application/json");
    let rawManifest: unknown;
    try {
      rawManifest = JSON.parse(new TextDecoder().decode(manifestBytes));
    } catch {
      throw new GiftStoreError(409, "invalid_manifest_json");
    }
    const manifest = validateGiftManifest(rawManifest, { id: gift.id, version: location.version }) as GiftManifest;
    if (manifest.name !== gift.name) throw new GiftStoreError(409, "manifest_name_mismatch");
    if (manifest.priceCoins !== gift.cost_points) throw new GiftStoreError(409, "manifest_price_mismatch");
    const verified = [];
    for (const fileName of manifestAssetNames(manifest)) {
      const url = new URL(fileName, location.manifestUrl);
      if (url.origin !== new URL(location.manifestUrl).origin || url.pathname !== expectedGiftUrlPath(location.slug, location.version, fileName)) {
        throw new GiftStoreError(409, "manifest_asset_outside_version");
      }
      const bytes = await fetchAsset(fetcher, url.toString(), GIFT_FILE_RULES[fileName].maxBytes, "application/octet-stream");
      const actualHash = createHash("sha256").update(new Uint8Array(bytes)).digest("hex");
      if (actualHash !== manifest.sha256[fileName]) throw new GiftStoreError(409, "asset_hash_mismatch");
      verified.push({ fileName, bytes: bytes.byteLength, sha256: actualHash });
    }
    const active = await store.updateGift(id, { is_active: true, updated_at: new Date().toISOString() });
    return {
      response: json(200, { ok: true, gift: giftResponse(active), publicationState: "active", verified }, requestId),
      audit: { operation: "activate_gift", gift_id: id, gift_slug: location.slug, version: location.version },
    };
  } catch (error) {
    if (gift.is_active) {
      try {
        await store.updateGift(id, { is_active: false, updated_at: new Date().toISOString() });
      } catch {
        // The original verification error remains the safe response.
      }
    }
    if (error instanceof GiftStoreError) throw error;
    throw new GiftStoreError(409, safeErrorCode(error, "activation_verification_failed"));
  }
}

async function deactivateGift(id: string, store: GiftPublisherStore, requestId: string): Promise<RoutedResult> {
  if (!(await store.getGift(id))) throw new GiftStoreError(404, "gift_not_found");
  const gift = await store.updateGift(id, { is_active: false, updated_at: new Date().toISOString() });
  return {
    response: json(200, { ok: true, gift: giftResponse(gift), publicationState: "inactive" }, requestId),
    audit: { operation: "deactivate_gift", gift_id: id },
  };
}

export async function handleGiftPublisherRequest(
  request: Request,
  env: Environment,
  store: GiftPublisherStore,
  fetcher: typeof fetch = fetch,
): Promise<Response> {
  const requestId = crypto.randomUUID();
  let audit: AuditMetadata = { operation: "unknown" };
  try {
    const expectedToken = env.AFILISHOP_GIFTS_DEPLOY_TOKEN;
    if (!expectedToken) return json(503, { ok: false, error: "publisher_not_configured" }, requestId);
    const authorization = request.headers.get("authorization") || "";
    const receivedToken = authorization.startsWith("Bearer ") ? authorization.slice(7) : "";
    if (!receivedToken || !tokenMatches(receivedToken, expectedToken)) {
      return json(401, { ok: false, error: "unauthorized" }, requestId, { "www-authenticate": "Bearer" });
    }
    const windowStart = new Date(Math.floor(Date.now() / 60_000) * 60_000).toISOString();
    const count = await store.consumeRateLimit(windowStart, GIFT_RATE_LIMIT_PER_MINUTE);
    if (count > GIFT_RATE_LIMIT_PER_MINUTE) {
      return json(429, { ok: false, error: "rate_limit_exceeded" }, requestId, { "retry-after": "60" });
    }

    const path = routePath(request);
    let result: RoutedResult;
    if (request.method === "GET" && path === "catalog") {
      const [gifts, operations] = await Promise.all([store.listGifts(), store.listOperations(200)]);
      const latest = new Map<string, (typeof operations)[number]>();
      for (const operation of operations) {
        if (operation.gift_id && !latest.has(operation.gift_id)) latest.set(operation.gift_id, operation);
      }
      result = {
        response: json(200, {
          ok: true,
          gifts: gifts.map((gift) => ({ ...giftResponse(gift), lastPublicationOperation: latest.get(gift.id) || null })),
        }, requestId),
        audit: { operation: "read_catalog" },
      };
    } else if (request.method === "GET" && path === "operations") {
      const rawLimit = new URL(request.url).searchParams.get("limit") || "50";
      const limit = z.coerce.number().int().min(1).max(100).parse(rawLimit);
      result = {
        response: json(200, { ok: true, operations: await store.listOperations(limit) }, requestId),
        audit: { operation: "read_operations" },
      };
    } else if (request.method === "POST" && path === "assets") {
      result = await uploadAsset(request, store, requestId);
    } else if (request.method === "POST" && path === "gifts") {
      result = await registerGift(request, store, requestId);
    } else {
      const match = path.match(/^gifts\/([0-9a-f-]{36})(?:\/(activate|deactivate))?$/i);
      if (!match?.[1] || !z.string().uuid().safeParse(match[1]).success) {
        throw new GiftStoreError(404, "endpoint_not_found");
      }
      const id = match[1];
      if (request.method === "PATCH" && !match[2]) result = await patchGift(id, request, store, requestId);
      else if (request.method === "POST" && match[2] === "activate") result = await activateGift(id, store, fetcher, requestId);
      else if (request.method === "POST" && match[2] === "deactivate") result = await deactivateGift(id, store, requestId);
      else throw new GiftStoreError(404, "endpoint_not_found");
    }
    audit = result.audit;
    await store.audit({
      request_id: requestId,
      operation: audit.operation,
      outcome: "success",
      http_status: result.response.status,
      gift_id: audit.gift_id,
      gift_slug: audit.gift_slug,
      version: audit.version,
      object_path: audit.object_path,
    });
    return result.response;
  } catch (error) {
    const status = error instanceof GiftStoreError ? error.status : error instanceof z.ZodError ? 400 : 400;
    const code = error instanceof GiftStoreError ? error.code : safeErrorCode(error);
    if (audit.operation !== "unknown") {
      try {
        await store.audit({
          request_id: requestId,
          operation: audit.operation,
          outcome: "failure",
          http_status: status,
          gift_id: audit.gift_id,
          gift_slug: audit.gift_slug,
          version: audit.version,
          object_path: audit.object_path,
        });
      } catch {
        // Audit failures never reveal upstream details to the caller.
      }
    }
    return json(status, { ok: false, error: code }, requestId);
  }
}
