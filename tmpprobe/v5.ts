import { callML } from "@/lib/srv/ml.functions";
for (const p of ["/items/MLB6837143678","/items/MLB4070152739","/products/MLB25698144","/products/MLB25698144/items?limit=5"]) {
  const r = await callML(p); const t = await r.text();
  console.log(p, r.status, t.slice(0,180).replace(/\s+/g," "));
}
