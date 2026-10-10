import { createHmac } from 'node:crypto';
// Pseudonymous, server-only, optional. Never store a raw document number or photograph.
export function verifiedIdentityHmac(decision: {id_verifications?: Array<Record<string, unknown>>} | undefined, secret?:string):string|null {
  if (!secret || secret.length<32) return null;
  const keys=new Set<string>();
  for (const check of decision?.id_verifications ?? []) {
    if(check.status!=='Approved') continue;
    const number=check.document_number, country=check.issuing_state, type=check.document_type;
    if(typeof number!=='string'||typeof country!=='string'||typeof type!=='string') continue;
    const normalized=number.toUpperCase().replace(/[^A-Z0-9]/g,'');
    if(!normalized || !/^[A-Z]{3}$/.test(country.toUpperCase())) continue;
    keys.add(JSON.stringify(['afilishop-age-id-v1',country.toUpperCase(),type.toUpperCase(),normalized]));
  }
  if(keys.size!==1) return null;
  return createHmac('sha256',secret).update([...keys][0]).digest('hex');
}

