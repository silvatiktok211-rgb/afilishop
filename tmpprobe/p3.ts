import { callML } from "@/lib/srv/ml.functions";
const r = await callML("/products/search?status=active&site_id=MLB&q=" + encodeURIComponent("perfume masculino") + "&limit=3");
const j:any = await r.json();
console.log(JSON.stringify(j.results?.[0], null, 1).slice(0,2500));
