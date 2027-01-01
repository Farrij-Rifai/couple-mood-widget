import { createRemoteJWKSet, importPKCS8, jwtVerify, SignJWT, type JWTVerifyGetKey } from "jose";
import { RelayError, type RelayMessage } from "./relay.js";

export interface FirebaseConfig {
  projectId: string;
  projectNumber: string;
  appId: string;
  serviceAccountJson: string;
}

export interface ServiceAccount {
  project_id: string;
  client_email: string;
  private_key: string;
}

export function parseServiceAccount(json: string, projectId: string): ServiceAccount {
  const account: unknown = JSON.parse(json);
  if (typeof account !== "object" || account === null) throw new Error("Invalid service account");
  const a = account as Record<string, unknown>;
  if (
    a.project_id !== projectId || typeof a.client_email !== "string" ||
    !a.client_email.endsWith(`@${projectId}.iam.gserviceaccount.com`) ||
    typeof a.private_key !== "string" || !a.private_key.includes("BEGIN PRIVATE KEY")
  ) throw new Error("Invalid service account");
  return a as unknown as ServiceAccount;
}

export function createAppCheckVerifier(projectNumber: string, appId: string, resolver?: JWTVerifyGetKey) {
  const keys = resolver ?? createRemoteJWKSet(new URL("https://firebaseappcheck.googleapis.com/v1/jwks"), {
    timeoutDuration: 10_000,
    cacheMaxAge: 6 * 60 * 60 * 1000,
  });
  return async (token: string): Promise<void> => {
    try {
      await jwtVerify(token, keys, {
        algorithms: ["RS256"],
        typ: "JWT",
        issuer: `https://firebaseappcheck.googleapis.com/${projectNumber}`,
        audience: `projects/${projectNumber}`,
        subject: appId,
        requiredClaims: ["exp", "iat", "iss", "aud", "sub"],
      });
    } catch (error) {
      // A JWKS outage is transient and must not permanently fail an Android outbox item.
      const code = (error as { code?: string }).code;
      const invalidToken = [
        "ERR_JWS_SIGNATURE_VERIFICATION_FAILED", "ERR_JWT_EXPIRED", "ERR_JWT_CLAIM_VALIDATION_FAILED",
        "ERR_JWS_INVALID", "ERR_JWT_INVALID", "ERR_JOSE_ALG_NOT_ALLOWED", "ERR_JWKS_NO_MATCHING_KEY",
      ];
      const invalid = code && invalidToken.includes(code);
      if (!invalid) {
        const known = ["ERR_JOSE_NOT_SUPPORTED", "ERR_JWKS_TIMEOUT", "ERR_JWKS_INVALID", "ERR_JWKS_MULTIPLE_MATCHING_KEYS"];
        console.warn("relay_app_check_unavailable", code && known.includes(code) ? code : "upstream_or_runtime");
      }
      throw new RelayError(invalid ? 403 : 503);
    }
  };
}

export class GoogleFcm {
  private access?: { token: string; expires: number };
  private refreshing?: Promise<string>;
  private signingKey?: ReturnType<typeof importPKCS8>;

  constructor(
    private readonly account: ServiceAccount,
    // Workers' global fetch requires its global receiver; do not call it as a class method.
    private readonly request: typeof fetch = (input, init) => fetch(input, init),
    private readonly now: () => number = Date.now,
  ) {}

  private async accessToken(): Promise<string> {
    if (this.access && this.access.expires > this.now() + 60_000) return this.access.token;
    if (this.refreshing) return this.refreshing;
    this.refreshing = this.exchange();
    try {
      return await this.refreshing;
    } finally {
      this.refreshing = undefined;
    }
  }

  private async exchange(): Promise<string> {
    this.signingKey ??= importPKCS8(this.account.private_key, "RS256");
    const seconds = Math.floor(this.now() / 1000);
    const assertion = await new SignJWT({ scope: "https://www.googleapis.com/auth/firebase.messaging" })
      .setProtectedHeader({ alg: "RS256", typ: "JWT" })
      .setIssuer(this.account.client_email)
      .setAudience("https://oauth2.googleapis.com/token")
      .setIssuedAt(seconds)
      .setExpirationTime(seconds + 3600)
      .sign(await this.signingKey);
    const result = await this.request("https://oauth2.googleapis.com/token", {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
        assertion,
      }),
      signal: AbortSignal.timeout(10_000),
    });
    if (!result.ok) {
      console.warn("relay_oauth_rejected", result.status);
      await result.body?.cancel();
      throw new RelayError(503);
    }
    const token = await result.json() as { access_token?: unknown; expires_in?: unknown };
    if (
      typeof token.access_token !== "string" || !token.access_token ||
      typeof token.expires_in !== "number" || !Number.isFinite(token.expires_in) || token.expires_in <= 0
    ) throw new RelayError(503);
    this.access = {
      token: token.access_token,
      expires: this.now() + Math.min(token.expires_in, 3600) * 1000,
    };
    return token.access_token;
  }

  async send(message: RelayMessage): Promise<void> {
    const accessToken = await this.accessToken();
    const result = await this.request(
      `https://fcm.googleapis.com/v1/projects/${this.account.project_id}/messages:send`,
      {
        method: "POST",
        headers: { Authorization: `Bearer ${accessToken}`, "Content-Type": "application/json" },
        body: JSON.stringify({ message: {
          fid: message.fid,
          data: { v: "1", payload: message.payload },
          android: { ttl: `${message.ttlSeconds}s`, priority: message.priority },
        } }),
        signal: AbortSignal.timeout(15_000),
      },
    );
    if (result.ok) {
      await result.body?.cancel();
      return;
    }
    const retryAfter = Number(result.headers.get("Retry-After") ?? "60");
    let code = "";
    try {
      const body = await result.json() as { error?: { details?: Array<{ "@type"?: string; errorCode?: string }> } };
      code = body.error?.details?.find(d =>
        d["@type"] === "type.googleapis.com/google.firebase.fcm.v1.FcmError"
      )?.errorCode ?? "";
    } catch { /* Provider responses are never logged or returned to the client. */ }
    if (code === "UNREGISTERED" || code === "UNREGISTERED_FID") throw new RelayError(410);
    if (result.status === 400) throw new RelayError(400);
    if (result.status === 429) {
      throw new RelayError(429, Number.isFinite(retryAfter) ? Math.max(1, Math.min(retryAfter, 86400)) : 60);
    }
    if (result.status === 401) this.access = undefined;
    console.warn("relay_fcm_unavailable", result.status);
    // IAM/API/project configuration errors are not evidence of an invalid destination FID.
    throw new RelayError(503);
  }
}

export function createFirebase(config: FirebaseConfig) {
  const account = parseServiceAccount(config.serviceAccountJson, config.projectId);
  const fcm = new GoogleFcm(account);
  return {
    verify: createAppCheckVerifier(config.projectNumber, config.appId),
    send: (message: RelayMessage) => fcm.send(message),
  };
}
