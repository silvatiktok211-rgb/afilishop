import { resolveDirectInput } from "@/lib/srv/vip-ml.server";
for (const url of [
 "https://www.mercadolivre.com.br/smartphone-samsung-galaxy-a15-5g-128gb-4gb-ram-dual-sim-azul-escuro/p/MLB25698144",
 "https://produto.mercadolivre.com.br/MLB-4070152739-fone-de-ouvido-bluetooth-_JM",
]) {
  const r = await resolveDirectInput(url).catch(e=>{console.log("ERR",e?.message);return []});
  console.log(url.slice(0,60), "->", r.length, r[0] && [r[0].itemId, r[0].price, r[0].images.length, r[0].categoryId]);
}
