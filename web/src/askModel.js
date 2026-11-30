// Reads a plain-sentence question with Firebase AI Logic's hybrid inference: the browser's own
// model where it has one (Gemini Nano in Chrome), and Google's Gemini in the cloud where it doesn't.
//
// The model only says what the question is asking for (ask.js turns that into a plan). It is never
// asked for the answer and never sees the site's listings. Only the question's own words and
// today's date go to it.
//
// Firebase setup, once, in the console (docs/ask.md): turn on AI Logic with the Gemini Developer
// API, and register this site with App Check. The libraries are loaded the first time a question
// is asked, so a reader who never asks downloads none of this.
import { app } from "./firebase.js";
import { ASK_SCHEMA, CATEGORIES_ASKED, KINDS_ASKED, TOPICS, WHENS, groundedPlan, instructions, parseReply, planFromModel, planFromWords } from "./ask.js";

/** The cloud model: Gemini's fast, low-cost one, which is enough to sort a sentence into a search. */
export const CLOUD_MODEL = "gemini-3.5-flash-lite";

// App Check (AI Logic only answers apps that pass it). `npm run dev` and the demo use the debug
// provider: the browser console prints a debug token to register in the console under App Check >
// Apps > Manage debug tokens, or put a registered one in site/.env.local as
// VITE_APPCHECK_DEBUG_TOKEN (never committed). The live site would need a real provider: a
// reCAPTCHA site key, which is public, as VITE_APPCHECK_ENTERPRISE_KEY (reCAPTCHA Enterprise) or
// VITE_APPCHECK_V3_KEY in site/.env.production.
const ENTERPRISE_KEY = import.meta.env.VITE_APPCHECK_ENTERPRISE_KEY;
const V3_KEY = import.meta.env.VITE_APPCHECK_V3_KEY;
const DEBUG = import.meta.env.DEV;

/**
 * Whether a question may go to Gemini when the browser can't read it itself. The site run locally
 * only, for now: the live site reads a question in the browser, or by its words, and sends nothing
 * to Google (the iPhone's rule for App Store builds, and Android's for Play builds).
 *
 * Three things have to be true before the live site may, and all three are the owner's call: the
 * privacy page says so, the site has a real App Check provider (a reCAPTCHA key above, not a debug
 * token), and the owner turns it on with VITE_ASK_CLOUD=1 in site/.env.production.
 */
export const usesCloud = DEBUG || (import.meta.env.VITE_ASK_CLOUD === "1" && Boolean(ENTERPRISE_KEY || V3_KEY));

// The browser's model is asked for text only, in English: nothing here needs pictures.
const TEXT_ONLY = {
  expectedInputs: [{ type: "text", languages: ["en"] }],
  expectedOutputs: [{ type: "text", languages: ["en"] }],
};
const WAIT_MS = 30000;   // a model that has not answered by then is given up on

/**
 * Whether this browser has a model of its own: "available", "downloadable" (it could have one),
 * "downloading", or "unavailable" (every browser but desktop Chrome and its kin, today).
 */
export async function deviceModel() {
  try {
    return (await globalThis.LanguageModel?.availability(TEXT_ONLY)) ?? "unavailable";
  } catch {
    return "unavailable";
  }
}

// Chrome fetches its model the first time a page asks for one, and only after a click or a key
// press. Asking is one, so the download starts here and a later question is read in the browser.
function startDownload() {
  try {
    globalThis.LanguageModel.create(TEXT_ONLY).then((session) => session.destroy?.()).catch(() => undefined);
  } catch { /* no model to fetch */ }
}

let firebase;   // the AI Logic library and this app's handle on it, loaded once
function load() {
  firebase ??= (async () => {
    const [lib, appCheck] = await Promise.all([import("firebase/ai"), usesCloud ? import("firebase/app-check") : null]);
    if (appCheck) {
      try {
        if (DEBUG) self.FIREBASE_APPCHECK_DEBUG_TOKEN = import.meta.env.VITE_APPCHECK_DEBUG_TOKEN || true;
        const provider = ENTERPRISE_KEY ? new appCheck.ReCaptchaEnterpriseProvider(ENTERPRISE_KEY)
          : V3_KEY ? new appCheck.ReCaptchaV3Provider(V3_KEY)
          // Debug only: the debug token stands in, and this provider is never asked.
          : new appCheck.CustomProvider({ getToken: () => Promise.reject(new Error("App Check: debug token only")) });
        appCheck.initializeAppCheck(app, { provider, isTokenAutoRefreshEnabled: false });
      } catch (error) {
        console.debug("[ask] App Check was not set up:", error);
      }
    }
    return { lib, ai: lib.getAI(app, { backend: new lib.GoogleAIBackend() }) };
  })();
  return firebase;
}

/** The form for the cloud model, in Firebase's own schema type (the browser's model takes ASK_SCHEMA as it is). */
function cloudSchema({ Schema }) {
  const list = (values) => Schema.array({ items: Schema.enumString({ enum: values }) });
  return Schema.object({
    properties: {
      topics: list(TOPICS),
      when: Schema.enumString({ enum: WHENS }),
      eventKinds: list(KINDS_ASKED),
      categories: list(CATEGORIES_ASKED),
      keywords: Schema.array({ items: Schema.string(), maxItems: 4 }),
      freeOnly: Schema.boolean(),
    },
  });
}

/** One try, with Firebase AI Logic choosing the model by `mode`. Returns the plan and what read it. */
async function readWith(mode, question, now) {
  const { lib, ai } = await load();
  // Hybrid inference: one model handle, the same form given once for each side.
  const model = lib.getGenerativeModel(ai, {
    mode: lib.InferenceMode[mode],
    inCloudParams: {
      model: CLOUD_MODEL,
      generationConfig: { responseMimeType: "application/json", responseSchema: cloudSchema(lib), temperature: 0 },
    },
    onDeviceParams: { createOptions: { ...TEXT_ONLY }, promptOptions: { responseConstraint: ASK_SCHEMA } },
  });
  // The browser's model takes no separate instructions: they go ahead of the question, as one prompt.
  const prompt = `${instructions(now)}\n\nThe reader's question: ${question}`;
  let timer;
  const late = new Promise((_, reject) => { timer = setTimeout(() => reject(new Error("the model took too long")), WAIT_MS); });
  try {
    const { response } = await Promise.race([model.generateContent(prompt), late]);
    return {
      // What the model hands back is cleaned, then held to the question's own words.
      plan: groundedPlan(planFromModel(parseReply(response.text())), question),
      engine: response.inferenceSource === lib.InferenceSource.ON_DEVICE ? "on_device" : "cloud",
    };
  } finally {
    clearTimeout(timer);
  }
}

async function read(question, now) {
  const device = await deviceModel();
  if (device === "downloadable" || device === "downloading") startDownload();
  const hasDevice = device === "available";
  // PREFER_ON_DEVICE is the hybrid route: the browser's model when it is ready, Gemini when it isn't.
  // If the browser's model then fails on this question, Gemini gets one try of its own.
  const routes = usesCloud ? ["PREFER_ON_DEVICE", ...(hasDevice ? ["ONLY_IN_CLOUD"] : [])] : hasDevice ? ["ONLY_ON_DEVICE"] : [];
  for (const mode of routes) {
    try {
      return { ...(await readWith(mode, question, now)), device };
    } catch (error) {
      console.debug(`[ask] ${mode} could not read the question:`, error);
    }
  }
  // No model could be asked, or none answered: the question's words are looked up as they are.
  return { plan: planFromWords(question), engine: "words", device };
}

const readings = new Map();
/**
 * Reads the question: { plan, engine: "on_device" | "cloud" | "words", device }. Never fails: with
 * no model to ask, it reads the words as they are. A question is read once however often it is shown.
 */
export function readQuestion(question, now = new Date()) {
  if (!readings.has(question)) {
    const reading = read(question, now);
    readings.set(question, reading);
    // A question no model could read is tried again the next time it is asked.
    reading.then(({ engine }) => engine === "words" && readings.delete(question));
  }
  return readings.get(question);
}
