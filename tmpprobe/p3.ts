import { callML } from "@/lib/srv/ml.functions";
const r = await callML("/products/search?status=active&site_id=MLB&q=" + encodeURIComponent("perfume masculino") + "&limit=3");
const t = await r.text();
console.log(r.status, t.slice(0,3000));
