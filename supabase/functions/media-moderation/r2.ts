/**
 * Cloudflare R2 (S3 API) adapter. The draft bucket MUST be private and
 * distinct from the existing public playback bucket.
 * All credentials remain in the Edge Function environment, never the APK.
 */
export type R2Config = {
  accountId: string;
  accessKeyId: string;
  secretAccessKey: string;
  stagingBucket: string;
  publicBucket: string;
  publicBaseUrl: string;
};

const utf8 = (s: string) => new TextEncoder().encode(s);
const hex = (bytes: Uint8Array) => Array.from(bytes, b => b.toString(16).padStart(2, "0")).join("");
async function sha256(input: string | Uint8Array): Promise<string> {
  return hex(new Uint8Array(await crypto.subtle.digest("SHA-256", typeof input === "string" ? utf8(input) : input)));
}
async function hmac(key: Uint8Array, input: string): Promise<Uint8Array> {
  const imported = await crypto.subtle.importKey("raw", key, {name: "HMAC", hash: "SHA-256"}, false, ["sign"]);
  return new Uint8Array(await crypto.subtle.sign("HMAC", imported, utf8(input)));
}
function encodePath(path: string): string {
  if (!path || path.startsWith("/") || path.includes("\\") ||
      path.split("/").some(part => !part || part === "." || part === "..")) {
    throw new Error("invalid_r2_path");
  }
  return path.split("/").map(encodeURIComponent).join("/");
}
function endpoint(config: R2Config, bucket: string, path: string): URL {
  if (!/^[a-fA-F0-9]{32}$/.test(config.accountId) ||
      !/^[a-z0-9][a-z0-9.-]{1,62}$/.test(bucket)) throw new Error("invalid_r2_config");
  return new URL(`https://${config.accountId}.r2.cloudflarestorage.com/${bucket}/${encodePath(path)}`);
}
function validate(config: R2Config) {
  if (!config.accessKeyId || !config.secretAccessKey ||
      !config.stagingBucket || !config.publicBucket ||
      config.stagingBucket === config.publicBucket ||
      !/^https:\/\/[^/?#]+\/functions\/v1\/r2-video\?key=videos$/.test(config.publicBaseUrl)) throw new Error("invalid_r2_config");
}
async function signingKey(config: R2Config, date: string): Promise<Uint8Array> {
  const a = await hmac(utf8("AWS4" + config.secretAccessKey), date);
  const b = await hmac(a, "auto");
  const c = await hmac(b, "s3");
  return hmac(c, "aws4_request");
}
function canonicalParams(entries: [string, string][]): string {
  return entries.map(([k,v]) => [encodeURIComponent(k), encodeURIComponent(v)])
    .sort((a,b) => a[0].localeCompare(b[0]))
    .map(([k,v]) => k + "=" + v).join("&");
}
function requestDate(now = new Date()) {
  const timestamp = now.toISOString().replace(/[:-]|\.\d{3}/g, "");
  return {timestamp, date: timestamp.slice(0, 8)};
}
async function signature(config: R2Config, method: string, url: URL,
  headers: Record<string,string>, payloadHash: string, timestamp: string, date: string,
  params: string): Promise<string> {
  const keys = Object.keys(headers).sort();
  const canonicalHeaders = keys.map(k => `${k}:${headers[k].trim().replace(/\s+/g," ")}\n`).join("");
  const canonical = [method, url.pathname, params, canonicalHeaders, keys.join(";"), payloadHash].join("\n");
  const scope = `${date}/auto/s3/aws4_request`;
  const stringToSign = ["AWS4-HMAC-SHA256", timestamp, scope, await sha256(canonical)].join("\n");
  return hex(await hmac(await signingKey(config,date), stringToSign));
}

export async function presignStagePut(config: R2Config, path: string, mime: "image/jpeg" | "video/mp4", now = new Date()): Promise<string> {
  validate(config);
  if ((path.endsWith(".jpg") && mime !== "image/jpeg") ||
      (path.endsWith(".mp4") && mime !== "video/mp4") ||
      (!path.endsWith(".jpg") && !path.endsWith(".mp4"))) throw new Error("invalid_asset_mime");
  const url = endpoint(config, config.stagingBucket, path);
  const {timestamp,date} = requestDate(now);
  const credential = `${config.accessKeyId}/${date}/auto/s3/aws4_request`;
  const entries: [string,string][] = [
    ["X-Amz-Algorithm","AWS4-HMAC-SHA256"],
    ["X-Amz-Content-Sha256","UNSIGNED-PAYLOAD"],
    ["X-Amz-Credential",credential],
    ["X-Amz-Date",timestamp],
    ["X-Amz-Expires","600"],
    ["X-Amz-SignedHeaders","content-type;host"],
  ];
  const query = canonicalParams(entries);
  const sig = await signature(config,"PUT",url,{"content-type":mime,host:url.host},"UNSIGNED-PAYLOAD",timestamp,date,query);
  url.search = query + "&X-Amz-Signature=" + sig;
  return url.toString();
}
async function request(config: R2Config, bucket: string, path: string,
  method: "GET"|"PUT"|"DELETE", body?: Blob, headers: Record<string,string> = {},
  fetcher: typeof fetch = fetch): Promise<Response> {
  validate(config);
  const url = endpoint(config,bucket,path);
  const {timestamp,date} = requestDate();
  const bytes = body ? new Uint8Array(await body.arrayBuffer()) : new Uint8Array();
  const hash = await sha256(bytes);
  const canonicalHeaders: Record<string,string> = {
    host:url.host, "x-amz-content-sha256":hash, "x-amz-date":timestamp,
  };
  for (const [key,value] of Object.entries(headers)) canonicalHeaders[key.toLowerCase()] = value;
  const sig = await signature(config,method,url,canonicalHeaders,hash,timestamp,date,"");
  const scope = `${date}/auto/s3/aws4_request`;
  const signed = Object.keys(canonicalHeaders).sort().join(";");
  const outgoing: Record<string,string> = {...canonicalHeaders};
  delete outgoing.host; // fetch sets Host itself
  outgoing.authorization = `AWS4-HMAC-SHA256 Credential=${config.accessKeyId}/${scope}, SignedHeaders=${signed}, Signature=${sig}`;
  return fetcher(url.toString(), {
    method, headers:outgoing, body:body ? bytes : undefined,
    signal:AbortSignal.timeout(method === "PUT" ? 120_000 : 60_000),
  });
}
export async function downloadStage(config: R2Config, path: string, fetcher: typeof fetch = fetch): Promise<Blob> {
  const response = await request(config,config.stagingBucket,path,"GET",undefined,{},fetcher);
  if (!response.ok) throw new Error("staging_unavailable");
  const length = Number(response.headers.get("content-length"));
  if (length > 40 * 1024 * 1024) throw new Error("invalid_media");
  const result = await response.blob();
  if (result.size > 40 * 1024 * 1024) throw new Error("invalid_media");
  return result;
}
export async function promoteToPublic(config: R2Config, path: string, data: Blob,
  expectedHash: string, fetcher: typeof fetch = fetch): Promise<void> {
  // Preserve the legacy R2 object-key namespace used by r2-video and r2-delete.
  const publicKey = "videos/" + path;
  const response = await request(config,config.publicBucket,publicKey,"PUT",data,
    {"if-none-match":"*", "content-type":data.type || "application/octet-stream"},fetcher);
  if (response.ok) return;
  if (![409,412].includes(response.status)) throw new Error("public_r2_unavailable");
  // A retry after an already-completed upload must have identical bytes.
  const existing = await request(config,config.publicBucket,publicKey,"GET",undefined,{},fetcher);
  if (!existing.ok || await sha256(new Uint8Array(await existing.arrayBuffer())) !== expectedHash) {
    throw new Error("asset_changed");
  }
}
export async function deleteStage(config: R2Config, path: string, fetcher: typeof fetch = fetch): Promise<void> {
  const response = await request(config,config.stagingBucket,path,"DELETE",undefined,{},fetcher);
  if (!response.ok && response.status !== 404) throw new Error("staging_cleanup_pending");
}
export function publicMediaUrl(config: R2Config, path: string): string {
  validate(config);
  return config.publicBaseUrl.replace(/\/$/,"") + "/" + encodePath(path);
}
