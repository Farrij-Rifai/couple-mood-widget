import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createRelay } from '../relay/server.mjs';

test('routes only to a live poll and does not retain messages', async () => {
  const server = createRelay({ pollMs: 300 });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  const base = 'http://127.0.0.1:' + server.address().port;
  const route = 'a'.repeat(22);
  const clientA = '11111111-1111-4111-8111-111111111111';
  const clientB = '22222222-2222-4222-8222-222222222222';
  const headers = client => ({ 'X-Poll-Client': client });
  const send = (body, client = clientA) => fetch(base + '/' + route, { method: 'POST', body, headers: headers(client) });
  const poll = (client = clientB) => fetch(base + '/' + route, { headers: headers(client) });
  try {
    assert.equal((await send('opaque-prior')).status, 503);
    assert.equal((await poll()).status, 204);
    const ownPoll = poll(clientA);
    assert.equal((await send('opaque-self')).status, 503);
    const pending = poll();
    let status;
    for (let i = 0; i < 20; i++) {
      status = (await send('opaque-current')).status;
      if (status === 202) break;
      await new Promise(resolve => setTimeout(resolve, 10));
    }
    assert.equal(status, 202);
    assert.equal(await (await pending).text(), 'opaque-current');
    assert.equal((await ownPoll).status, 204);
    assert.equal((await poll()).status, 204);
    assert.equal((await send('x'.repeat(8193))).status, 413);
  } finally { await new Promise(resolve => server.close(resolve)); }
});
