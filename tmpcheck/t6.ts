import { resolveDirectInput } from "../src/lib/srv/vip-ml.server";
const r = await resolveDirectInput("https://produto.mercadolivre.com.br/MLB-6483255322-fone-bluetooth-redmi-buds-_JM");
console.log("item link:", r.map(p=>({t:p.title,price:p.price,img:p.images.length,url:p.sourceUrl})));
const r2 = await resolveDirectInput("MLB6483255322");
console.log("id puro:", r2.map(p=>({t:p.title,price:p.price})));
