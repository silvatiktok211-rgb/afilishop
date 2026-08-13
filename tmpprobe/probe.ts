import { callML } from "@/lib/srv/ml.functions";
const qs = ["smart tv 50 polegadas","perfume masculino importado","tenis nike corrida masculino","fone de ouvido bluetooth","cafeteira expresso"];
for (const q of qs) {
  const r = await callML(`/sites/MLB/search?q=${encodeURIComponent(q)}&limit=5`);
  const t = await r.text();
  console.log(q, "| status", r.status, "|", t.slice(0,160).replace(/\s+/g," "));
  const d = await callML(`/sites/MLB/domain_discovery/search?q=${encodeURIComponent(q)}`);
  console.log("   discovery", d.status, (await d.text()).slice(0,200));
}
