import { createFileRoute } from '@tanstack/react-router';
import { useEffect,useState } from 'react';
import { useAuth } from '@/hooks/useAuth';
import { loadAgeModerationQueue,moderateAge,reconcileAgeHistory } from '@/lib/srv/age-moderation.functions';
type Row={id:string; user_id?:string;target_id?:string;explanation?:string;score?:number};
type Queue={reports:Row[];appeals:Row[];reviews:Row[]};
export const Route=createFileRoute('/admin/idade')({component:AgeModerationPage});
function AgeModerationPage(){
 const {isAdmin,loading}=useAuth();const [queue,setQueue]=useState<Queue|null>(null);
 const [message,setMessage]=useState('');const [busy,setBusy]=useState(false);
 async function refresh(){try{setQueue(await loadAgeModerationQueue());setMessage('');}catch{setMessage('Não foi possível carregar a fila.');}}
 useEffect(()=>{if(isAdmin) void refresh();},[isAdmin]);
 async function act(action:'report'|'appeal'|'dismiss_review',id:string,confirmed:boolean){
  const reason=action==='report'?undefined:window.prompt('Informe o motivo da decisão (mínimo 10 caracteres):');
  if(action!=='report' && (!reason || reason.trim().length<10))return;
  setBusy(true);try{
   const data=action==='report'?{action,id,confirmed}:action==='appeal'?{action,id,allowVerification:confirmed,reason:reason!}:{action,id,reason:reason!};
   await moderateAge({data});await refresh();
  }catch{setMessage('Não foi possível concluir a análise.');}finally{setBusy(false);}
 }
 if(loading)return <p>Carregando…</p>;if(!isAdmin)return <p>Acesso exclusivo da moderação.</p>;
 return <main className="mx-auto max-w-5xl space-y-6 p-6">
  <h1 className="text-3xl font-bold">Revisão de idade · Afilishop</h1>
  <p>Examine a evidência. Uma denúncia confirmada indica suspeita; ela não confirma a idade nem causa banimento.</p>
  <button onClick={()=>void refresh()} disabled={busy}>Atualizar fila</button><p role="status">{message}</p>
  <button disabled={busy} onClick={async()=>{
    setBusy(true);try{const r=await reconcileAgeHistory();setMessage(`${r.imported} resultados antigos importados; ${r.failed} precisam de análise. Repita até examinar zero sessões.`);}
    catch{setMessage('A importação precisa ser feita antes da ativação do fluxo.');}finally{setBusy(false);}
  }}>Importar verificações antigas (até 20 por vez)</button>
  {(['reports','appeals','reviews'] as const).map(kind=><section key={kind} className="space-y-3">
   <h2 className="text-xl font-bold">{{reports:'Denúncias pendentes',appeals:'Pedidos de revisão',reviews:'Verificações solicitadas'}[kind]}</h2>
   {(queue?.[kind]??[]).map(row=><article key={row.id} className="rounded-xl border p-4">
    <p>Conta: {row.target_id??row.user_id}</p><p>{row.explanation??`Pontuação na solicitação: ${row.score}`}</p>
    {kind==='reports'?<><button disabled={busy} onClick={()=>void act('report',row.id,true)}>Confirmar evidência de suspeita</button> · <button disabled={busy} onClick={()=>void act('report',row.id,false)}>Descartar denúncia</button></>
     :kind==='appeals'?<><button disabled={busy} onClick={()=>void act('appeal',row.id,true)}>Autorizar selfie e documento</button> · <button disabled={busy} onClick={()=>void act('appeal',row.id,false)}>Manter decisão</button></>
     :<button disabled={busy} onClick={()=>void act('dismiss_review',row.id,false)}>Encerrar suspeita sem confirmar idade</button>}
   </article>)}
  </section>)}
 </main>;
}

