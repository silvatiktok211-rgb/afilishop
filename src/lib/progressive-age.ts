export type AgeStatus = 'pending_birth_date' | 'self_declared' | 'under_review' | 'document_verified' | 'banned_underage';
export type AgeSnapshot = {
  user_id?: string; enabled: boolean; contract_version: number;
  declared_birth_date?: string | null; date_of_birth?: string | null;
  age?: number | null; age_verification_status: AgeStatus;
  suspicion_score: number; age_verified_at?: string | null;
  verification_requested_at?: string | null; review_id?: string | null;
  review_expires_at?: string | null; review_expired?: boolean;
  social_allowed: boolean; adult_allowed: boolean; read_allowed: boolean;
};
// Navigation is not authorization: sensitive actions remain guarded on the server.
export function ageGateBlocksNavigation(snapshot: AgeSnapshot | null, reviewOpen: boolean): boolean {
  if (!snapshot?.enabled) return false;
  return snapshot.read_allowed !== true ||
    (snapshot.age_verification_status === 'under_review' && reviewOpen && !snapshot.social_allowed);
}
export function ageSnapshotMatchesAccount(snapshot: AgeSnapshot | null, userId: string): boolean {
  if (!snapshot || snapshot.contract_version !== 1 || typeof snapshot.enabled !== 'boolean') return false;
  // A disabled rollout can have no assurance row yet; the authenticated RPC
  // then returns no user_id. Never accept another account's snapshot.
  return snapshot.user_id === userId || (!snapshot.enabled && snapshot.user_id == null);
}
export function ageMessage(s: AgeSnapshot): string {
  switch (s.age_verification_status) {
    case 'pending_birth_date': return 'Qual é sua data de nascimento? Precisamos dela para oferecer uma experiência adequada à sua idade.';
    case 'self_declared': return 'Data registrada. Você já pode usar o Afilishop. Algumas funções exigem 18 anos.';
    case 'document_verified': return 'Idade confirmada. Os recursos permitidos para sua faixa etária estão liberados.';
    case 'under_review': return s.review_expired
      ? 'O prazo da solicitação terminou. Você pode iniciar uma nova verificação; isso não significa que sua conta foi identificada como menor.'
      : 'Precisamos confirmar sua idade. Até concluir a verificação, você pode navegar em modo somente leitura, quando permitido.';
    case 'banned_underage': return 'O Afilishop exige pelo menos 13 anos. Esta conta não pode usar o aplicativo. Se houver um erro, solicite uma revisão.';
  }
}
// Classifies missing RPC errors for diagnostics; never authorizes a paid fallback.
export function missingAgeInstallation(error: {code?: string} | null | undefined): boolean {
  return error?.code === 'PGRST202' || error?.code === '42883';
}
export function formatBrazilianBirthDate(raw:string):string {
  return raw.replace(/[^0-9]/g,'').slice(0,8).replace(/^([0-9]{2})([0-9])/,'$1/$2').replace(/^([0-9]{2})\/([0-9]{2})([0-9])/,'$1/$2/$3');
}
export function brazilianBirthDateToIso(display:string):string|null {
  const match=/^([0-9]{2})\/([0-9]{2})\/([0-9]{4})$/.exec(display);
  if(!match)return null;
  const [,d,m,y]=match;const date=new Date(`${y}-${m}-${d}T00:00:00Z`);
  if(!Number.isFinite(date.valueOf()) || date.getUTCFullYear()!==Number(y) || date.getUTCMonth()+1!==Number(m) || date.getUTCDate()!==Number(d)) return null;
  return `${y}-${m}-${d}`;
}

