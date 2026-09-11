import { createClient } from "@supabase/supabase-js";
import { resolveDirectInputAuthenticated, searchMercadoLivreByNameAuthenticated } from "../src/lib/srv/vip-ml-auth.server";
const db:any = createClient(process.env.SUPABASE_URL!, process.env.SUPABASE_SERVICE_ROLE_KEY!, {auth:{persistSession:false}});
for (const input of [
  "https://www.mercadolivre.com.br/fone-de-ouvido-bluetooth-redmi-buds-6-play/p/MLB62010143",
  "https://produto.mercadolivre.com.br/MLB-6483255322-fone-bluetooth-redmi-buds-_JM",
]) {
  const r = await resolveDirectInputAuthenticated(db, input).catch(e=>{console.log('err',e.message);return []});
  console.log("RES", input.slice(0,60), r.map(p=>({t:p.title,price:p.price,img:p.images.length})));
}
const n = await searchMercadoLivreByNameAuthenticated(db, "fone de ouvido bluetooth redmi buds 6 play").catch(()=>[]);
console.log("NOME", n.map(p=>({t:p.title,price:p.price})));
