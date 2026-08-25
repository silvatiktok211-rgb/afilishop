import { resolveDirectInput, searchMercadoLivreByName, resolveItem } from "@/lib/srv/vip-ml.server";
const name = "Smartphone Samsung Galaxy A15 128GB";
console.log("=== name search");
const r = await searchMercadoLivreByName(name);
console.log(r.length, r.map(p=>[p.itemId,p.price,p.title.slice(0,50),p.images.length]));
console.log("=== item");
console.log((await resolveItem("MLB3628107849"))?.price);
