import { callML } from "@/lib/srv/ml.functions";
const r = await callML("/products/search?status=active&site_id=MLB&q=teste&limit=1");
console.log(r.status, JSON.stringify(Object.fromEntries(r.headers)));
