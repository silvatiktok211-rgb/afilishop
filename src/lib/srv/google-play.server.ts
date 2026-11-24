import { createSign } from "node:crypto";

type GoogleServiceAccount = { client_email: string; private_key: string; token_uri?: string };

type GoogleSubscription = {
  subscriptionState?: string;
  latestOrderId?: string;
  lineItems?: Array<{
    productId?: string;
    expiryTime?: string;
    autoRenewingPlan?: { autoRenewEnabled?: boolean };
  }>;
};

type GoogleProductPurchase = {
  purchaseState?: number;
  consumptionState?: number;
  acknowledgementState?: number;
  orderId?: string;
  purchaseTimeMillis?: string;
  purchaseType?: number;
};

const PLAY_SCOPE = "https://www.googleapis.com/auth/androidpublisher";
const PLAY_TOKEN_URL = "https://oauth2.googleapis.com/token";
const ACTIVE_STATES = new Set([
  "SUBSCRIPTION_STATE_ACTIVE",
  "SUBSCRIPTION_STATE_IN_GRACE_PERIOD",
  "SUBSCRIPTION_STATE_CANCELED",
]);

function base64Url(value: string | Buffer) {
  return Buffer.from(value).toString("base64").replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
}

function getServiceAccount(): GoogleServiceAccount {
  const raw = process.env.GOOGLE_PLAY_SERVICE_ACCOUNT;
  if (!raw) throw new Error("Verificação do Google Play não configurada no servidor.");
  try {
    const parsed = JSON.parse(raw) as GoogleServiceAccount;
    if (!parsed.client_email || !parsed.private_key) throw new Error("missing_fields");
    return parsed;
  } catch {
    throw new Error("Credencial de serviço do Google Play inválida.");
  }
}

async function getGoogleAccessToken() {
  const serviceAccount = getServiceAccount();
  const now = Math.floor(Date.now() / 1000);
  const header = base64Url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = base64Url(JSON.stringify({
    iss: serviceAccount.client_email,
    scope: PLAY_SCOPE,
    aud: serviceAccount.token_uri || PLAY_TOKEN_URL,
    iat: now,
    exp: now + 3600,
  }));
  const signer = createSign("RSA-SHA256");
  signer.update(`${header}.${claims}`);
  signer.end();
  const assertion = `${header}.${claims}.${base64Url(signer.sign(serviceAccount.private_key))}`;

  const response = await fetch(serviceAccount.token_uri || PLAY_TOKEN_URL, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
    signal: AbortSignal.timeout(10_000),
  });
  const payload: any = await response.json().catch(() => ({}));
  if (!response.ok || !payload.access_token) throw new Error("Não foi possível autenticar a verificação no Google Play.");
  return String(payload.access_token);
}

/** Valida token, SKU e estado de acesso no Android Publisher API antes de liberar o plano. */
export async function verifyGooglePlaySubscription(purchaseToken: string, expectedSku: string) {
  const packageName = process.env.GOOGLE_PLAY_PACKAGE_NAME;
  if (!packageName) throw new Error("Nome do pacote Google Play não configurado no servidor.");
  const accessToken = await getGoogleAccessToken();
  const token = encodeURIComponent(purchaseToken);
  const endpoint = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(packageName)}/purchases/subscriptionsv2/tokens/${token}`;
  const response = await fetch(endpoint, {
    headers: { Authorization: `Bearer ${accessToken}`, Accept: "application/json" },
    signal: AbortSignal.timeout(10_000),
  });
  const purchase = await response.json().catch(() => ({})) as GoogleSubscription;
  if (!response.ok) throw new Error("A compra não foi validada pelo Google Play.");

  const lineItem = purchase.lineItems?.find((item) => item.productId === expectedSku);
  const expiresAt = lineItem?.expiryTime ? new Date(lineItem.expiryTime) : null;
  const validState = Boolean(purchase.subscriptionState && ACTIVE_STATES.has(purchase.subscriptionState));
  const validExpiry = Boolean(expiresAt && expiresAt.getTime() > Date.now());
  if (!lineItem || !validState || !validExpiry) {
    throw new Error("A compra não possui acesso ativo para o plano selecionado.");
  }

  return {
    expiresAt: expiresAt!.toISOString(),
    orderId: purchase.latestOrderId || null,
    autoRenewing: Boolean(lineItem.autoRenewingPlan?.autoRenewEnabled),
  };
}

/**
 * Valida uma compra avulsa INAPP antes de ativar um impulsionamento. O produto
 * é consumido pelo Android somente depois que esta validação server-side passa.
 */
export async function verifyGooglePlayProduct(purchaseToken: string, expectedSku: string) {
  const packageName = process.env.GOOGLE_PLAY_PACKAGE_NAME;
  if (!packageName) throw new Error("Nome do pacote Google Play não configurado no servidor.");
  if (!expectedSku) throw new Error("SKU de impulsionamento inválido.");

  const accessToken = await getGoogleAccessToken();
  const endpoint = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(packageName)}/purchases/products/${encodeURIComponent(expectedSku)}/tokens/${encodeURIComponent(purchaseToken)}`;
  const response = await fetch(endpoint, {
    headers: { Authorization: `Bearer ${accessToken}`, Accept: "application/json" },
    signal: AbortSignal.timeout(10_000),
  });
  const purchase = await response.json().catch(() => ({})) as GoogleProductPurchase;
  if (!response.ok) throw new Error("A compra avulsa não foi validada pelo Google Play.");
  if (purchase.purchaseState !== 0) throw new Error("A compra ainda não está concluída.");
  if (purchase.consumptionState === 1) throw new Error("Esta compra já foi consumida.");

  return {
    orderId: purchase.orderId || null,
    purchaseTimeMillis: purchase.purchaseTimeMillis || null,
    acknowledgementState: purchase.acknowledgementState ?? null,
  };
}
