export interface RelayMessage {
  fid: string;
  ttlSeconds: number;
  payload: string;
  priority: "normal" | "high";
}

export interface RelayDependencies {
  verify(token: string): Promise<void>;
  send(message: RelayMessage): Promise<void>;
}

export class RelayError extends Error {
  constructor(readonly status: number, readonly retryAfter?: number) {
    super(`Relay request failed: ${status}`);
  }
}

export function response(status: number, retryAfter?: number): Response {
  const headers = new Headers({ "Cache-Control": "no-store" });
  if (status === 429 || status === 503) {
    headers.set("Retry-After", String(retryAfter ?? 60));
  }
  if (status === 405) headers.set("Allow", "POST");
  return new Response(null, { status, headers });
}

async function readMessage(request: Request): Promise<RelayMessage> {
  if (request.headers.get("content-type")?.split(";")[0].trim() !== "application/json") {
    throw new RelayError(400);
  }
  const length = Number(request.headers.get("content-length") ?? 0);
  if (length > 8192) throw new RelayError(413);
  const reader = request.body?.getReader();
  if (!reader) throw new RelayError(400);
  const chunks: Uint8Array[] = [];
  let size = 0;
  try {
    while (true) {
      const { value, done } = await reader.read();
      if (done) break;
      size += value.byteLength;
      if (size > 8192) {
        await reader.cancel();
        throw new RelayError(413);
      }
      chunks.push(value);
    }
  } finally {
    reader.releaseLock();
  }
  const bytes = new Uint8Array(size);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }
  let body: unknown;
  try {
    body = JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(bytes));
  } catch {
    throw new RelayError(400);
  }
  if (typeof body !== "object" || body === null) throw new RelayError(400);
  const b = body as Record<string, unknown>;
  if (
    b.v !== 1 || typeof b.fid !== "string" || !/^[-_A-Za-z0-9]{22}$/.test(b.fid) ||
    typeof b.ttlSeconds !== "number" || !Number.isInteger(b.ttlSeconds) ||
    b.ttlSeconds < 1 || b.ttlSeconds > 86400 ||
    typeof b.payload !== "string" || !/^[-_A-Za-z0-9]+$/.test(b.payload) ||
    (b.priority !== undefined && b.priority !== "normal" && b.priority !== "high")
  ) throw new RelayError(400);
  // Both FCM data keys and values count toward the 4096-byte limit.
  if (9 + b.payload.length > 4096) throw new RelayError(413);
  return { fid: b.fid, ttlSeconds: b.ttlSeconds, payload: b.payload, priority: b.priority ?? "normal" };
}

export function createWorkerRelay(deps: RelayDependencies) {
  // Best-effort limits per isolate; Workers Free supplies the account daily quota.
  let active = 0;
  let windowStart = Date.now();
  let requests = 0;
  return async (request: Request): Promise<Response> => {
    const path = new URL(request.url).pathname;
    if (path === "/health" && request.method === "GET") return response(200);
    if (path !== "/v1/messages") return response(404);
    if (request.method !== "POST") return response(405);
    if (Date.now() - windowStart >= 60_000) {
      windowStart = Date.now();
      requests = 0;
    }
    if (++requests > 600 || active >= 32) return response(429);
    active++;
    try {
      const message = await readMessage(request);
      const token = request.headers.get("X-Firebase-AppCheck");
      if (!token || token.length > 4096) throw new RelayError(403);
      await deps.verify(token);
      await deps.send(message);
      return response(200);
    } catch (error) {
      if (error instanceof RelayError) return response(error.status, error.retryAfter);
      console.warn("relay_runtime_failure");
      return response(503);
    } finally {
      active--;
    }
  };
}
