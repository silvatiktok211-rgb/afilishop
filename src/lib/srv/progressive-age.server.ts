type RpcClient = { rpc(name: string, args: Record<string, unknown>): PromiseLike<{ data: any; error: {code?: string} | null }> };
export type Reservation = { enabled: boolean; attempt_id?: string; review_id?: string; error?: string };
export async function reserveAgeAttempt(client: RpcClient, userId: string): Promise<Reservation> {
  const { data, error } = await client.rpc('reserve_progressive_age_attempt', {_user: userId});
  if (error) {
    throw new Error('progressive_age_unavailable');
  }
  if (!data || typeof data.enabled !== 'boolean') throw new Error('progressive_age_invalid_contract');
  if (data.enabled && !data.error && (typeof data.attempt_id !== 'string' || !data.attempt_id || typeof data.review_id !== 'string' || !data.review_id)) {
    throw new Error('progressive_age_invalid_contract');
  }
  // Missing/disabled policy must never fall back to a paid legacy session.
  if (!data.enabled) throw new Error('progressive_age_disabled');
  return data;
}
export function reservationHttpStatus(error: string): number {
  if (error === 'verification_rate_limited' || error === 'verification_already_started') return 429;
  if (error === 'banned_underage') return 403;
  return 409;
}

