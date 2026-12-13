import { createFileRoute } from "@tanstack/react-router";
export const Route = createFileRoute("/admin/muse/v1/$")({
 server:{handlers:{GET:({request})=>dispatch(request),POST:({request})=>dispatch(request),PATCH:({request})=>dispatch(request)}},
});
async function dispatch(request:Request){
 if(process.env.AFILISHOP_MUSE_ADMIN_ENABLED!=="true")return Response.json({ok:false,error:"muse_disabled"},{status:503,headers:{"Cache-Control":"no-store"}});
 const {supabaseAdmin}=await import("@/integrations/supabase/client.server");
 const {handleMuseAdmin}=await import("@/lib/srv/muse-admin.server");
 return handleMuseAdmin(request,process.env,supabaseAdmin as any);
}
