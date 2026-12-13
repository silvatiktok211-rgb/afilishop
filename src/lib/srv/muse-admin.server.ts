import { matchRoute,museKey,uuid,isOwnerOp,canUseOwner,isWrite,hashKey,safeBody } from '../muse-admin-contract';
type Db = {rpc:(name:string,args:Record<string,unknown>)=>PromiseLike<{data:unknown,error:unknown}>,auth:{getUser:(token:string)=>Promise<{data:{user:{id:string}|null},error:unknown}>}};
const BASE='/admin/muse/v1';
const reply=(status:number,body:object)=>Response.json(body,{status,headers:{'Cache-Control':'no-store','X-Content-Type-Options':'nosniff',...(status===429?{'Retry-After':'60'}:{})}});
const fail=(status:number,error:string)=>reply(status,{ok:false,error});
export async function handleMuseAdmin(request:Request,env:Record<string,string|undefined>,db:Db){
 if(env.AFILISHOP_MUSE_ADMIN_ENABLED!=='true') return fail(503,'muse_disabled');
 const url=new URL(request.url);
 if(url.protocol!=='https:'&&env.AFILISHOP_MUSE_LOCAL_TEST!=='true')return fail(400,'https_required');
 if(!url.pathname.startsWith(BASE+'/'))return fail(404,'not_found');
 const auth=request.headers.get('Authorization')||'';
 if(!auth.startsWith('Bearer ')||auth.length>8192)return fail(401,'unauthorized');
 const token=auth.slice(7);
 const route=matchRoute(request.method,url.pathname.slice(BASE.length));
 if(!route)return fail(404,'not_found');
 let keyHash:string|null=null, owner:string|null=null;
 try{
  if(museKey.test(token)){
   if(isOwnerOp(route.op))return fail(403,'owner_required');
   keyHash=await hashKey(token);
  }else{
   if(!canUseOwner(route.op)||!env.AFILISHOP_MUSE_OWNER_ID||!uuid.test(env.AFILISHOP_MUSE_OWNER_ID))return fail(401,'unauthorized');
   const {data,error}=await db.auth.getUser(token);
   if(error||!data.user)return fail(401,'unauthorized');
   if(data.user.id!==env.AFILISHOP_MUSE_OWNER_ID)return fail(403,'owner_required');
   owner=data.user.id;
  }
  const cursor=url.searchParams.get('cursor'), search=url.searchParams.get('search'), filter=url.searchParams.get('status');
  if((cursor&&!uuid.test(cursor))||(search&&search.length>80)||(filter&&filter.length>40)||(route.op==='lives.list'&&filter&&!['active','ended'].includes(filter)))return fail(400,'invalid_query');
  let body:unknown={};
  if(request.method!=='GET'&&request.body){
   if(!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))return fail(415,'json_required');
   const reader=request.body.getReader();let total=0;const chunks:Uint8Array[]=[];
   try{while(true){const {done,value}=await reader.read();if(done)break;total+=value.length;if(total>16384){await reader.cancel();return fail(413,'body_too_large');}chunks.push(value);}}
   finally{reader.releaseLock();}
   const bytes=new Uint8Array(total);let at=0;for(const c of chunks){bytes.set(c,at);at+=c.length;}
   try{body=JSON.parse(new TextDecoder().decode(bytes));}catch{return fail(400,'invalid_json');}
  }
  if(!safeBody(route.op,body))return fail(400,'invalid_body');
  const idem=request.headers.get('Idempotency-Key');
  if(isWrite(route.op)&&(!idem||!/^[A-Za-z0-9_-]{16,128}$/.test(idem)))return fail(400,'idempotency_required');
  const {data,error}=await db.rpc('muse_admin_dispatch',{p_hash:keyHash,p_owner:owner,p_op:route.op,p_scope:null,p_id:route.id,p_cursor:cursor,p_search:search,p_filter:filter,p_body:body,p_idem:idem});
  if(error||!data||typeof data!=='object')return fail(503,'backend_unavailable');
  const result=data as Record<string,unknown>;
  const status=typeof result.status==='number'?result.status:200;
  return reply(status,{...result,ok:!result.error});
 }catch{return fail(503,'backend_unavailable');}
}
