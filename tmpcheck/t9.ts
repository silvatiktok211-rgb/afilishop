const q='fone bluetooth redmi buds';
const base='https://api.mercadolibre.com';
const {callML}=await import('../src/lib/srv/ml.functions');
const s=await (await callML(`/products/search?status=active&site_id=MLB&q=${encodeURIComponent(q)}&limit=20`)).json();
console.log('rows',(s.results||[]).length);
const r=await callML('/products/MLB62010143/items?limit=50');
console.log('offers status',r.status);
const j=await r.json();
console.log('n',(j.results||[]).length,(j.results||[]).slice(0,3).map((x:any)=>x.item_id));
