const urls=["https://mercadolivre.com/sec/1abcdEF","https://produto.mercadolivre.com.br/MLB-4070152739-x-_JM","https://www.mercadolivre.com.br/p/MLB25698144"];
for(const u of urls){
 let cur=u; const chain=[];
 for(let i=0;i<6;i++){
  let r; try{ r= await fetch(cur,{redirect:"manual",headers:{accept:"text/html","user-agent":"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124 Safari/537.36"}});}catch(e:any){chain.push("ERR"+e.message);break;}
  chain.push(`${r.status} ${r.headers.get("location")?.slice(0,140)||""}`);
  if(r.status>=300&&r.status<400&&r.headers.get("location")){cur=new URL(r.headers.get("location")!,cur).toString();continue;}
  break;
 }
 console.log("\n#",u,"\n ",chain.join("\n  "),"\n final:",cur.slice(0,160));
}
