// Private Node 22+ worker. No public HTTP listener, no automatic enforcement.
// Run on a dedicated FFmpeg-capable host, not inside Lovable's edge runtime.
// Never put the service-role key or the Cloudflare token in the APK.
import { createHash } from "node:crypto";
import { execFile } from "node:child_process";
import { promisify } from "node:util";
import { mkdtemp, writeFile, rm } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { pathToFileURL } from "node:url";
import { createSecondaryQueueDB, runOneSecondaryJob } from "../src/lib/srv/secondary-review-queue.server.ts";
import { createSecondaryGateway, RUNNER_ENDPOINT, GatewayCheckFailure } from "../src/lib/srv/secondary-review-gateway-client.server.ts";
import type { LeasedReviewJob } from "../src/lib/srv/secondary-review-queue.server.ts";
import { POLICY_VERSION } from "../src/lib/srv/cloudflare-secondary-moderation.server.ts";
import { inspectClefFrame, confirmedSyntheticDigest } from "../src/lib/srv/clef-visual-pilot.server.ts";

const exec = promisify(execFile);
const DB = "https://mdfmqslxlpwjczleyfjn.supabase.co";
const BRIDGE = "https://yizrvkcocqvpjjtuqqms.supabase.co";
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const MAX_BYTES = 64 * 1024 * 1024;
const hash = (bytes: Uint8Array | string) => createHash("sha256").update(bytes).digest("hex");
type Row = { id: string; user_id: string; video_url: string; is_active: boolean; moderation_disabled: boolean };
type Media = { url: string; kind: "video" | "image" };
type Config = { serviceKey?: string; runnerEndpoint?: string; runnerSecret?: string; storageOrigin: string; aiAccount: string; aiToken: string };

export function mediaSources(row: Row): Media[] {
  if (!UUID.test(row.id) || !UUID.test(row.user_id) || row.is_active !== true || row.moderation_disabled !== false) throw Error("unavailable_video");
  const u = new URL(row.video_url);
  if (u.username || u.password || u.hash || u.protocol !== "https:") throw Error("invalid_media_url");
  let key: string;
  if (u.origin === BRIDGE && u.pathname === "/functions/v1/r2-video") {
    if ([...u.searchParams].length !== 1 || !u.searchParams.has("key")) throw Error("invalid_media_url");
    key = u.searchParams.get("key") ?? "";
  } else if (u.origin === DB && u.pathname.startsWith("/storage/v1/object/public/videos/") && !u.search) {
    key = "videos/" + decodeURIComponent(u.pathname.slice("/storage/v1/object/public/videos/".length));
  } else throw Error("unapproved_media_origin");
  if (!key.startsWith("videos/" + row.user_id + "/") || !/^[a-zA-Z0-9._/-]+$/.test(key) ||
      key.split("/").some(x => !x || x === "." || x === "..")) throw Error("invalid_media_key");
  const parts = key.split("/");
  const album = /^photos-v1-([1-9]|[12][0-9]|3[0-5])-([0-9a-f-]{36})$/.exec(parts.at(-2) ?? "");
  const toUrl = (k: string) => u.origin === BRIDGE
    ? BRIDGE + "/functions/v1/r2-video?key=" + k
    : DB + "/storage/v1/object/public/" + k;
  if (album) {
    if (parts.length !== 5 || parts[2] !== "posts" || parts.at(-1) !== "video.mp4" ||
        !UUID.test(album[2]) || album[2] !== row.id) throw Error("invalid_album");
    const base = parts.slice(0,-1).join("/");
    return [{url:toUrl(key),kind:"video"}, ...Array.from({length:Number(album[1])},(_,i)=>({url:toUrl(base+"/"+(i+1)+".jpg"),kind:"image" as const}))];
  }
  if (/\.(jpg|jpeg|png|webp)$/i.test(key)) return [{url:toUrl(key),kind:"image"}];
  if (!/\.(mp4|mov|webm)$/i.test(key)) throw Error("unsupported_media");
  return [{url:toUrl(key),kind:"video"}];
}

async function download(source: Media, remaining: number, cfg: Config, fetcher: typeof fetch): Promise<Uint8Array> {
  const signal = AbortSignal.timeout(45_000);
  let res = await fetcher(source.url,{redirect:"manual",signal});
  if ([301,302,303,307,308].includes(res.status)) {
    const location = res.headers.get("location");
    await res.body?.cancel();
    if (!location || !source.url.startsWith(BRIDGE+"/")) throw Error("unexpected_redirect");
    const target = new URL(location);
    if (target.origin !== cfg.storageOrigin || target.username || target.password || target.hash) throw Error("unapproved_storage_redirect");
    res = await fetcher(target,{redirect:"error",signal});
  }
  if (res.status !== 200 || !res.body) throw Error("media_unavailable");
  const length = Number(res.headers.get("content-length"));
  if (length > remaining) { await res.body.cancel(); throw Error("media_too_large"); }
  const reader = res.body.getReader(), chunks: Uint8Array[] = [];
  let size=0;
  try {
    for (;;) {
      const {done,value}=await reader.read();
      if(done)break;
      size+=value.length;
      if(size>remaining)throw Error("media_too_large");
      chunks.push(value);
    }
  } finally { await reader.cancel().catch(()=>{}); }
  if(size<12)throw Error("invalid_media");
  return Buffer.concat(chunks,size);
}

export function assetDigest(bytes: Uint8Array[]): string {
  if (!bytes.length) throw Error("empty_asset");
  // A photo album binds the fallback MP4 AND every JPEG in canonical order.
  return bytes.length===1 ? hash(bytes[0]) : hash("afilishop-album-v1\n"+bytes.map(hash).join("\n"));
}
export function sampleIndices(total: number, limit: number): number[] {
  if (!Number.isInteger(total)||total<1||!Number.isInteger(limit)||limit<1||limit>5) throw Error("invalid_sample");
  const n=Math.min(total,limit);
  return Array.from({length:n},(_,i)=>Math.floor((i+0.5)*total/n));
}

async function decode(bytes: Uint8Array, kind: Media["kind"], count: number): Promise<Uint8Array[]> {
  const dir=await mkdtemp(join(tmpdir(),"afilishop-review-"));
  try {
    const file=join(dir,"input");
    await writeFile(file,bytes,{mode:0o600});
    // Local files only; no remote protocols, stdin, or user shell arguments.
    // Restrict demuxers as well as protocols: an uploaded playlist must not
    // make FFmpeg read arbitrary files or remote URLs.
    const ascii=(start:number,end:number)=>Buffer.from(bytes.subarray(start,end)).toString("ascii");
    const format=kind==="image"
      ? (bytes[0]===255&&bytes[1]===216 ? "jpeg_pipe"
        : ascii(1,4)==="PNG"&&bytes[0]===137 ? "png_pipe"
        : ascii(0,4)==="RIFF"&&ascii(8,12)==="WEBP" ? "webp_pipe" : "")
      : (ascii(4,8)==="ftyp" ? "mov"
        : bytes[0]===0x1a&&bytes[1]===0x45&&bytes[2]===0xdf&&bytes[3]===0xa3 ? "matroska" : "");
    if(!format)throw Error("unsupported_media_format");
    const common=["-v","error","-protocol_whitelist","file,pipe","-max_alloc","134217728","-f",format];
    const times: number[]=[];
    if(kind==="image")times.push(0);
    else {
      const {stdout}=await exec("ffprobe",[...common,"-show_entries","format=duration","-of","default=noprint_wrappers=1:nokey=1",file],{timeout:10000,maxBuffer:4096});
      const duration=Number(stdout.trim());
      if(!Number.isFinite(duration)||duration<=0||duration>3600)throw Error("invalid_duration");
      for(let i=0;i<count;i++)times.push(duration*(i+0.5)/count);
    }
    const result: Uint8Array[]=[];
    async function extract(time:number){
      const {stdout}=await exec("ffmpeg",["-nostdin",...common,"-threads","1","-ss",String(time),"-i",file,
        "-map","0:v:0","-an","-sn","-dn","-frames:v","1","-vf","scale=512:512:force_original_aspect_ratio=decrease",
        "-c:v","mjpeg","-q:v","5","-threads","1","-f","image2pipe","pipe:1"],
        {encoding:"buffer",timeout:15000,maxBuffer:512000});
      if(stdout.length<4||stdout[0]!==255||stdout[1]!==216||stdout.at(-2)!==255||stdout.at(-1)!==217)throw Error("invalid_frame");
      return stdout;
    }
    // Keep reservations sequential. Only local decoding overlaps. Wait for both
    // processes before cleanup, including when one timestamp fails.
    for(let start=0;start<times.length;start+=2){
      const batch=await Promise.allSettled(times.slice(start,start+2).map(extract));
      for(const frame of batch){
        if(frame.status==="rejected")throw frame.reason;
        result.push(frame.value);
      }
    }
    return result;
  } finally { await rm(dir,{recursive:true,force:true}); }
}

export function createWorker(cfg: Config, fetcher: typeof fetch=fetch) {
  if(!cfg.aiToken||!/^[a-f0-9]{32}$/i.test(cfg.aiAccount)||
     !/^https:\/\/[a-f0-9]{32}\.r2\.cloudflarestorage\.com$/.test(cfg.storageOrigin))throw Error("invalid_worker_config");
  const gateway=cfg.runnerEndpoint!==undefined||cfg.runnerSecret!==undefined ? createSecondaryGateway(cfg.runnerEndpoint??RUNNER_ENDPOINT,cfg.runnerSecret??"",fetcher) : undefined;
  if(!gateway&&!cfg.serviceKey)throw Error("invalid_worker_config");
  const db=gateway??createSecondaryQueueDB({url:DB,serviceKey:cfg.serviceKey!},fetcher);
  const headers={apikey:cfg.serviceKey,Authorization:"Bearer "+cfg.serviceKey,"Content-Type":"application/json"};
  async function rest(path:string,init:RequestInit={}){
    if(gateway||!cfg.serviceKey)throw Error("direct_db_disabled");
    const res=await fetcher(DB+"/rest/v1/"+path,{...init,headers:{...headers,...init.headers},redirect:"error",signal:AbortSignal.timeout(10000)});
    if(!res.ok)throw Error("database_request_failed");
    return res;
  }
  async function row(id:string,job?:LeasedReviewJob):Promise<Row>{
    if(gateway){if(!job||job.video_id!==id)throw Error("lease_required");return gateway.getVideo(job);}
    if(!UUID.test(id))throw Error("invalid_id");
    const data=await (await rest("social_videos?select=id,user_id,video_url,is_active,moderation_disabled&id=eq."+id+"&limit=1")).json();
    if(!Array.isArray(data)||data.length!==1||data[0].id!==id)throw Error("video_not_found");
    return data[0];
  }
  async function load(id:string,job?:LeasedReviewJob){return loadRow(await row(id,job));}
  async function loadRow(r:Row){
    const sources=mediaSources(r), bytes:Uint8Array[]=[];
    let remaining=MAX_BYTES;
    const deadline=Date.now()+180_000;
    for(const s of sources){if(Date.now()>deadline)throw Error("media_fetch_deadline");const b=await download(s,remaining,cfg,fetcher);remaining-=b.length;bytes.push(b);}
    return {r,sources,bytes,digest:assetDigest(bytes)};
  }
  return {
    // Explicit trusted operator input only. Reuse the SAME evidence UUID when retrying.
    // No public app endpoint may supply an evidence revision or verdict.
    async enqueue(id:string,evidence:string,priority:1|2) {
      if(gateway)throw Error("enqueue_requires_trusted_internal_producer");
      if(!UUID.test(evidence)||(priority!==1&&priority!==2))throw Error("invalid_evidence");
      const a=await load(id);
      const existing=await (await rest("secondary_ai_review_jobs?select=id&video_id=eq."+id+"&asset_sha256=eq."+a.digest+"&policy_version=eq."+POLICY_VERSION+"&evidence_revision=eq."+evidence+"&limit=1")).json();
      if(Array.isArray(existing)&&existing.length)return "already_enqueued";
      await rest("secondary_ai_review_jobs?on_conflict=video_id,asset_sha256,policy_version,evidence_revision",{
        method:"POST",headers:{Prefer:"resolution=ignore-duplicates,return=minimal"},
        body:JSON.stringify({video_id:id,asset_sha256:a.digest,policy_version:POLICY_VERSION,evidence_revision:evidence,priority,frame_count:priority===2?5:3})
      });
      return "enqueued";
    },
    async preparePilot(){
      if(!gateway)throw Error("gateway_required");
      if(!(await gateway.check()).enabled)return "disabled";
      const source=await gateway.pilotSource();
      if(!source)return "no_new_pilot";
      const a=await loadRow(source);
      const current=await gateway.pilotSource();
      if(!current||current.id!==source.id||current.video_url!==source.video_url||current.user_id!==source.user_id)throw Error("pilot_source_changed");
      await gateway.pilotEnqueue(source.id,a.digest);
      return "pilot_enqueued";
    },
    async prepareAll(){
      if(!gateway)throw Error("gateway_required");
      const state=await gateway.check();
      if(!state.enabled)return "disabled";
      if(state.scope!=="all")return "pilot_mode";
      // Scan bounded pages rather than trusting caller-provided URLs or IDs.
      // Each scheduled invocation advances at most one new media revision.
      for(let page=0;page<200;page++){
        const result=await gateway.allSource(page);
        for(const source of result.sources){
          try{
            const asset=await loadRow(source);
            const current=await gateway.allSource(page);
            if(!current.sources.some(r=>r.id===source.id&&r.video_url===source.video_url))continue;
            await gateway.allEnqueue(source,asset.digest);
            return "all_enqueued";
          }catch{
            // Invalid/temporarily missing uploads must not starve other users.
            // They remain undiscovered and can be retried on a later schedule.
            continue;
          }
        }
        if(!result.has_more)break;
      }
      return "no_new_media";
    },
    async run(){
      return runOneSecondaryJob({...db,
        inspect:(frame,key,reserve)=>inspectClefFrame(frame,key,reserve,{CLOUDFLARE_ACCOUNT_ID:cfg.aiAccount,CLOUDFLARE_API_TOKEN:cfg.aiToken},fetcher),
        extractVerifiedFrames:async job=>{
          const a=await load(job.video_id,job);
          if(a.digest!==job.asset_sha256)throw Error("asset_changed");
          // Photos are sampled from the actual JPEGs, never client screenshots.
          const frames=a.sources.length>1
            ? (await Promise.all(sampleIndices(a.sources.length-1,job.frame_count).map(i=>decode(a.bytes[i+1],"image",1)))).flat()
            : await decode(a.bytes[0],a.sources[0].kind,job.frame_count);
          const current=await row(job.video_id,job);
          if(current.id!==job.video_id||current.user_id!==a.r.user_id||current.video_url!==a.r.video_url||current.is_active!==true||current.moderation_disabled!==false)throw Error("asset_changed");
          const photoCount=a.sources.length>1?a.sources.length-1:a.sources[0].kind==="image"?1:0;
          return photoCount?{frames,photoCount}:frames;
        },
        // Visual model suspicion alone can never establish AI provenance.
        verifiedSyntheticOrigin:async job=>confirmedSyntheticDigest(job.asset_sha256,process.env.SECONDARY_VERIFIED_AI_SHA256),
      });
    }
  };
}

async function main(){
  if(process.argv[2]==="check-gateway"){
    const gateway=createSecondaryGateway(process.env.SECONDARY_AI_RUNNER_ENDPOINT??RUNNER_ENDPOINT,process.env.SECONDARY_AI_RUNNER_SECRET??"");
    const result=await gateway.check();console.log("Gateway authenticated; database reachable; processing enabled:",result.enabled);return;
  }
  if(process.env.SECONDARY_AI_WORKER_ENABLED!=="true")throw Error("worker_disabled");
  const worker=createWorker({
    serviceKey:process.env.SUPABASE_SERVICE_ROLE_KEY,
    runnerEndpoint:process.env.SECONDARY_AI_RUNNER_ENDPOINT,
    runnerSecret:process.env.SECONDARY_AI_RUNNER_SECRET,
    storageOrigin:process.env.SECONDARY_AI_R2_STORAGE_ORIGIN??"",
    aiAccount:process.env.CLOUDFLARE_ACCOUNT_ID??"",
    aiToken:process.env.CLOUDFLARE_API_TOKEN??"",
  });
  const [cmd,id,evidence,priority]=process.argv.slice(2);
  if(cmd==="pilot"){
    const prepared=await worker.preparePilot();console.log(prepared);
    if(prepared!=="disabled")console.log(await worker.run());
  }else if(cmd==="auto"){
    const state=await createSecondaryGateway(process.env.SECONDARY_AI_RUNNER_ENDPOINT??RUNNER_ENDPOINT,
      process.env.SECONDARY_AI_RUNNER_SECRET??"").check();
    if(!state.enabled){console.log("disabled");return;}
    // Serialized by Actions concurrency. Advisory only; existing quota is
    // enforced transactionally in the database for every Cloudflare frame.
    for(let i=0;i<4;i++){
      const pending=await worker.run();
      if(pending!=="idle"){
        console.log(pending);
        if(pending==="defer_budget")break;
        continue;
      }
      const next=await worker.prepareAll();
      console.log(next);
      if(next==="pilot_mode"){
        const pilot=await worker.preparePilot();
        console.log(pilot);
        if(pilot==="pilot_enqueued")console.log(await worker.run());
        break;
      }
      if(next!=="all_enqueued")break;
      const result=await worker.run();
      console.log(result);
      if(result==="defer_budget")break;
    }
  }else if(cmd==="run")console.log(await worker.run());
  else if(cmd==="enqueue"&&(priority==="1"||priority==="2"))console.log(await worker.enqueue(id,evidence,Number(priority) as 1|2));
  else throw Error("expected_run_or_enqueue_or_auto");
}
if(process.argv[1]&&import.meta.url===pathToFileURL(process.argv[1]).href)
  main().catch(error=>{console.error(error instanceof GatewayCheckFailure?error.message:"Secondary review failed; check private worker configuration and logs.");process.exitCode=1;});
