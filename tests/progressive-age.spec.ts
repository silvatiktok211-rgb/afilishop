import test from 'node:test';
import assert from 'node:assert/strict';
import {formatBrazilianBirthDate,brazilianBirthDateToIso,missingAgeInstallation} from '../src/lib/progressive-age.ts';
import {reserveAgeAttempt} from '../src/lib/srv/progressive-age.server.ts';
import {verifiedIdentityHmac} from '../src/lib/srv/age-identity.server.ts';
test('Brazilian DOB preserves15/08/1997; ISO appears only at submission',()=>{
 assert.equal(formatBrazilianBirthDate('15081997'),'15/08/1997');
 assert.equal(formatBrazilianBirthDate('15/08/1997'),'15/08/1997');
 assert.equal(brazilianBirthDateToIso('15/08/1997'),'1997-08-15');
});
test('DOB rejects invalid days, incomplete dates and invalid leap days',()=>{
 for(const value of ['31/02/1997','29/02/1997','00/08/1997','15/13/1997','15/08/97','1997-08-15'])assert.equal(brazilianBirthDateToIso(value),null);
 assert.equal(brazilianBirthDateToIso('29/02/2000'),'2000-02-29');
});
test('missing installation and RPC errors never permit a paid session',async()=>{
 assert.equal(missingAgeInstallation({code:'PGRST202'}),true);
 for(const code of ['42501','PGRST205','503','NETWORK']){
  assert.equal(missingAgeInstallation({code}),false);
  await assert.rejects(reserveAgeAttempt({rpc:async()=>({data:null,error:{code}})},'user'),/unavailable/);
 }
 for(const code of ['PGRST202','42883'])await assert.rejects(reserveAgeAttempt({rpc:async()=>({data:null,error:{code}})},'user'),/unavailable/);
});
test('enabled deployment fails closed on disabled/invalid contract',async()=>{
 await assert.rejects(reserveAgeAttempt({rpc:async()=>({data:{enabled:false},error:null})},'user'),/disabled/);
 await assert.rejects(reserveAgeAttempt({rpc:async()=>({data:{},error:null})},'user'),/invalid_contract/);
 const result={enabled:true,attempt_id:'id',review_id:'review'};
 assert.deepEqual(await reserveAgeAttempt({rpc:async()=>({data:result,error:null})},'user'),result);
});
test('identity matching is secret-bound, approved-only and rejects ambiguous documents',()=>{
 const a={status:'Approved',document_number:'123.456-789',issuing_state:'BRA',document_type:'ID'};
 const secret='a'.repeat(32),other='b'.repeat(32);
 const hash=verifiedIdentityHmac({id_verifications:[a]},secret);
 assert.match(hash!,/^[0-9a-f]{64}$/);assert.notEqual(hash,verifiedIdentityHmac({id_verifications:[a]},other));
 assert.equal(hash,verifiedIdentityHmac({id_verifications:[{...a,document_number:'123456789'}]},secret));
 assert.equal(verifiedIdentityHmac({id_verifications:[{...a,status:'Declined'}]},secret),null);
 assert.equal(verifiedIdentityHmac({id_verifications:[a,{...a,document_number:'other'}]},secret),null);
 assert.equal(verifiedIdentityHmac({id_verifications:[a]},'short'),null);
});


test('normal account is denied a reservation without creating any attempt',async()=>{
 const result={enabled:true,error:'verification_not_required'};
 assert.deepEqual(await reserveAgeAttempt({rpc:async()=>({data:result,error:null})},'user'),result);
});
