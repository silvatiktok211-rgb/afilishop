import { resolveDirectInput, searchMercadoLivreByName } from "../src/lib/srv/vip-ml.server";
const a = await resolveDirectInput("https://www.mercadolivre.com.br/fone-de-ouvido-bluetooth-redmi-buds-6-play/p/MLB62010143");
console.log("catalogo:", a.map(p=>({t:p.title,price:p.price,imgs:p.images.length})));
const b = await searchMercadoLivreByName("fone de ouvido bluetooth redmi buds");
console.log("nome:", b.map(p=>({t:p.title,price:p.price})));
