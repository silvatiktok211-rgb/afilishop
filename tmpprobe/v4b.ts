import { resolveCatalog, resolveItem } from "@/lib/srv/vip-ml.server";
console.log("catalog", JSON.stringify((await resolveCatalog("MLB25698144"))?.price));
console.log("item", JSON.stringify((await resolveItem("MLB4070152739"))?.price));
let cur="https://www.mercadolivre.com.br/p/MLB25698144";
for(let i=0;i<6;i++){
  const r= await fetch(cur,{redirect:"manual",headers:{accept:"text/html","user-agent":"Mozilla/5.0 AfiliShop/2.0"}});
  console.log(i, r.status, r.headers.get("location")?.slice(0,120), r.headers.get("content-type"));
  if(r.status>=300&&r.status<400){cur=new URL(r.headers.get("location")!,cur).toString();continue;}
  break;
}
