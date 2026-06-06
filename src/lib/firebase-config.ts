// Firebase Web SDK config — preencha o appId no Firebase Console
// (Configurações do Projeto → Seus apps → Web → SDK setup and configuration)
export const firebaseConfig = {
  apiKey: "AIzaSyAncGPwD4Rcbb9n3pWn2kJ3aKWiA69WScM",
  authDomain: "afileweb.firebaseapp.com",
  projectId: "afileweb",
  storageBucket: "afileweb.appspot.com",
  messagingSenderId: "905925231062",
  appId: "1:905925231062:web:REPLACE_ME", // ⚠️ Substituir pelo appId real do Firebase Console
};

// VAPID public key (Cloud Messaging → Web configuration → Web Push certificates)
export const VAPID_PUBLIC_KEY =
  "BIrok3q_Az4HrpqN1mENXqBISRx9aGFPicHktsUYUDdEZICxzHqzah7WSJFt1z498YzOgBTOSrSr-DJvXOolECA";
