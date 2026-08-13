import { callML } from "@/lib/srv/ml.functions";
const paths = [
 "/products/search?status=active&site_id=MLB&q=" + encodeURIComponent("smart tv 50 polegadas") + "&limit=5",
 "/products/search?status=active&site_id=MLB&q=" + encodeURIComponent("perfume masculino") + "&limit=5",
 "/highlights/MLB/category/MLB1002",
 "/sites/MLB/search?category=MLB1002&limit=3",
 "/products/search?status=active&site_id=MLB&domain_id=MLB-TELEVISIONS&limit=3",
 "/products/search?status=active&site_id=MLB&category_id=MLB1002&limit=3",
];
for (const p of paths){ const r = await callML(p); const t = await r.text(); console.log("\n==",p.slice(0,90),"->",r.status,"\n",t.slice(0,400)); }
