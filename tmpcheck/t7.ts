const url=process.env.VITE_SUPABASE_URL||process.env.SUPABASE_URL!;const key=process.env.SUPABASE_SERVICE_ROLE_KEY!;
const [row]=await (await fetch(`${url}/rest/v1/ml_integration?select=access_token&limit=1`,{headers:{apikey:key,Authorization:`Bearer ${key}`}})).json();
const t=row.access_token;
const r=await (await fetch('https://api.mercadolibre.com/products/search?status=active&site_id=MLB&limit=20&q='+encodeURIComponent('fone bluetooth redmi buds'),{headers:{Authorization:`Bearer ${t}`}})).json();
console.log((r.results||[]).map((x:any)=>x.id+' '+x.name).join('\n'));
