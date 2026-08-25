import { callML } from "@/lib/srv/ml.functions";
const id="MLB4070152739";
for (const p of [`/items?ids=${id}`, `/items/${id}?include_attributes=all`, `/sites/MLB/search?q=${id}`, `/items/${id}/description`, `/reviews/item/${id}`, `/sites/MLB/search?item_id=${id}`, `/marketplace/items/${id}`]) {
  try { const r = await callML(p); const t=await r.text(); console.log(p,"=>",r.status,t.slice(0,150).replace(/\s+/g," ")); } catch(e:any){console.log(p,"ERR",e.message);}
}
