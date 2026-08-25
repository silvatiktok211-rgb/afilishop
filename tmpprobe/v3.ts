const r = await fetch("https://api.mercadolibre.com/products/MLB25698144");
console.log("products", r.status, (await r.text()).slice(0,200));
const o = await fetch("https://api.mercadolibre.com/products/MLB25698144/items?limit=20");
console.log("offers", o.status, (await o.text()).slice(0,300));
const i = await fetch("https://api.mercadolibre.com/items/MLB4070152739");
console.log("item", i.status, (await i.text()).slice(0,200));
const h = await fetch("https://www.mercadolivre.com.br/p/MLB25698144", {redirect:"manual", headers:{ "user-agent":"Mozilla/5.0 AfiliShop/2.0"}});
console.log("html", h.status, h.headers.get("content-type"));
