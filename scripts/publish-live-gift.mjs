import { readFile, stat } from 'node:fs/promises';
import { resolve, join } from 'node:path';
import { createHash } from 'node:crypto';
import { execFileSync } from 'node:child_process';

const slug = process.env.GIFT_SLUG || '';
const version = process.env.GIFT_VERSION || '';
if (!/^[a-z0-9]+(?:-[a-z0-9]+)*$/.test(slug) || !/^[1-9][0-9]{0,3}$/.test(version)) throw new Error('Slug/versao invalidos');
const dir = resolve('public/gifts', slug, 'v' + version);
const bytes = await readFile(join(dir, 'config.json'));
const m = JSON.parse(bytes.toString());
const sha = b => createHash('sha256').update(b).digest('hex');
if (bytes.length > 32768 || !/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(m.id) || m.version !== Number(version) || typeof m.name !== 'string' || !m.name.trim() || m.name.length > 60 || !Number.isInteger(m.priceCoins) || m.priceCoins < 0 || m.priceCoins > 1000000 || m.animation !== 'gift.mp4' || (m.lite && m.lite !== 'gift_lite.mp4') || !['grande','premium'].includes(m.type) || m.area !== 'inferior' || !Number.isInteger(m.durationMs) || m.durationMs < 1000 || m.durationMs > 15000 || typeof m.hasAudio !== 'boolean' || ![m.canvas?.width,m.canvas?.height].every(v=>Number.isInteger(v)&&v>=360&&v<=1920)) throw new Error('Manifesto cinematografico invalido');
const names = ['icon.png',m.animation,...(m.lite?[m.lite]:[])];
if (!m.sha256 || Object.keys(m.sha256).length !== names.length) throw new Error('Hashes incompletos');
const assets = new Map();
for (const name of names) {
  const file = join(dir,name);
  const size = (await stat(file)).size;
  if (!size || size > (name === 'icon.png' ? 2 : 25)*1024*1024) throw new Error('Tamanho invalido: '+name);
  const b = await readFile(file);
  if (sha(b) !== m.sha256[name]) throw new Error('Hash invalido: '+name);
  if (name === 'icon.png') {
    if (b.length < 33 || b.subarray(0,8).toString('hex') !== '89504e470d0a1a0a' || b.readUInt32BE(16) !== b.readUInt32BE(20) || b.readUInt32BE(16)>1024 || b.readUInt32BE(16)<1 || ![4,6].includes(b[25])) throw new Error('PNG RGBA quadrado invalido');
  } else {
    const probe=JSON.parse(execFileSync('ffprobe',['-v','error','-show_streams','-of','json',file],{encoding:'utf8'}));
    const videos=probe.streams.filter(x=>x.codec_type==='video'), audios=probe.streams.filter(x=>x.codec_type==='audio');
    const v=videos[0], au=audios[0];
    if(videos.length!==1 || v.codec_name!=='h264' || v.width*m.canvas.height!==v.height*m.canvas.width || v.width>m.canvas.width || v.height>m.canvas.height || (name===m.animation&&(v.width!==m.canvas.width||v.height!==m.canvas.height)) || !Number.isFinite(Number(v.duration)) || Math.abs(Number(v.duration)*1000-m.durationMs)>200 || audios.length!==(m.hasAudio?1:0) || (au&&(au.codec_name!=='aac'||!Number.isFinite(Number(au.duration))||Math.abs(Number(au.duration)-Number(v.duration))>.100))) throw new Error('Video/audio incompativel: '+name);
  }
  assets.set(name,b);
}
assets.set('config.json',bytes);
console.log('Validado: '+m.name+' / v'+version+' / '+assets.size+' arquivos');
if(process.env.GIFT_VALIDATE_ONLY==='true') process.exit(0);
const token = process.env.AFILISHOP_GIFTS_DEPLOY_TOKEN;
if (!token) throw new Error('Configure AFILISHOP_GIFTS_DEPLOY_TOKEN nos secrets.');
const base='https://afilishop.lovable.app/api/public/gifts/v1';
const storageOrigin='https://mdfmqslxlpwjczleyfjn.supabase.co';
const urlFor=name=>storageOrigin+'/storage/v1/object/public/gift-catalog/gifts/'+slug+'/v'+version+'/'+name;
async function api(method,path,body) {
  const headers={Authorization:'Bearer '+token};
  if(body && !(body instanceof FormData)) {headers['Content-Type']='application/json';body=JSON.stringify(body);}
  const response=await fetch(base+path,{method,headers,body,redirect:'error',signal:AbortSignal.timeout(120000)});
  let data; try{data=await response.json();}catch{throw new Error('Resposta nao JSON: '+response.status);}
  return {status:response.status,data};
}
function check(res){if(res.status<200||res.status>=300||!res.data.ok)throw new Error('API '+res.status+': '+String(res.data.error||'erro'));return res.data;}
const catalog=check(await api('GET','/catalog'));
const current=catalog.gifts.find(g=>g.id===m.id);
if(current?.isActive) throw new Error('Presente ativo: desative explicitamente antes de publicar nova versao.');
for(const [name,b] of assets){
  const form=new FormData();
  form.set('slug',slug);form.set('version',version);form.set('sha256',sha(b));form.set('file',new Blob([b]),name);
  const result=await api('POST','/assets',form);
  if(result.status===409 && result.data.error==='asset_version_already_exists'){
    const response=await fetch(urlFor(name),{redirect:'error',signal:AbortSignal.timeout(120000)});
    if(!response.ok||sha(Buffer.from(await response.arrayBuffer()))!==sha(b))throw new Error('Versao existente com arquivo diferente: '+name);
  }else{
    const data=check(result);
    if(data.asset.url!==urlFor(name))throw new Error('Origem de storage inesperada');
  }
  console.log('Arquivo confirmado: '+name);
}
const registration={slug,version:m.version,name:m.name,costPoints:m.priceCoins,manifestUrl:urlFor('config.json'),iconUrl:urlFor('icon.png'),animationUrl:urlFor(m.animation)};
if(current)check(await api('PATCH','/gifts/'+m.id,registration));
else check(await api('POST','/gifts',{id:m.id,...registration,sortOrder:0}));
if(process.env.GIFT_ACTIVATE==='true'){
  const result=check(await api('POST','/gifts/'+m.id+'/activate'));
  if(!result.gift.isActive)throw new Error('Ativacao nao confirmada');
  console.log('Ativo: '+m.name);
}else console.log('Publicado INATIVO: '+m.name);
