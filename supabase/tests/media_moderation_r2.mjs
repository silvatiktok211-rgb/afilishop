import test from "node:test";
import assert from "node:assert/strict";
import {
  presignStagePut, downloadStage, promoteToPublic, deleteStage, publicMediaUrl,
} from "../functions/media-moderation/r2.ts";

const cfg = {
  accountId:"0123456789abcdef0123456789abcdef",
  accessKeyId:"test-access",
  secretAccessKey:"test-secret",
  stagingBucket:"afilishop-private-review",
  publicBucket:"afilishop-videos",
  publicBaseUrl:"https://yizrvkcocqvpjjtuqqms.supabase.co/functions/v1/r2-video?key=videos",
};
const asset = "ab123/posts/media-v1-00000000-0000-0000-0000-000000000001/video.mp4";

test("a short-lived signed PUT only targets the private R2 bucket", async () => {
  const signed = new URL(await presignStagePut(cfg,asset,"video/mp4",new Date("2026-10-08T12:00:00Z")));
  assert.equal(signed.hostname, cfg.accountId+".r2.cloudflarestorage.com");
  assert.equal(signed.pathname, "/"+cfg.stagingBucket+"/"+asset);
  assert.equal(signed.searchParams.get("X-Amz-Expires"),"600");
  assert.equal(signed.searchParams.get("X-Amz-Content-Sha256"),"UNSIGNED-PAYLOAD");
  assert.equal(signed.searchParams.get("X-Amz-SignedHeaders"),"content-type;host");
  assert.match(signed.searchParams.get("X-Amz-Signature")||"",/^[a-f0-9]{64}$/);
  assert.doesNotMatch(signed.toString(),/test-secret/);
});
test("never sign arbitrary paths or a staging bucket that is public", async () => {
  await assert.rejects(presignStagePut(cfg,"../secrets","video/mp4"));
  await assert.rejects(presignStagePut(cfg,asset,"image/jpeg"));
  await assert.rejects(presignStagePut({...cfg,stagingBucket:cfg.publicBucket},asset,"video/mp4"));
  await assert.rejects(presignStagePut({...cfg,publicBaseUrl:"http://insecure.example.com"},asset,"video/mp4"));
});
test("approved playback stays on the existing public R2 URL", () => {
  assert.equal(publicMediaUrl(cfg,asset),"https://yizrvkcocqvpjjtuqqms.supabase.co/functions/v1/r2-video?key=videos/"+asset);
});
test("staging downloads read only from private R2 and enforce 40 MB", async () => {
  let requested="";
  const fakeFetch = async (url) => {
    requested = url.toString();
    return new Response(new Blob([new Uint8Array(15)],{type:"video/mp4"}),{status:200});
  };
  const file = await downloadStage(cfg,asset,fakeFetch);
  assert.equal(file.size,15);
  assert.match(requested,/\/afilishop-private-review\//);
  assert.doesNotMatch(requested,/\/afilishop-videos\//);
  await assert.rejects(downloadStage(cfg,asset,async () => new Response(null,{
    status:200,headers:{"content-length":String(41943041)},
  })),/invalid_media/);
});
test("promotion uses conditional PUT and does not overwrite an existing object", async () => {
  const operations=[];
  const data=new Blob(["safe-image"],{type:"image/jpeg"});
  await promoteToPublic(cfg,"id/posts/safe.jpg",data,"unused",async (url,opts) => {
    operations.push({url:String(url),method:opts.method,condition:opts.headers["if-none-match"]});
    return new Response(null,{status:200});
  });
  assert.equal(operations.length,1);
  assert.equal(operations[0].method,"PUT");
  assert.equal(operations[0].condition,"*");
  assert.match(operations[0].url,/\/afilishop-videos\/videos\//);
  assert.equal(new URL(operations[0].url).pathname,"/afilishop-videos/videos/id/posts/safe.jpg");
});
test("staging cleanup cannot delete public videos", async () => {
  const deleted=[];
  await deleteStage(cfg,asset,async (url,opts) => {
    deleted.push({url:String(url),method:opts.method});
    return new Response(null,{status:204});
  });
  assert.equal(deleted.length,1);
  assert.equal(deleted[0].method,"DELETE");
  assert.match(deleted[0].url,/\/afilishop-private-review\//);
  assert.doesNotMatch(deleted[0].url,/\/afilishop-videos\//);
});
