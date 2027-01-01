import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createLocalJWKSet, exportJWK, exportPKCS8, generateKeyPair, jwtVerify, SignJWT } from 'jose';
import { createAppCheckVerifier, GoogleFcm, parseServiceAccount } from '../dist/firebase.js';
import { RelayError } from '../dist/relay.js';

const { publicKey, privateKey } = await generateKeyPair('RS256', { extractable: true });
const jwk = { ...await exportJWK(publicKey), kid: 'functional-test-key', alg: 'RS256', use: 'sig' };
const resolver = createLocalJWKSet({ keys: [jwk] });
const appId = '1:123456789:android:abcdef';
const account = { project_id: 'test-project', client_email: 'relay@test-project.iam.gserviceaccount.com',
  private_key: await exportPKCS8(privateKey) };
const packet = { fid: 'c123456789012345678901', ttlSeconds: 86400, payload: 'YWJjZA', priority: 'high' };
async function appToken(overrides = {}) {
  const now = Math.floor(Date.now() / 1000);
  return new SignJWT({ iss: 'https://firebaseappcheck.googleapis.com/123456789',
    aud: ['projects/123456789'], sub: appId, iat: now, exp: now + 3600, ...overrides })
    .setProtectedHeader({ alg: 'RS256', typ: 'JWT', kid: jwk.kid }).sign(privateKey);
}

test('App Check verifies the documented project and Android app claims', async () => {
  const verify = createAppCheckVerifier('123456789', appId, resolver);
  await verify(await appToken());
  for (const claims of [ { iss: 'https://firebaseappcheck.googleapis.com/999' },
    { aud: ['projects/999'] }, { sub: 'another-app' }, { exp: 1 } ]) {
    await assert.rejects(verify(await appToken(claims)), e => e instanceof RelayError && e.status === 403);
  }
});

test('App Check JWKS availability errors remain retryable', async () => {
  const verify = createAppCheckVerifier('123456789', appId, async () => { throw new TypeError('network'); });
  await assert.rejects(verify(await appToken()), e => e instanceof RelayError && e.status === 503);
});

test('Service account must belong to the configured Firebase project', () => {
  assert.equal(parseServiceAccount(JSON.stringify(account), 'test-project').client_email, account.client_email);
  assert.throws(() => parseServiceAccount(JSON.stringify(account), 'another-project'));
  assert.throws(() => parseServiceAccount(JSON.stringify({ project_id: 'test-project' }), 'test-project'));
});

test('Google OAuth exchange and FCM HTTP v1 body match the application contract', async () => {
  let oauthCalls = 0;
  let sends = 0;
  let now = 1800000000000;
  const mock = async (url, init) => {
    if (url === 'https://oauth2.googleapis.com/token') {
      oauthCalls++;
      const form = new URLSearchParams(init.body);
      assert.equal(form.get('grant_type'), 'urn:ietf:params:oauth:grant-type:jwt-bearer');
      const { payload } = await jwtVerify(form.get('assertion'), publicKey, {
        algorithms: ['RS256'], issuer: account.client_email, audience: url, currentDate: new Date(now),
      });
      assert.equal(payload.scope, 'https://www.googleapis.com/auth/firebase.messaging');
      assert.equal(payload.exp - payload.iat, 3600);
      return Response.json({ access_token: 'test-access-token', expires_in: 3600 });
    }
    sends++;
    assert.equal(url, 'https://fcm.googleapis.com/v1/projects/test-project/messages:send');
    assert.equal(init.headers.Authorization, 'Bearer test-access-token');
    assert.deepEqual(JSON.parse(init.body), { message: { fid: packet.fid,
      data: { v: '1', payload: packet.payload }, android: { ttl: '86400s', priority: 'high' } } });
    return Response.json({ name: 'projects/test-project/messages/1' });
  };
  const fcm = new GoogleFcm(account, mock, () => now);
  await Promise.all([fcm.send(packet), fcm.send(packet)]);
  assert.equal(oauthCalls, 1);
  assert.equal(sends, 2);
  now += 3600_000;
  await fcm.send(packet);
  assert.equal(oauthCalls, 2);
});

test('FCM errors distinguish invalid destinations, throttling and server configuration', async () => {
  for (const [http, code, expected] of [
    [404, 'UNREGISTERED', 410], [404, 'UNREGISTERED_FID', 410], [400, 'INVALID_ARGUMENT', 400],
    [429, 'QUOTA_EXCEEDED', 429], [403, 'SENDER_ID_MISMATCH', 503], [404, '', 503], [500, '', 503],
  ]) {
    const fcm = new GoogleFcm(account, async url => {
      if (url.endsWith('/token')) return Response.json({ access_token: 'test-token', expires_in: 3600 });
      return Response.json({ error: { details: [{ '@type': 'type.googleapis.com/google.firebase.fcm.v1.FcmError', errorCode: code }] } },
        { status: http, headers: { 'Retry-After': '120' } });
    });
    await assert.rejects(fcm.send(packet), e => e instanceof RelayError && e.status === expected &&
      (expected !== 429 || e.retryAfter === 120));
  }
});

test('Default transport calls global fetch without a class receiver on Workers', async t => {
  let calls = 0;
  t.mock.method(globalThis, 'fetch', function (url) {
    assert.ok(this === undefined || this === globalThis, 'fetch must retain its global receiver');
    calls++;
    return Promise.resolve(url.endsWith('/token')
      ? Response.json({ access_token: 'test-token', expires_in: 3600 })
      : Response.json({ name: 'projects/test-project/messages/1' }));
  });
  await new GoogleFcm(account).send(packet);
  assert.equal(calls, 2);
});

test('OAuth failures and malformed OAuth responses do not send to FCM', async () => {
  for (const result of [Response.json({ error: 'invalid_grant' }, { status: 400 }),
    Response.json({ access_token: 'test-token', expires_in: 0 })]) {
    let calls = 0;
    const fcm = new GoogleFcm(account, async () => { calls++; return result; });
    await assert.rejects(fcm.send(packet), e => e instanceof RelayError && e.status === 503);
    assert.equal(calls, 1);
  }
});
