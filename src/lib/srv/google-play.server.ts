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

type GoogleOneTimeProduct = {
  productLineItem?: Array<{
    productId?: string;
    productOfferDetails?: { consumptionState?: string };
  }>;
  purchaseStateContext?: { purchaseState?: string };
  orderId?: string;
  obfuscatedExternalAccountId?: string;
  obfuscatedExternalProfileId?: string;
  purchaseCompletionTime?: string;
  acknowledgementState?: string;
  regionCode?: string;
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

/** Verifica um produto único no backend antes de criar qualquer direito de campanha. */
export async function verifyGooglePlayOneTimeProduct(
  purchaseToken: string,
  expectedSku: string,
  expectedUserId: string,
  expectedCampaignId: string,
) {
  const packageName = process.env.GOOGLE_PLAY_PACKAGE_NAME;
  if (!packageName) throw new Error("Nome do pacote Google Play não configurado no servidor.");
  const accessToken = await getGoogleAccessToken();
  const endpoint = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(packageName)}/purchases/productsv2/tokens/${encodeURIComponent(purchaseToken)}`;
  const response = await fetch(endpoint, {
    headers: { Authorization: `Bearer ${accessToken}`, Accept: "application/json" },
    signal: AbortSignal.timeout(10_000),
  });
  const purchase = await response.json().catch(() => ({})) as GoogleOneTimeProduct;
  if (!response.ok) throw new Error("A compra do destaque não foi validada pelo Google Play.");

  const lineItem = purchase.productLineItem?.find((item) => item.productId === expectedSku);
  if (!lineItem || purchase.purchaseStateContext?.purchaseState !== "PURCHASED") {
    throw new Error("O pagamento do destaque ainda não foi concluído.");
  }
  if (purchase.obfuscatedExternalAccountId !== expectedUserId ||
      purchase.obfuscatedExternalProfileId !== expectedCampaignId) {
    throw new Error("A compra não pertence a esta conta ou campanha.");
  }
  return {
    orderId: purchase.orderId || null,
    completedAt: purchase.purchaseCompletionTime || null,
    regionCode: purchase.regionCode || null,
    alreadyConsumed:
      lineItem.productOfferDetails?.consumptionState === "CONSUMPTION_STATE_CONSUMED",
    raw: purchase,
  };
}

/** Consome no servidor somente depois que a campanha e o pagamento foram persistidos. */
export async function consumeGooglePlayOneTimeProduct(
  purchaseToken: string,
  productId: string,
) {
  const packageName = process.env.GOOGLE_PLAY_PACKAGE_NAME;
  if (!packageName) throw new Error("Nome do pacote Google Play não configurado no servidor.");
  const accessToken = await getGoogleAccessToken();
  const endpoint = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(packageName)}/purchases/products/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(purchaseToken)}:consume`;
  const response = await fetch(endpoint, {
    method: "POST",
    headers: { Authorization: `Bearer ${accessToken}`, Accept: "application/json" },
    signal: AbortSignal.timeout(10_000),
  });
  if (!response.ok) {
    const detail = await response.text().catch(() => "");
    throw new Error(`A campanha foi salva, mas a confirmação final no Google Play precisa ser repetida. ${detail.slice(0, 120)}`.trim());
  }
}

/** Efetua a devolução financeira real; somente o backend com conta de serviço chama esta rota. */
export async function refundGooglePlayOrder(orderId: string) {
  const packageName = process.env.GOOGLE_PLAY_PACKAGE_NAME;
  if (!packageName) throw new Error("Nome do pacote Google Play não configurado no servidor.");
  if (!orderId) throw new Error("Pedido do Google Play não encontrado para reembolso.");
  const accessToken = await getGoogleAccessToken();
  const endpoint = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(packageName)}/orders/${encodeURIComponent(orderId)}:refund?revoke=true`;
  const response = await fetch(endpoint, {
    method: "POST",
    headers: { Authorization: `Bearer ${accessToken}`, Accept: "application/json" },
    signal: AbortSignal.timeout(10_000),
  });
  if (!response.ok) {
    const detail = await response.text().catch(() => "");
    throw new Error(`O Google Play recusou o reembolso. ${detail.slice(0, 160)}`.trim());
  }
}
