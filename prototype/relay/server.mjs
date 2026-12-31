import { createServer } from 'node:http';
import { pathToFileURL } from 'node:url';

export function createRelay({ pollMs = 18000, maxPolls = 128 } = {}) {
  // Only references to open responses are retained. No message queue or subscriber registry.
  const listeners = new Map();
  let active = 0;
  return createServer({ requestTimeout: 12000, headersTimeout: 10000, maxHeaderSize: 4096 }, (req, res) => {
    const route = req.url?.match(/^\/([A-Za-z0-9_-]{22})$/)?.[1];
    const end = status => { res.writeHead(status, { 'Cache-Control': 'no-store' }); res.end(); };
    if (!route) return end(404);
    const client = req.headers["x-poll-client"];
    if (typeof client !== "string" || !/^[a-f0-9-]{36}$/.test(client)) return end(400);
    if (req.method === 'GET') {
      if (active >= maxPolls) return end(503);
      const set = listeners.get(route) ?? new Map();
      listeners.set(route, set);
      set.set(res, client);
      active++;
      const timeout = setTimeout(() => end(204), pollMs);
      const detach = () => {
        clearTimeout(timeout);
        if (set.delete(res)) active--;
        if (set.size === 0 && listeners.get(route) === set) listeners.delete(route);
      };
      res.once('close', detach);
      res.once('finish', detach);
    } else if (req.method === 'POST') {
      let size = 0;
      const chunks = [];
      req.on('error', () => { if (!res.headersSent) end(400); });
      req.on('data', chunk => {
        if (size <= 8192) {
          size += chunk.length;
          if (size > 8192) end(413);
          else chunks.push(chunk);
        }
      });
      req.on('end', () => {
        if (size > 8192) return;
        if (!size) return end(400);
        const set = listeners.get(route);
        if (!set?.size) return end(503);
        const payload = Buffer.concat(chunks);
        let delivered = false;
        for (const [listener, source] of [...set]) {
          if (client === source || listener.destroyed || listener.writableEnded) continue;
          delivered = true;
          listener.writeHead(200, { 'Content-Type': 'text/plain; charset=utf-8', 'Cache-Control': 'no-store' });
          listener.end(payload);
        }
        end(delivered ? 202 : 503);
      });
    } else end(405);
  });
}
if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const host = process.env.HOST || '127.0.0.1';
  const port = Number(process.env.PORT || 8787);
  createRelay().listen(port, host, () => console.log('Pairing relay listening on %s:%d', host, port));
}
