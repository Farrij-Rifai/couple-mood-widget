import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createWorkerRelay, RelayError } from '../dist/relay.js';
import worker from '../dist/index.js';

const body = { v: 1, fid: 'c123456789012345678901', ttlSeconds: 86400, payload: 'YWJjZA' };
const request = (b = body, token = 'valid') => new Request('https://relay.example/v1/messages', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json', ...(token ? { 'X-Firebase-AppCheck': token } : {}) },
  body: JSON.stringify(b),
});
function setup(send = async () => {}) {
  const calls = [];
  const handle = createWorkerRelay({
    verify: async token => { if (token !== 'valid') throw new RelayError(403); },
    send: async message => { calls.push(message); await send(message); },
  });
  return { calls, handle };
}

test('Worker acknowledges only after the FCM send completes', async () => {
  let finish;
  const pending = new Promise(resolve => { finish = resolve; });
  const s = setup(() => pending);
  let completed = false;
  const result = s.handle(request()).then(r => { completed = true; return r; });
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(completed, false);
  finish();
  assert.equal((await result).status, 200);
  assert.deepEqual(s.calls, [{ fid: body.fid, ttlSeconds: body.ttlSeconds, payload: body.payload, priority: 'normal' }]);
});

test('Worker forwards high priority for visible notifications and rejects unknown priorities', async () => {
  const s = setup();
  assert.equal((await s.handle(request({ ...body, priority: 'high' }))).status, 200);
  assert.equal(s.calls[0].priority, 'high');
  for (const priority of ['urgent', null, 1]) {
    assert.equal((await s.handle(request({ ...body, priority }))).status, 400);
  }
  assert.equal(s.calls.length, 1);
});

test('Worker rejects missing proof and malformed data without an FCM send', async () => {
  const s = setup();
  assert.equal((await s.handle(request(body, ''))).status, 403);
  assert.equal((await s.handle(request(body, 'wrong'))).status, 403);
  for (const b of [null, [], { ...body, v: 2 }, { ...body, fid: 'bad' },
    { ...body, ttlSeconds: 0 }, { ...body, ttlSeconds: 86401 }, { ...body, ttlSeconds: 1.5 },
    { ...body, payload: 'not valid' }]) {
    assert.equal((await s.handle(request(b))).status, 400);
  }
  assert.equal(s.calls.length, 0);
});

test('Worker enforces exact FCM data and streaming body limits', async () => {
  const s = setup();
  assert.equal((await s.handle(request({ ...body, payload: 'x'.repeat(4087) }))).status, 200);
  assert.equal((await s.handle(request({ ...body, payload: 'x'.repeat(4088) }))).status, 413);
  const oversized = new Request('https://relay.example/v1/messages', {
    method: 'POST', headers: { 'Content-Type': 'application/json', 'X-Firebase-AppCheck': 'valid' },
    body: new ReadableStream({ start(c) { c.enqueue(new Uint8Array(8193)); c.close(); } }),
    duplex: 'half',
  });
  assert.equal((await s.handle(oversized)).status, 413);
  assert.equal(s.calls.length, 1);
});

test('Worker returns contract error statuses, Retry-After, and no cache', async () => {
  for (const status of [400, 410, 413, 429, 503]) {
    const s = setup(async () => { throw new RelayError(status, 120); });
    const result = await s.handle(request());
    assert.equal(result.status, status);
    assert.equal(result.headers.get('Cache-Control'), 'no-store');
    assert.equal(result.headers.get('Retry-After'), [429, 503].includes(status) ? '120' : null);
  }
});

test('Worker has liveness endpoint and returns 503 for incomplete Firebase configuration', async () => {
  assert.equal((await worker.fetch(new Request('https://relay.example/health'), {})).status, 200);
  assert.equal((await worker.fetch(request(), {})).status, 503);
  const s = setup();
  assert.equal((await s.handle(new Request('https://relay.example/missing'))).status, 404);
  const result = await s.handle(new Request('https://relay.example/v1/messages'));
  assert.equal(result.status, 405);
  assert.equal(result.headers.get('Allow'), 'POST');
});

test('Worker releases concurrency slots after upstream failures', async () => {
  let release;
  const pending = new Promise(resolve => { release = resolve; });
  const s = setup(async () => { await pending; throw new RelayError(503); });
  const inFlight = Array.from({ length: 32 }, () => s.handle(request()));
  assert.equal((await s.handle(request())).status, 429);
  release();
  assert.ok((await Promise.all(inFlight)).every(r => r.status === 503));
  assert.equal((await s.handle(request())).status, 503);
});
