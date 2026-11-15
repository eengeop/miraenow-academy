import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { DatabaseSync } from 'node:sqlite';
import test from 'node:test';
import { handleAdminRequest } from '../cloudflare/admin-worker.js';
import { resolveLink, linkLifetimeMs } from '../cloudflare/link-store.js';
import { purgeAbandonedUploads } from '../cloudflare/retention.js';

const now = Date.UTC(2026, 10, 15);
const base = 'https://admin.example.workers.dev';
const png = Uint8Array.from([137, 80, 78, 71, 13, 10, 26, 10, 0, 0]);
const jpeg = Uint8Array.from([255, 216, 255, 217]);
const schema = await readFile(new URL('../cloudflare/schema.sql', import.meta.url), 'utf8');

function setup() {
  const sqlite = new DatabaseSync(':memory:');
  sqlite.exec(schema);
  const objects = new Map();
  const calls = { batches: 0 };
  const bind = (sql, args) => ({
    first: async () => sqlite.prepare(sql).get(...args) || null,
    all: async () => ({ results: sqlite.prepare(sql).all(...args) }),
    run: async () => ({ meta: { changes: sqlite.prepare(sql).run(...args).changes } }),
    execute: () => sqlite.prepare(sql).run(...args),
  });
  const env = {
    PUBLIC_NOTICE_BASE_URL: 'https://parent.example.workers.dev',
    LINK_DERIVATION_KEY: Buffer.alloc(32, 7).toString('base64'),
    DB: {
      prepare: (sql) => ({ bind: (...args) => bind(sql, args) }),
      batch: async (statements) => {
        calls.batches++;
        sqlite.exec('BEGIN');
        try { const result = statements.map((statement) => statement.execute()); sqlite.exec('COMMIT'); return result; }
        catch (error) { sqlite.exec('ROLLBACK'); throw error; }
      },
    },
    NOTICES: {
      put: async (key, bytes) => objects.set(key, bytes),
      head: async (key) => objects.has(key) ? { size: objects.get(key).bytes.length, httpMetadata: { contentType: objects.get(key).type } } : null,
      get: async (key) => objects.has(key) ? { arrayBuffer: async () => objects.get(key).bytes } : null,
      delete: async (key) => objects.delete(key),
    },
  };
  return {
    env, objects, calls,
    storedMetadata: () => JSON.stringify({
      notices: sqlite.prepare('SELECT * FROM notices').all(),
      links: sqlite.prepare('SELECT * FROM links').all(),
    }),
    close: () => sqlite.close(),
  };
}

const request = (path, options) => new Request(base + path, options);
const access = { access: { aud: 'fictional-access-app' } };

test('admin Worker denies every route without Cloudflare Access context', async () => {
  const { env, objects, close } = setup();
  try {
    const form = new FormData();
    form.set('studentName', '가상 학생');
    form.set('file', new File([png], 'fictional.png', { type: 'image/png' }));
    for (const [path, options] of [
      ['/', {}], ['/api/notices', {}],
      ['/api/notices', { method: 'POST', headers: { Origin: base }, body: form }],
    ]) {
      assert.equal((await handleAdminRequest(request(path, options), env, {}, now)).status, 403);
    }
    assert.equal(objects.size, 0);
  } finally { close(); }
});

test('student URLs remain available in the admin list until revoked or expired', async () => {
  const { env, objects, storedMetadata, close } = setup();
  try {
    const urls = [];
    for (const name of ['가상 학생 A', '가상 학생 B', '가상 학생 C']) {
      const form = new FormData();
      form.set('studentName', name);
      form.set('file', new File([png], 'fictional.png', { type: 'image/png' }));
      const response = await handleAdminRequest(request('/api/notices', { method: 'POST', headers: { Origin: base }, body: form }), env, access, now);
      assert.equal(response.status, 201);
      const body = await response.json();
      assert.equal(body.studentName, name);
      assert.equal(body.expiresAt, now + linkLifetimeMs);
      urls.push(body.url);
    }
    assert.equal(new Set(urls).size, 3);
    assert.equal(objects.size, 3);
    const listed = await (await handleAdminRequest(request('/api/notices'), env, access, now)).json();
    assert.deepEqual(new Set(listed.notices.map((n) => n.studentName)), new Set(['가상 학생 A', '가상 학생 B', '가상 학생 C']));
    assert.deepEqual(new Set(listed.notices.map((n) => n.url)), new Set(urls));
    assert.ok(urls.every((url) => !storedMetadata().includes(url.split('/').at(-1))));
    const [first, second] = urls.map((url) => url.split('/').at(-1));
    const firstNotice = await resolveLink(env.DB, first, now);
    const secondNotice = await resolveLink(env.DB, second, now);
    assert.notEqual(firstNotice.id, secondNotice.id);
    assert.equal((await handleAdminRequest(request(`/api/notices/${firstNotice.id}/revoke`, { method: 'POST', headers: { Origin: base } }), env, access, now)).status, 200);
    assert.equal(await resolveLink(env.DB, first, now), null);
    assert.ok(await resolveLink(env.DB, second, now));
    const afterRevoke = await (await handleAdminRequest(request('/api/notices'), env, access, now)).json();
    assert.equal(afterRevoke.notices.find((item) => item.id === firstNotice.id), undefined);
    assert.equal(afterRevoke.notices.length, 2);
    assert.equal(objects.size, 3);
    const reissued = await (await handleAdminRequest(request(`/api/notices/${firstNotice.id}/reissue`, { method: 'POST', headers: { Origin: base } }), env, access, now + 1000)).json();
    assert.ok(await resolveLink(env.DB, reissued.url.split('/').at(-1), now + 1000));
    assert.equal(await resolveLink(env.DB, reissued.url.split('/').at(-1), now + linkLifetimeMs), null);
    const afterReissue = await (await handleAdminRequest(request('/api/notices'), env, access, now + 1000)).json();
    assert.equal(afterReissue.notices.find((item) => item.id === firstNotice.id).url, reissued.url);
    assert.deepEqual((await (await handleAdminRequest(request('/api/notices'), env, access, now + linkLifetimeMs)).json()).notices, []);
  } finally { close(); }
});

test('upload rejects cross-origin, invalid bytes and oversized files', async () => {
  const { env, objects, close } = setup();
  try {
    const form = new FormData();
    form.set('studentName', '가상 학생');
    form.set('file', new File(['wrong'], 'fake.png', { type: 'image/png' }));
    assert.equal((await handleAdminRequest(request('/api/notices', { method: 'POST', body: form, headers: { Origin: 'https://other.example' } }), env, access, now)).status, 403);
    assert.equal((await handleAdminRequest(request('/api/notices', { method: 'POST', body: form, headers: { Origin: base } }), env, access, now)).status, 400);
    assert.equal(objects.size, 0);
  } finally { close(); }
});

test('stale admin pages cannot register large images without trying the preview flow', async () => {
  const { env, objects, close } = setup();
  try {
    const form = new FormData();
    form.set('studentName', '가상 학생');
    form.set('file', new File([png, new Uint8Array(1024 * 1024)], 'large-fictional.png', { type: 'image/png' }));
    const stale = await handleAdminRequest(request('/api/notices', { method: 'POST', headers: { Origin: base }, body: form }), env, access, now);
    assert.equal(stale.status, 409);
    assert.match((await stale.json()).error, /새로고침/);
    assert.equal(objects.size, 0);
    form.set('uploadVersion', 'preview-v1');
    const current = await handleAdminRequest(request('/api/notices', { method: 'POST', headers: { Origin: base }, body: form }), env, access, now);
    assert.equal(current.status, 201);
    assert.equal(objects.size, 1);
  } finally { close(); }
});

test('image upload stores a private preview beside the original and rejects malformed previews', async () => {
  const { env, objects, calls, storedMetadata, close } = setup();
  try {
    let inFlight = 0;
    let maxInFlight = 0;
    env.NOTICES.put = async (key, bytes) => {
      inFlight++;
      maxInFlight = Math.max(maxInFlight, inFlight);
      await new Promise((resolve) => setTimeout(resolve, 5));
      objects.set(key, bytes);
      inFlight--;
    };
    const form = new FormData();
    form.set('studentName', '가상 학생');
    form.set('file', new File([png], 'fictional.png', { type: 'image/png' }));
    form.set('preview', new File([jpeg], 'preview.jpg', { type: 'image/jpeg' }));
    const response = await handleAdminRequest(request('/api/notices', { method: 'POST', headers: { Origin: base }, body: form }), env, access, now);
    assert.equal(response.status, 201);
    assert.match(response.headers.get('Server-Timing'), /receive;dur=[0-9.]+, validate;dur=[0-9.]+, storage;dur=[0-9.]+, database;dur=[0-9.]+/);
    const { url } = await response.json();
    const notice = await resolveLink(env.DB, url.split('/').at(-1), now);
    assert.equal(notice.mimeType, 'image/png');
    assert.match(notice.previewKey, /-preview\.jpg$/);
    assert.deepEqual(objects.get(notice.objectKey), png);
    assert.deepEqual(objects.get(notice.previewKey), jpeg);
    assert.ok(storedMetadata().includes(notice.previewKey));
    assert.equal(maxInFlight, 2);
    assert.equal(calls.batches, 1);

    form.set('preview', new File(['bad'], 'bad.jpg', { type: 'image/jpeg' }));
    assert.equal((await handleAdminRequest(request('/api/notices', { method: 'POST', headers: { Origin: base }, body: form }), env, access, now)).status, 400);
    assert.equal(objects.size, 2);
  } finally { close(); }
});

test('failed preview upload removes the original and does not create a link', async () => {
  const { env, objects, storedMetadata, close } = setup();
  try {
    const put = env.NOTICES.put;
    env.NOTICES.put = async (key, bytes) => {
      if (key.endsWith('-preview.jpg')) throw new Error('R2 unavailable');
      return put(key, bytes);
    };
    const form = new FormData();
    form.set('studentName', '가상 학생');
    form.set('file', new File([png], 'fictional.png', { type: 'image/png' }));
    form.set('preview', new File([jpeg], 'preview.jpg', { type: 'image/jpeg' }));
    await assert.rejects(handleAdminRequest(request('/api/notices', { method: 'POST', headers: { Origin: base }, body: form }), env, access, now), /R2 unavailable/);
    assert.equal(objects.size, 0);
    assert.match(storedMetadata(), /"notices":\[\],"links":\[\]/);
  } finally { close(); }
});

test('direct upload signs private create-only PUTs and issues a link only after both objects exist', async () => {
  const { env, objects, storedMetadata, close } = setup();
  env.R2_ACCOUNT_ID = 'a'.repeat(32);
  env.R2_ACCESS_KEY_ID = 'fictional-access-key';
  env.R2_SECRET_ACCESS_KEY = 'fictional-secret-key';
  try {
    const config = await (await handleAdminRequest(request('/api/upload-config'), env, access, now)).json();
    assert.equal(config.direct, true);
    const start = await handleAdminRequest(request('/api/uploads', {
      method: 'POST', headers: { Origin: base, 'Content-Type': 'application/json' },
      body: JSON.stringify({ studentName: '가상 학생', mimeType: 'image/png', size: png.length, previewSize: jpeg.length }),
    }), env, access, now);
    assert.equal(start.status, 201);
    const session = await start.json();
    for (const target of [session.original, session.preview]) {
      const signed = new URL(target.url);
      assert.equal(signed.searchParams.get('X-Amz-Expires'), '300');
      assert.match(signed.searchParams.get('X-Amz-SignedHeaders'), /if-none-match/);
      assert.equal(target.headers['If-None-Match'], '*');
      assert.equal(signed.host, `${env.R2_ACCOUNT_ID}.r2.cloudflarestorage.com`);
    }
    assert.equal(storedMetadata().includes('가상 학생'), false);
    const completePath = `/api/uploads/${session.id}/complete`;
    const completeRequest = () => request(completePath, { method: 'POST', headers: { Origin: base } });
    assert.equal((await handleAdminRequest(completeRequest(), env, access, now + 1000)).status, 409);
    assert.equal(JSON.parse(storedMetadata()).notices.length, 0);
    const originalKey = new URL(session.original.url).pathname.split('/').slice(2).join('/');
    const previewKey = new URL(session.preview.url).pathname.split('/').slice(2).join('/');
    objects.set(originalKey, { bytes: png, type: 'image/png' });
    assert.equal((await handleAdminRequest(completeRequest(), env, access, now + 1000)).status, 409);
    objects.set(previewKey, { bytes: jpeg, type: 'image/jpeg' });
    const complete = await handleAdminRequest(completeRequest(), env, access, now + 1000);
    assert.equal(complete.status, 201);
    const body = await complete.json();
    assert.equal(body.studentName, '가상 학생');
    const notice = await resolveLink(env.DB, body.url.split('/').at(-1), now + 1000);
    assert.equal(notice.objectKey, originalKey);
    assert.equal(notice.previewKey, previewKey);
    assert.equal((await handleAdminRequest(completeRequest(), env, access, now + 1000)).status, 410);
  } finally { close(); }
});

test('abandoned direct upload is cleaned without issuing a link', async () => {
  const { env, objects, close } = setup();
  env.R2_ACCOUNT_ID = 'a'.repeat(32);
  env.R2_ACCESS_KEY_ID = 'fictional-access-key';
  env.R2_SECRET_ACCESS_KEY = 'fictional-secret-key';
  try {
    const start = await handleAdminRequest(request('/api/uploads', {
      method: 'POST', headers: { Origin: base, 'Content-Type': 'application/json' },
      body: JSON.stringify({ studentName: '가상 학생', mimeType: 'image/png', size: png.length }),
    }), env, access, now);
    const session = await start.json();
    const objectKey = new URL(session.original.url).pathname.split('/').slice(2).join('/');
    objects.set(objectKey, { bytes: png, type: 'image/png' });
    assert.equal(await purgeAbandonedUploads(env.DB, env.NOTICES, now + 59 * 60 * 1000), 0);
    assert.equal(await purgeAbandonedUploads(env.DB, env.NOTICES, now + 66 * 60 * 1000), 1);
    assert.equal(objects.size, 0);
    assert.equal((await handleAdminRequest(request(`/api/uploads/${session.id}/complete`, {
      method: 'POST', headers: { Origin: base },
    }), env, access, now + 66 * 60 * 1000)).status, 410);
  } finally { close(); }
});
