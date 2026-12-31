import { createFirebase } from "./firebase.js";
import { createWorkerRelay, response } from "./relay.js";

export interface Env {
  FIREBASE_PROJECT_ID: string;
  FIREBASE_PROJECT_NUMBER: string;
  FIREBASE_APP_ID: string;
  FIREBASE_SERVICE_ACCOUNT_JSON: string;
}

// In-memory, per-isolate cache only. No pairing records, messages, KV, D1, or R2.
let cached: { env: Env; handler: ReturnType<typeof createWorkerRelay> } | undefined;

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (new URL(request.url).pathname === "/health" && request.method === "GET") return response(200);
    try {
      if (!env.FIREBASE_PROJECT_ID || !/^\d+$/.test(env.FIREBASE_PROJECT_NUMBER ?? "") ||
          !env.FIREBASE_APP_ID?.startsWith(`1:${env.FIREBASE_PROJECT_NUMBER}:android:`) ||
          !env.FIREBASE_SERVICE_ACCOUNT_JSON) return response(503);
      if (!cached || cached.env.FIREBASE_PROJECT_ID !== env.FIREBASE_PROJECT_ID ||
          cached.env.FIREBASE_PROJECT_NUMBER !== env.FIREBASE_PROJECT_NUMBER ||
          cached.env.FIREBASE_APP_ID !== env.FIREBASE_APP_ID ||
          cached.env.FIREBASE_SERVICE_ACCOUNT_JSON !== env.FIREBASE_SERVICE_ACCOUNT_JSON) {
        cached = {
          env,
          handler: createWorkerRelay(createFirebase({
            projectId: env.FIREBASE_PROJECT_ID,
            projectNumber: env.FIREBASE_PROJECT_NUMBER,
            appId: env.FIREBASE_APP_ID,
            serviceAccountJson: env.FIREBASE_SERVICE_ACCOUNT_JSON,
          })),
        };
      }
      return await cached.handler(request);
    } catch {
      return response(503);
    }
  },
};
