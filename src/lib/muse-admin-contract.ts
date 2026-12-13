// Shared route allowlist; no arbitrary SQL, no generic admin proxy.
export const routes = [
 ["GET","/health","health"],["GET","/me/scopes","scopes"],
 ...["overview","users","lives","feed","gifts"].map(x=>["GET","/stats/"+x,"stats."+x]),
 ["GET","/users","users.list"],["GET","/users/:id","users.get"],["GET","/lives","lives.list"],["GET","/lives/:id","lives.get"],["GET","/reports","reports.list"],
 ["GET","/feed/posts","feed.list"],["GET","/feed/posts/:id","feed.get"],["GET","/gifts","gifts.list"],["GET","/gifts/:id","gifts.get"],
 ["GET","/audit-logs","audit.list"],["GET","/notifications","notifications.list"],
 ["GET","/visual/config/current","visual.current"],["GET","/visual/config/history","visual.history"],["GET","/visual/config/drafts","visual.drafts"],
 ["POST","/visual/config/drafts","visual.create"],["PATCH","/visual/config/drafts/:id","visual.patch"],["POST","/visual/config/drafts/:id/preview","visual.preview"],["POST","/visual/config/drafts/:id/publish","visual.publish"],["POST","/visual/config/rollback","visual.rollback"],
 ["POST","/notifications/drafts","notification.create"],["PATCH","/notifications/drafts/:id","notification.patch"],["POST","/notifications/drafts/:id/send","notifications.send"],
 ["GET","/pending-actions","pending.list"],["GET","/pending-actions/:id","pending.get"],["POST","/pending-actions/:id/approve","pending.approve"],["POST","/pending-actions/:id/reject","pending.reject"],["GET","/keys","keys.list"],["POST","/keys/:id/revoke","keys.revoke"]
] as readonly (readonly string[])[];
export const uuid=/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
export const museKey=/^muse_v1_[0-9a-f]{64}$/;
export function matchRoute(method:string,path:string) {
 for(const [verb,pattern,op] of routes) {
  if(method!==verb) continue;
  const a=pattern.split('/'),b=path.split('/');
  if(a.length!==b.length) continue;
  let id:string|null=null;
  if(a.every((v,i)=>v===':id'?(uuid.test(b[i])?(id=b[i],true):false):v===b[i])) return {op,id,pattern};
 }
 return null;
}
export function isOwnerOp(op:string){return ['pending.approve','pending.reject','keys.list','keys.revoke'].includes(op);}
export function canUseOwner(op:string){return isOwnerOp(op)||['pending.list','pending.get'].includes(op);}
export function isWrite(op:string){return ['visual.create','visual.patch','visual.publish','visual.rollback','notification.create','notification.patch','notifications.send','pending.approve','pending.reject','keys.revoke'].includes(op);}
export async function hashKey(key:string){return Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(key))),b=>b.toString(16).padStart(2,'0')).join('');}
export function safeBody(op:string,b:unknown):boolean{
 if(!b||typeof b!=='object'||Array.isArray(b)) return false;
 const o=b as Record<string,unknown>, keys=Object.keys(o), only=(xs:string[])=>keys.every(x=>xs.includes(x));
 const rev=()=>Number.isSafeInteger(o.revision)&&Number(o.revision)>0;
 if(op.endsWith('.create')||op.endsWith('.patch')) {
  const patch=op.endsWith('.patch');
  return only(patch?['config','revision']:['config'])&&(!patch||rev())&&!!o.config&&typeof o.config==='object'&&!Array.isArray(o.config);
 }
 if(['visual.publish','notifications.send'].includes(op))return only(['revision'])&&rev();
 if(op==='visual.rollback')return only(['version'])&&Number.isSafeInteger(o.version)&&Number(o.version)>0;
 return keys.length===0;
}
