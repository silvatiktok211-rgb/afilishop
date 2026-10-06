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

const PLAY_SCOPE = "https://www.googleapis.com/auth/androidpublisher";
const PLAY_INTEGRITY_SCOPE = "https://www.googleapis.com/auth/playintegrity";
const PLAY_TOKEN_URL = "https://oauth2.googleapis.com/token";
const INTEGRITY_FRESHNESS_MS = 2 * 60 * 1000;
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

async function getGoogleAccessToken(scope = PLAY_SCOPE) {
  const serviceAccount = getServiceAccount();
  const now = Math.floor(Date.now() / 1000);
  const header = base64Url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = base64Url(JSON.stringify({
    iss: serviceAccount.client_email,
    scope,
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


type PlayIntegrityPayload = {
  tokenPayloadExternal?: {
    requestDetails?: {
      requestPackageName?: string;
      requestHash?: string;
      timestampMillis?: string | number;
    };
    appIntegrity?: {
      appRecognitionVerdict?: string;
      packageName?: string;
    };
    deviceIntegrity?: {
      deviceRecognitionVerdict?: string[];
    };
    accountDetails?: {
      appLicensingVerdict?: string;
    };
    environmentDetails?: {
      appAccessRiskVerdict?: {
        appsDetected?: string[];
      };
      playProtectVerdict?: string;
    };
  };
};

/**
 * Decodes a Standard Play Integrity token on Google's servers and validates it
 * before an age signal is allowed to grant 18+ access.
 */
export async function verifyPlayIntegrityToken(
  integrityToken: string,
  expectedRequestHash: string,
) {
  if (!integrityToken || !expectedRequestHash) {
    throw new Error("Verificação de integridade incompleta.");
  }
  const packageName = process.env.GOOGLE_PLAY_PACKAGE_NAME;
  if (!packageName) {
    throw new Error("Nome do pacote Google Play não configurado no servidor.");
  }

  const accessToken = await getGoogleAccessToken(PLAY_INTEGRITY_SCOPE);
  const endpoint =
    `https://playintegrity.googleapis.com/v1/${encodeURIComponent(packageName)}:decodeIntegrityToken`;
  const response = await fetch(endpoint, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json",
      Accept: "application/json",
    },
    body: JSON.stringify({ integrity_token: integrityToken }),
    signal: AbortSignal.timeout(15_000),
  });
  const decoded = (await response.json().catch(() => ({}))) as PlayIntegrityPayload;
  if (!response.ok) {
    throw new Error("Não foi possível validar a integridade do aplicativo.");
  }

  const payload = decoded.tokenPayloadExternal;
  const requestDetails = payload?.requestDetails;
  const appIntegrity = payload?.appIntegrity;
  const deviceIntegrity = payload?.deviceIntegrity;
  const requestedAt = Number(requestDetails?.timestampMillis ?? 0);
  const ageMs = Date.now() - requestedAt;

  if (
    requestDetails?.requestPackageName !== packageName ||
    requestDetails?.requestHash !== expectedRequestHash ||
    !Number.isFinite(requestedAt) ||
    requestedAt <= 0 ||
    ageMs < -30_000 ||
    ageMs > INTEGRITY_FRESHNESS_MS
  ) {
    throw new Error("A verificação do aplicativo expirou ou não corresponde a esta solicitação.");
  }

  if (
    appIntegrity?.appRecognitionVerdict !== "PLAY_RECOGNIZED" ||
    (appIntegrity?.packageName && appIntegrity.packageName !== packageName)
  ) {
    throw new Error("Instale a versão oficial do AfiliShop pelo Google Play.");
  }

  const deviceVerdicts = deviceIntegrity?.deviceRecognitionVerdict ?? [];
  if (!deviceVerdicts.includes("MEETS_DEVICE_INTEGRITY")) {
    throw new Error("Não foi possível confirmar a integridade deste dispositivo.");
  }

  return {
    packageName,
    requestedAt: new Date(requestedAt).toISOString(),
  };
}


export type StartupIntegrityDecision =
  | { allowed: true; reason: "ok" }
  | { allowed: false; reason: string; message: string };

export function evaluateStartupPlayIntegrityPayload(
  decoded: PlayIntegrityPayload,
  expectedRequestHash: string,
  packageName: string,
  nowMs = Date.now(),
): StartupIntegrityDecision {
  const payload = decoded.tokenPayloadExternal;
  const requestDetails = payload?.requestDetails;
  const appIntegrity = payload?.appIntegrity;
  const deviceIntegrity = payload?.deviceIntegrity;
  const accountDetails = payload?.accountDetails;
  const environmentDetails = payload?.environmentDetails;
  const requestedAt = Number(requestDetails?.timestampMillis ?? 0);
  const ageMs = nowMs - requestedAt;

  if (
    requestDetails?.requestPackageName !== packageName ||
    requestDetails?.requestHash !== expectedRequestHash ||
    !Number.isFinite(requestedAt) ||
    requestedAt <= 0 ||
    ageMs < -30_000 ||
    ageMs > INTEGRITY_FRESHNESS_MS
  ) {
    return {
      allowed: false,
      reason: "stale_or_mismatched_request",
      message: "A verificação de segurança expirou. Tente novamente.",
    };
  }

  if (
    appIntegrity?.appRecognitionVerdict !== "PLAY_RECOGNIZED" ||
    (appIntegrity?.packageName && appIntegrity.packageName !== packageName)
  ) {
    return {
      allowed: false,
      reason: "app_not_recognized",
      message: "Instale ou atualize o AfiliShop pela Google Play para continuar.",
    };
  }

  if (accountDetails?.appLicensingVerdict !== "LICENSED") {
    return {
      allowed: false,
      reason: "app_unlicensed",
      message: "Esta instalação do AfiliShop não foi licenciada pela Google Play.",
    };
  }

  const deviceVerdicts = deviceIntegrity?.deviceRecognitionVerdict ?? [];
  if (!deviceVerdicts.includes("MEETS_DEVICE_INTEGRITY")) {
    return {
      allowed: false,
      reason: "device_integrity",
      message:
        "Este dispositivo não passou na verificação de segurança do Google Play. " +
        "O AfiliShop não pode abrir nesta configuração.",
    };
  }

  const playProtectVerdict = environmentDetails?.playProtectVerdict;
  if (playProtectVerdict === "HIGH_RISK" || playProtectVerdict === "MEDIUM_RISK") {
    return {
      allowed: false,
      reason: "play_protect_risk",
      message:
        "O Google Play Protect encontrou um aplicativo potencialmente perigoso. " +
        "Corrija os alertas do Play Protect e tente novamente.",
    };
  }

  const appsDetected = environmentDetails?.appAccessRiskVerdict?.appsDetected ?? [];
  if (appsDetected.some((value) => value.endsWith("_CONTROLLING"))) {
    return {
      allowed: false,
      reason: "controlling_app",
      message:
        "Feche aplicativos que estejam controlando o aparelho remotamente e tente novamente.",
    };
  }
  if (appsDetected.some((value) => value.endsWith("_CAPTURING"))) {
    return {
      allowed: false,
      reason: "capturing_app",
      message:
        "Feche aplicativos que estejam capturando ou gravando a tela e tente novamente.",
    };
  }
  if (appsDetected.some((value) => value.endsWith("_OVERLAYS"))) {
    return {
      allowed: false,
      reason: "overlay_app",
      message:
        "Feche aplicativos que estejam exibindo sobreposições sobre o AfiliShop e tente novamente.",
    };
  }

  return { allowed: true, reason: "ok" };
}

/**
 * Release-startup gate. The decision is made server-side from a fresh Standard
 * Play Integrity verdict. Optional environment verdicts are enforced only when
 * Google actually evaluates and returns them.
 */
export async function verifyStartupPlayIntegrity(
  integrityToken: string,
  expectedRequestHash: string,
): Promise<StartupIntegrityDecision> {
  if (!integrityToken || !expectedRequestHash) {
    return {
      allowed: false,
      reason: "invalid_request",
      message: "A verificação de segurança está incompleta.",
    };
  }

  const packageName = process.env.GOOGLE_PLAY_PACKAGE_NAME;
  if (!packageName) {
    throw new Error("Nome do pacote Google Play não configurado no servidor.");
  }

  const accessToken = await getGoogleAccessToken(PLAY_INTEGRITY_SCOPE);
  const endpoint =
    `https://playintegrity.googleapis.com/v1/${encodeURIComponent(packageName)}:decodeIntegrityToken`;
  const response = await fetch(endpoint, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json",
      Accept: "application/json",
    },
    body: JSON.stringify({ integrity_token: integrityToken }),
    signal: AbortSignal.timeout(15_000),
  });
  const decoded = (await response.json().catch(() => ({}))) as PlayIntegrityPayload;
  if (!response.ok) {
    throw new Error("Não foi possível validar a integridade do aplicativo.");
  }

  return evaluateStartupPlayIntegrityPayload(
    decoded,
    expectedRequestHash,
    packageName,
  );
}
