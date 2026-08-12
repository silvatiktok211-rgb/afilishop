// Browser-side PKCE helpers for Mercado Livre OAuth.
// Never imported by server code.

const VERIFIER_KEY = "ml_pkce_verifier";
const STATE_KEY = "ml_pkce_state";

function base64url(bytes: Uint8Array): string {
  let str = "";
  for (const b of bytes) str += String.fromCharCode(b);
  return btoa(str).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

export function generateVerifier(): string {
  const arr = new Uint8Array(64);
  crypto.getRandomValues(arr);
  return base64url(arr);
}

export async function challengeFromVerifier(verifier: string): Promise<string> {
  const data = new TextEncoder().encode(verifier);
  const hash = await crypto.subtle.digest("SHA-256", data);
  return base64url(new Uint8Array(hash));
}

export function saveVerifier(verifier: string) {
  sessionStorage.setItem(VERIFIER_KEY, verifier);
}

export function takeVerifier(): string | null {
  const v = sessionStorage.getItem(VERIFIER_KEY);
  if (v) sessionStorage.removeItem(VERIFIER_KEY);
  return v;
}

function generateState(): string {
  const arr = new Uint8Array(32);
  crypto.getRandomValues(arr);
  return base64url(arr);
}

function saveState(state: string) {
  sessionStorage.setItem(STATE_KEY, state);
}

export function takeOAuthState(): string | null {
  const state = sessionStorage.getItem(STATE_KEY);
  if (state) sessionStorage.removeItem(STATE_KEY);
  return state;
}

export async function buildMLAuthUrl(clientId: string, redirectUri: string): Promise<string> {
  const verifier = generateVerifier();
  const state = generateState();
  saveVerifier(verifier);
  saveState(state);
  const challenge = await challengeFromVerifier(verifier);
  const url = new URL("https://auth.mercadolivre.com.br/authorization");
  url.searchParams.set("response_type", "code");
  url.searchParams.set("client_id", clientId);
  url.searchParams.set("redirect_uri", redirectUri);
  url.searchParams.set("code_challenge", challenge);
  url.searchParams.set("code_challenge_method", "S256");
  url.searchParams.set("state", state);
  return url.toString();
}
