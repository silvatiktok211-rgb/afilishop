import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const currentDir = path.dirname(fileURLToPath(import.meta.url));
const androidDir = path.resolve(currentDir, "..");
const repoDir = path.resolve(androidDir, "..");

const expected = {
  packageId: "app.lovable.afilishop.twa",
  host: "afilishop.lovable.app",
  origin: "https://afilishop.lovable.app",
  fingerprint:
    "70:2C:2B:51:B9:48:05:23:1F:31:BF:27:A2:09:18:32:2A:A6:92:BD:B7:2C:AD:8D:0D:F4:AB:37:95:36:40:20",
};

const errors = [];

function read(relativePath) {
  return fs.readFileSync(path.join(androidDir, relativePath), "utf8");
}

function check(condition, message) {
  if (!condition) errors.push(message);
}

const twa = JSON.parse(read("twa-manifest.json"));
const gradle = read("app/build.gradle");
const androidManifest = read("app/src/main/AndroidManifest.xml");
const strings = read("app/src/main/res/values/strings.xml");
const nativeMessagingService = read("app/src/main/java/app/lovable/afilishop/twa/NativeMessagingService.java");

check(twa.packageId === expected.packageId, "Package ID divergente.");
check(twa.host === expected.host, "Domínio TWA divergente.");
check(twa.startUrl === "/?source=android", "URL inicial Android divergente.");
check(twa.minSdkVersion === 23, "Versão mínima deve ser Android 6 (minSdk 23).");
check(twa.features?.playBilling?.enabled === true, "Google Play Billing não está habilitado.");
check(twa.enableNotifications === false, "Push delegado ao navegador deve permanecer desabilitado.");
check(twa.fallbackType === "webview", "Fallback deve usar WebView sem barra de endereço.");
check(twa.display === "standalone", "TWA deve usar display standalone.");
check(twa.fingerprints?.includes(expected.fingerprint), "Fingerprint de assinatura não está preservado.");
check(twa.webManifestUrl === `${expected.origin}/manifest.json`, "Manifesto web não aponta para produção.");
check(!JSON.stringify(twa).match(/127\.0\.0\.1|localhost/i), "Há URL local no twa-manifest.json.");

check(
  gradle.includes(`applicationId: '${expected.packageId}'`) && gradle.includes(`applicationId \"${expected.packageId}\"`),
  "Application ID divergente no Gradle.",
);
check(gradle.includes("targetSdkVersion 36"), "Target SDK deve ser 36.");
check(gradle.includes("compileSdkVersion 36"), "Compile SDK deve ser 36.");
check(gradle.includes("versionCode 3"), "Version code esperado não encontrado.");
check(gradle.includes("fallbackType: 'webview'"), "Gradle não está usando fallback WebView.");
check(gradle.includes("enableNotifications: false"), "Delegação de push ainda está ligada no Gradle.");
check(gradle.includes("com.google.firebase:firebase-messaging"), "Firebase Messaging nativo ausente.");
check(gradle.includes("com.google.androidbrowserhelper:billing"), "Dependência do Play Billing ausente.");
check(gradle.includes("minSdkVersion 23"), "Gradle deve exigir Android 6 (minSdk 23).");
check(!gradle.match(/127\.0\.0\.1|localhost/i), "Há URL local no app/build.gradle.");

check(androidManifest.includes('android:autoVerify="true"'), "Android App Links sem autoVerify.");
check(!androidManifest.match(/<manifest[^>]+\spackage=/), "Package legado presente no AndroidManifest.xml.");
check(androidManifest.includes("android.permission.POST_NOTIFICATIONS"), "Permissão de notificações ausente.");
check(androidManifest.includes(".NativeMessagingService"), "FirebaseMessagingService nativo não registrado.");
check(androidManifest.includes("com.google.firebase.MESSAGING_EVENT"), "Intent do Firebase Messaging ausente.");
check(androidManifest.includes('android:usesCleartextTraffic="false"'), "Cleartext HTTP não está bloqueado.");
check(androidManifest.includes('android:allowBackup="false"'), "Backup do wrapper Android deve ficar desabilitado.");
check(androidManifest.includes("playbilling.provider.PaymentService"), "Serviço do Play Billing ausente.");
check(nativeMessagingService.includes("NotificationCompat.Builder"), "Notificação Android nativa não implementada.");
check(nativeMessagingService.includes("FirebaseMessagingService"), "Serviço nativo não estende FirebaseMessagingService.");
check(strings.includes(expected.origin), "Digital Asset Statement não aponta para a AfiliShop.");

const assetlinksPath = process.env.AFILISHOP_ASSETLINKS_PATH
  ? path.resolve(process.env.AFILISHOP_ASSETLINKS_PATH)
  : path.join(repoDir, "public", ".well-known", "assetlinks.json");

if (fs.existsSync(assetlinksPath)) {
  const statements = JSON.parse(fs.readFileSync(assetlinksPath, "utf8"));
  const androidTarget = statements.find(
    (statement) => statement?.target?.namespace === "android_app",
  )?.target;

  check(androidTarget?.package_name === expected.packageId, "Package ID divergente no assetlinks.json.");
  check(
    androidTarget?.sha256_cert_fingerprints?.includes(expected.fingerprint),
    "Fingerprint divergente no assetlinks.json.",
  );
} else {
  errors.push(`assetlinks.json não encontrado em ${assetlinksPath}`);
}

if (errors.length > 0) {
  console.error("Configuração Android inválida:");
  for (const error of errors) console.error(`- ${error}`);
  process.exit(1);
}

console.log("Configuração Android TWA + push nativo validada com sucesso.");
