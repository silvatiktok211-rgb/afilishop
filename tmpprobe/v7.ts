import { callML } from "@/lib/srv/ml.functions";
const id="MLB4070152739";
for (const p of [`/reviews/item/${id}?limit=1`, `/products/search?site_id=MLB&q=${id}`, `/products/MLB2075855426`, `/products/MLB2075855426/items?limit=5`, `/highlights/MLB/item/${id}`]) {
  const r = await callML(p); const t=await r.text(); console.log("\n##",p,r.status,t.slice(0,500).replace(/\s+/g," "));
}
