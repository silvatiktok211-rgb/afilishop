import type { SupabaseClient } from "@supabase/supabase-js";
import type { Database } from "@/integrations/supabase/types";
import { GIFT_CATALOG_BUCKET } from "@/lib/gift-publish-contract";

export type GiftCatalogRow = {
  id: string;
  name: string;
  emoji: string | null;
  image_url: string | null;
  video_url: string | null;
  cost_points: number;
  sort_order: number;
  is_active: boolean;
  created_at: string;
  updated_at: string;
};

export type GiftOperationRow = {
  id: string;
  request_id: string;
  operation: string;
  outcome: string;
  http_status: number;
  gift_id: string | null;
  gift_slug: string | null;
  version: number | null;
  object_path: string | null;
  created_at: string;
};

export type GiftAssetUpload = {
  path: string;
  bytes: ArrayBuffer;
  contentType: string;
};

export interface GiftPublisherStore {
  consumeRateLimit(windowStart: string, limit: number): Promise<number>;
  audit(entry: {
    request_id: string;
    operation: string;
    outcome: string;
    http_status: number;
    gift_id?: string | null;
    gift_slug?: string | null;
    version?: number | null;
    object_path?: string | null;
  }): Promise<void>;
  listGifts(): Promise<GiftCatalogRow[]>;
  getGift(id: string): Promise<GiftCatalogRow | null>;
  insertGift(row: any): Promise<GiftCatalogRow>;
  updateGift(id: string, row: any): Promise<GiftCatalogRow>;
  listOperations(limit: number): Promise<GiftOperationRow[]>;
  uploadAsset(upload: GiftAssetUpload): Promise<string>;
  assetUrl(path: string): string;
}

export class GiftStoreError extends Error {
  constructor(
    public readonly status: number,
    public readonly code: string,
  ) {
    super(code);
  }
}

const giftColumns = "id,name,emoji,image_url,video_url,cost_points,sort_order,is_active,created_at,updated_at";
const operationColumns = "id,request_id,operation,outcome,http_status,gift_id,gift_slug,version,object_path,created_at";

export function createGiftPublisherStore(admin: SupabaseClient<Database>): GiftPublisherStore {
  return {
    async consumeRateLimit(windowStart, limit) {
      const { data, error } = await (admin as any).rpc("consume_gift_deploy_rate_limit", {
        _window_start: windowStart,
        _limit: limit,
      });
      if (error || typeof data !== "number") throw new GiftStoreError(503, "rate_limit_unavailable");
      return data;
    },

    async audit(entry) {
      const { error } = await admin.from("gift_publication_operations").insert(entry);
      if (error) throw new GiftStoreError(503, "audit_unavailable");
    },

    async listGifts() {
      const { data, error } = await admin.from("live_gifts").select(giftColumns)
        .order("sort_order", { ascending: true }).order("created_at", { ascending: true });
      if (error) throw new GiftStoreError(503, "catalog_unavailable");
      return (data || []) as GiftCatalogRow[];
    },

    async getGift(id) {
      const { data, error } = await admin.from("live_gifts").select(giftColumns).eq("id", id).maybeSingle();
      if (error) throw new GiftStoreError(503, "catalog_unavailable");
      return (data || null) as GiftCatalogRow | null;
    },

    async insertGift(row) {
      const { data, error } = await admin.from("live_gifts").insert(row).select(giftColumns).single();
      if (error) {
        if (error.code === "23505") throw new GiftStoreError(409, "gift_already_exists");
        throw new GiftStoreError(400, "gift_insert_failed");
      }
      return data as GiftCatalogRow;
    },

    async updateGift(id, row) {
      const { data, error } = await admin.from("live_gifts").update(row).eq("id", id).select(giftColumns).maybeSingle();
      if (error) throw new GiftStoreError(400, "gift_update_failed");
      if (!data) throw new GiftStoreError(404, "gift_not_found");
      return data as GiftCatalogRow;
    },

    async listOperations(limit) {
      const { data, error } = await admin.from("gift_publication_operations").select(operationColumns)
        .order("created_at", { ascending: false }).limit(limit);
      if (error) throw new GiftStoreError(503, "operations_unavailable");
      return (data || []) as GiftOperationRow[];
    },

    assetUrl(path) {
      return admin.storage.from(GIFT_CATALOG_BUCKET).getPublicUrl(path).data.publicUrl;
    },
    async uploadAsset({ path, bytes, contentType }) {
      const { error } = await admin.storage.from(GIFT_CATALOG_BUCKET).upload(path, bytes, {
        contentType,
        cacheControl: "31536000, immutable",
        upsert: false,
      });
      if (error) {
        const status = Number((error as any).statusCode || (error as any).status || 0);
        if (status === 409 || /already exists|duplicate/i.test(error.message)) {
          throw new GiftStoreError(409, "asset_version_already_exists");
        }
        throw new GiftStoreError(400, "asset_upload_failed");
      }
      return admin.storage.from(GIFT_CATALOG_BUCKET).getPublicUrl(path).data.publicUrl;
    },
  };
}
