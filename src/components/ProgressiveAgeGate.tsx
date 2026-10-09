import { useCallback, useEffect, useState, type ReactNode } from 'react';
import { supabase } from '@/integrations/supabase/client';
import { useAuth } from '@/hooks/useAuth';
import { ageMessage, missingAgeInstallation, formatBrazilianBirthDate, brazilianBirthDateToIso, type AgeSnapshot } from '@/lib/progressive-age';

// Key this component by account: data and asynchronous requests never cross accounts.
export function ProgressiveAgeGate({children}: {children: ReactNode}) {
  const {user,loading} = useAuth();
  if (loading) return <div role="status">Carregando sua conta…</div>;
  if (!user) return <>{children}</>;
  return <AccountAgeGate key={user.id} userId={user.id}>{children}</AccountAgeGate>;
}
function AccountAgeGate({userId,children}: {userId:string; children:ReactNode}) {
  const {session,signOut} = useAuth();
  const [snapshot,setSnapshot] = useState<AgeSnapshot|null>(null);
  const [legacy,setLegacy] = useState(false);
  const [error,setError] = useState<string|null>(null);
  const [busy,setBusy] = useState(false);
  const [dob,setDob] = useState('');
  const [reason,setReason] = useState('');
  const [appealSent,setAppealSent] = useState(false);
  const [reviewOpen,setReviewOpen] = useState(true);
  const refresh = useCallback(async (signal?:AbortSignal) => {
    const {data,error:rpcError} = await (supabase as any).rpc('progressive_age_snapshot');
    if(signal?.aborted) return;
    const enabledSeen=localStorage.getItem('afilishop-age-policy-enabled')==='1';
    if(rpcError) {
      if(!enabledSeen && missingAgeInstallation(rpcError)) {setLegacy(true);return;}
      setError('Não foi possível confirmar o acesso desta conta. Tente novamente.');return;
    }
    if(data?.user_id!==userId || data?.contract_version!==1) {setError('Não foi possível confirmar esta conta.');return;}
    if(data.enabled) localStorage.setItem('afilishop-age-policy-enabled','1');
    // Explicit disabled flag permits deliberate rollback; errors never permit fallback.
    setLegacy(!data.enabled);setSnapshot(data);setError(null);
  },[userId]);
  useEffect(()=>{
    const controller=new AbortController();
    const poll=()=>{if(!document.hidden) void refresh(controller.signal);};
    void refresh(controller.signal);
    const timer=setInterval(poll,30_000);
    window.addEventListener('focus',poll);
    // Snapshot refresh updates the age cache. Subscribing to that same UPDATE
    // would cause a refresh loop; polling and focus keep access synchronized.
    return()=>{controller.abort();clearInterval(timer);window.removeEventListener('focus',poll);};
  },[refresh,userId]);
  async function declare() {
    const iso=brazilianBirthDateToIso(dob);if(!iso) {setError('Use o formato 15/08/1997, com uma data válida.');return;}setBusy(true);
    try {
      const {data,error:e}=await (supabase as any).rpc('progressive_declare_birth_date',{_birth_date:iso});
      if(e || data?.user_id!==userId) throw new Error();
      setSnapshot(data);setError(null);
    } catch {setError('Não foi possível salvar a data. Confira o dia, mês e ano e tente novamente.');}
    finally {setBusy(false);}
  }
  async function verify() {
    setBusy(true);
    try {
      const response=await fetch('/api/mobile/didit/session',{method:'POST',headers:{
        Authorization:`Bearer ${session?.access_token}`, 'Content-Type':'application/json', 'X-Afilishop-Platform':'web',
      },body:'{}'});
      const data=await response.json();
      if(!response.ok || !data.verification_url) throw new Error();
      const url=new URL(data.verification_url);
      if(url.protocol!=='https:' || !(url.hostname==='verify.didit.me' || url.hostname.endsWith('.didit.me'))) throw new Error();
      // Provider-hosted KYC reuses the same selfie + document workflow as Android.
      window.location.assign(url.href);
    } catch {setError('Não foi possível abrir a verificação. Aguarde alguns minutos e tente novamente.');}
    finally {setBusy(false);}
  }
  async function appeal() {
    setBusy(true);try {
      const {error:e}=await (supabase as any).rpc('appeal_age_decision',{_explanation:reason});
      if(e) throw new Error();setAppealSent(true);setError(null);
    } catch {setError('Não foi possível enviar a solicitação. Escreva entre 10 e 1.000 caracteres.');}
    finally {setBusy(false);}
  }
  if(legacy) return <>{children}</>;
  const mustBlock=!snapshot || !!error || !snapshot.read_allowed ||
    (snapshot.age_verification_status==='under_review' && reviewOpen && !snapshot.social_allowed);
  if(!mustBlock) return <>{snapshot?.age_verification_status==='under_review' && <button className="fixed top-2 left-2 z-50 rounded-xl bg-orange-500 p-3 text-white" onClick={()=>setReviewOpen(true)}>Confirmar idade · modo somente leitura</button>}{children}</>;
  return <main className="fixed inset-0 z-[100] overflow-y-auto bg-[#fff4e9] px-6 py-10 text-[#18171d]" style={{fontFamily:'"TikTok Sans", Inter, sans-serif'}}>
    <div className="mx-auto max-w-md space-y-6">
      <p className="text-3xl font-extrabold">Afili<span className="text-orange-500">shop</span></p>
      <div className="text-center text-7xl" aria-hidden>🧑‍🚀</div>
      <h1 className="text-center text-4xl font-extrabold">Confirme sua <span className="text-orange-500 drop-shadow-md">idade</span></h1>
      <p role="status" className="text-center">{snapshot ? ageMessage(snapshot) : 'Confirmando o acesso da conta…'}</p>
      {error && <><p role="alert">{error}</p><button onClick={()=>void refresh()}>Tentar novamente</button></>}
      {snapshot?.age_verification_status==='pending_birth_date' && <form onSubmit={e=>{e.preventDefault();void declare();}} className="space-y-4">
        <label className="block text-[#18171d]">Data de nascimento completa<input type="text" inputMode="numeric" autoComplete="bday" required placeholder="15/08/1997" maxLength={10} value={dob} onChange={e=>setDob(formatBrazilianBirthDate(e.target.value))} className="mt-2 block w-full rounded-xl border bg-white p-4 font-normal text-[#18171d] placeholder:text-[#67656d]" style={{color:'#18171d'}}/></label>
        <button disabled={busy||!brazilianBirthDateToIso(dob)} className="w-full rounded-2xl bg-orange-500 p-4 text-white">{busy?'Salvando…':'Confirmar data e continuar'}</button>
      </form>}
      {snapshot?.age_verification_status==='under_review' && <>
        <button disabled={busy} onClick={()=>void verify()} className="w-full rounded-2xl bg-orange-500 p-4 text-white">Verificar documento e idade</button>
        {snapshot.read_allowed && <button onClick={()=>setReviewOpen(false)} className="w-full p-3 text-orange-600">Continuar somente leitura</button>}
      </>}
      {snapshot?.age_verification_status==='banned_underage' && <>
        <textarea aria-label="Motivo da revisão" minLength={10} maxLength={1000} value={reason} onChange={e=>setReason(e.target.value)} className="w-full rounded-xl border p-3" placeholder="Se houver um erro, explique o que aconteceu."/>
        <button disabled={busy||reason.trim().length<10||appealSent} onClick={()=>void appeal()}>{appealSent?'Solicitação enviada':'Solicitar revisão'}</button>
      </>}
      <button onClick={()=>void signOut()} className="w-full p-3">Sair da conta</button>
    </div>
  </main>;
}
