import { createServerFn } from '@tanstack/react-start';
import { z } from 'zod';
import { withSupabaseAuth } from '@/integrations/supabase/auth-client-middleware';

async function requireModerator(context: {supabase:any;userId:string}) {
  const {data,error}=await context.supabase.from('user_roles').select('role')
    .eq('user_id',context.userId).eq('role','admin').maybeSingle();
  if(error || data?.role!=='admin') throw new Error('Acesso exclusivo da moderação.');
}
export const loadAgeModerationQueue=createServerFn({method:'GET'})
 .middleware([withSupabaseAuth]).handler(async({context})=>{
   await requireModerator(context);
   const {supabaseAdmin}=await import('@/integrations/supabase/client.server');
   const {data,error}=await (supabaseAdmin as any).rpc('age_moderation_queue');
   if(error) throw new Error('Não foi possível carregar a fila.');return data;
 });
const input=z.discriminatedUnion('action',[
 z.object({action:z.literal('report'),id:z.string().uuid(),confirmed:z.boolean()}),
 z.object({action:z.literal('appeal'),id:z.string().uuid(),allowVerification:z.boolean(),reason:z.string().trim().min(10).max(1000)}),
 z.object({action:z.literal('dismiss_review'),id:z.string().uuid(),reason:z.string().trim().min(10).max(1000)}),
]);
export const moderateAge=createServerFn({method:'POST'}).middleware([withSupabaseAuth])
 .inputValidator((value:unknown)=>input.parse(value)).handler(async({context,data})=>{
   await requireModerator(context);
   const {supabaseAdmin}=await import('@/integrations/supabase/client.server');
   const [name,args]=data.action==='report'
     ? ['moderate_age_report',{_report:data.id,_confirmed:data.confirmed}]
     : data.action==='appeal'
       ? ['resolve_age_appeal',{_appeal:data.id,_allow_verification:data.allowVerification,_reason:data.reason}]
       : ['dismiss_age_review',{_review:data.id,_reason:data.reason}];
   const {error}=await (supabaseAdmin as any).rpc(name,args);
   if(error) throw new Error('Não foi possível concluir a análise.');return {ok:true};
 });

export const reconcileAgeHistory=createServerFn({method:'POST'}).middleware([withSupabaseAuth])
 .handler(async({context})=>{
  await requireModerator(context);
  const apiKey=process.env.DIDIT_API_KEY;
  if(!apiKey) throw new Error('Didit não configurado.');
  const {supabaseAdmin}=await import('@/integrations/supabase/client.server');
  const {data:rows,error}=await (supabaseAdmin as any).rpc('legacy_age_sessions_pending',{_limit:20});
  if(error) throw new Error('Importe os resultados antes de ativar o fluxo progressivo.');
  let imported=0,failed=0;
  // Existing decisions only. This never creates or charges for a new KYC session.
  for(const row of rows as Array<{session_id:string;user_id:string}>) {
   try{
    const response=await fetch(`https://verification.didit.me/v3/session/${encodeURIComponent(row.session_id)}/decision/`,{
      headers:{'x-api-key':apiKey,Accept:'application/json'},signal:AbortSignal.timeout(5000),
    });
    if(!response.ok) throw new Error();
    const decision=await response.json();
    if(decision.status!=='Approved') throw new Error();
    const dates=new Set<string>();
    for(const check of decision.id_verifications??[]) if(check.status==='Approved' && typeof check.date_of_birth==='string' && /^\d{4}-\d{2}-\d{2}$/.test(check.date_of_birth)) dates.add(check.date_of_birth);
    if(dates.size!==1) throw new Error();
    const {error:e}=await (supabaseAdmin as any).rpc('import_legacy_verified_age',{_session:row.session_id,_birth_date:[...dates][0]});
    if(e) throw new Error();imported++;
   }catch{failed++;}
  }
  return {imported,failed,examined:rows.length};
 });

