import { initializeApp } from "firebase/app";
import { getAuth, GoogleAuthProvider, OAuthProvider } from "firebase/auth";
import { getFirestore } from "firebase/firestore";
import { getFunctions, httpsCallable } from "firebase/functions";
import pkg from "../package.json";

// The Firebase project's web config, from the environment (see .env.example). These values are
// public by design in any deployed site; who may read the stories is decided by the project's
// Firestore rules, not by this key. With none set, the demo (`npm run demo`) still runs.
const env = import.meta.env;
const firebaseConfig = {
  apiKey: env.VITE_FIREBASE_API_KEY || "demo-api-key",
  authDomain: env.VITE_FIREBASE_AUTH_DOMAIN || "demo-project.firebaseapp.com",
  projectId: env.VITE_FIREBASE_PROJECT_ID || "demo-project",
  storageBucket: env.VITE_FIREBASE_STORAGE_BUCKET || "",
  messagingSenderId: env.VITE_FIREBASE_MESSAGING_SENDER_ID || "",
  appId: env.VITE_FIREBASE_APP_ID || "",
  measurementId: env.VITE_FIREBASE_MEASUREMENT_ID || "",
};

export const app = initializeApp(firebaseConfig);   // analytics.js sets up usage statistics on it
export const db = getFirestore(app);
export const auth = getAuth(app);                  // accounts: only for saving stories; reading needs none
export const googleProvider = new GoogleAuthProvider();
// Sign in with Apple (the same Firebase provider the iOS app uses). Apple shares the name only on
// the first sign-in, and the email may be a private relay address the reader picked.
export const appleProvider = new OAuthProvider("apple.com");
appleProvider.addScope("email");
appleProvider.addScope("name");

// Tells the server which platform and version a signed-in reader uses (it keeps
// their profile). Names come from the sign-up form. Failure is ignored: it never blocks reading.
const register = httpsCallable(getFunctions(app), "registerClient");
export function registerClient(names = {}) {
  if (!import.meta.env.PROD || import.meta.env.VITE_DEMO === "1") return Promise.resolve();
  let timeZone = "";
  try { timeZone = Intl.DateTimeFormat().resolvedOptions().timeZone || ""; } catch { /* old browser */ }
  return register({ platform: "web", appVersion: pkg.version, locale: navigator.language || "", timeZone, ...names })
    .catch(() => undefined);
}
