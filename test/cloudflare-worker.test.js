import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import test from 'node:test';
import { hashToken } from '../cloudflare/link-store.js';
import worker, { handleRequest } from '../cloudflare/worker.js';

const now = Date.UTC(2026, 0, 1);
const token = 'A'.repeat(43);
const image = new Uint8Array([137, 80, 78, 71]);
const previewImage = new Uint8Array([255, 216, 255, 217]);

async function bindings({ active = true, file = true, mimeType = 'image/png', body = image,
  preview = false, missingPreview = false } = {}) {
  const digest = await hashToken(token);
  const calls = { reads: [], heads: [], templates: [] };
  const env = {
    DB: {
      prepare: () => ({
        bind: (requestedDigest) => ({
          first: async () => active && requestedDigest === digest
            ? { id: 'fake-a', objectKey: 'private/fake-a.png', previewKey: preview ? 'private/fake-a-preview.jpg' : null, mimeType }
            : null,
        }),
      }),
    },
    NOTICES: {
      get: async (key) => {
        calls.reads.push(key);
        if (!file || (missingPreview && key.endsWith('-preview.jpg'))) return null;
        return { body: key.endsWith('-preview.jpg') ? previewImage : body };
      },
      head: async (key) => {
        calls.heads.push(key);
        return file && !(missingPreview && key.endsWith('-preview.jpg')) ? {} : null;
      },
    },
    ASSETS: {
      fetch: async (assetRequest) => {
        const path = new URL(assetRequest.url).pathname;
        calls.templates.push(path);
        const name = path === '/pdf.html' ? 'pdf.html' : 'index.html';
        return new Response(await readFile(new URL(`../src/${name}`, import.meta.url), 'utf8'));
      },
    },
  };
  return { env, calls };
}

const request = (path, method = 'GET') => new Request(`https://example.workers.dev${path}`, { method });

test('Worker serves only the D1-authorized R2 object and preserves its file type', async () => {
  const { env, calls } = await bindings();
  const response = await handleRequest(request(`/n/${token}/asset`), env, now);
  assert.equal(response.status, 200);
  assert.equal(response.headers.get('Content-Type'), 'image/png');
  assert.equal(response.headers.get('Cache-Control'), 'private, no-store');
  assert.equal(response.headers.get('Referrer-Policy'), 'no-referrer');
  assert.deepEqual(new Uint8Array(await response.arrayBuffer()), image);
  assert.deepEqual(calls.reads, ['private/fake-a.png']);

  const download = await handleRequest(request(`/n/${token}/download`), env, now);
  assert.equal(download.headers.get('Content-Disposition'), 'attachment; filename="notice.png"');
  const head = await handleRequest(request(`/n/${token}/asset`, 'HEAD'), env, now);
  assert.equal(head.status, 200);
  assert.equal(await head.text(), '');
});

test('Cloudflare fetch handler ignores its execution context when checking link expiry', async () => {
  const { env } = await bindings();
  const response = await worker.fetch(request(`/n/${token}/asset`), env, {});
  assert.equal(response.status, 200);
});

test('production Worker hides sample pages and serves only required PDF assets', async () => {
  const { env, calls } = await bindings();
  env.SERVICE_MODE = 'production';
  for (const path of ['/', '/index.html', '/sample-notice.svg', '/pdf.html', '/app.js']) {
    assert.equal((await worker.fetch(request(path), env)).status, 404);
  }
  assert.deepEqual(calls.templates, []);
  assert.equal((await worker.fetch(request('/pdf-viewer.js'), env)).status, 200);
  assert.equal((await worker.fetch(request('/academy-mark.svg'), env)).status, 200);
  assert.equal((await worker.fetch(request('/academy-pattern.svg'), env)).status, 200);
  assert.deepEqual(calls.templates, ['/pdf-viewer.js', '/academy-mark.svg', '/academy-pattern.svg']);
  assert.equal((await worker.fetch(request(`/n/${token}`), env)).status, 200);
});

test('Worker does not read R2 for unknown, revoked, or malformed links', async () => {
  const { env, calls } = await bindings({ active: false });
  for (const path of [`/n/${token}/asset`, `/n/${'B'.repeat(43)}/download`, '/n/bad/asset']) {
    assert.equal((await handleRequest(request(path), env, now)).status, 404);
  }
  assert.deepEqual(calls.reads, []);
  assert.equal((await handleRequest(request(`/n/${token}/asset`, 'POST'), env, now)).status, 404);
});

test('Worker returns 404 when a private R2 object is missing', async () => {
  const { env } = await bindings({ file: false });
  const response = await handleRequest(request(`/n/${token}/asset`), env, now);
  assert.equal(response.status, 404);
  assert.equal(response.headers.get('X-Robots-Tag'), 'noindex, nofollow, noarchive');
});

test('Worker returns PDF as PDF and downloads it with a PDF extension', async () => {
  const pdf = new TextEncoder().encode('%PDF-1.4\n');
  const { env } = await bindings({ mimeType: 'application/pdf', body: pdf });
  const view = await handleRequest(request(`/n/${token}/asset`), env, now);
  assert.equal(view.headers.get('Content-Type'), 'application/pdf');
  assert.deepEqual(new Uint8Array(await view.arrayBuffer()), pdf);
  const download = await handleRequest(request(`/n/${token}/download`), env, now);
  assert.equal(download.headers.get('Content-Disposition'), 'attachment; filename="notice.pdf"');
});

test('image viewer uses the small preview while download keeps the original, with a missing-preview fallback', async () => {
  const { env, calls } = await bindings({ preview: true });
  assert.equal((await handleRequest(request(`/n/${token}`), env, now)).status, 200);
  assert.deepEqual(calls.heads, ['private/fake-a-preview.jpg']);
  const view = await handleRequest(request(`/n/${token}/asset`), env, now);
  assert.equal(view.headers.get('Content-Type'), 'image/jpeg');
  assert.deepEqual(new Uint8Array(await view.arrayBuffer()), previewImage);
  const download = await handleRequest(request(`/n/${token}/download`), env, now);
  assert.equal(download.headers.get('Content-Type'), 'image/png');
  assert.equal(download.headers.get('Content-Disposition'), 'attachment; filename="notice.png"');
  assert.deepEqual(new Uint8Array(await download.arrayBuffer()), image);
  assert.deepEqual(calls.reads, ['private/fake-a-preview.jpg', 'private/fake-a.png']);

  const fallback = await bindings({ preview: true, missingPreview: true });
  const response = await handleRequest(request(`/n/${token}/asset`), fallback.env, now);
  assert.equal(response.headers.get('Content-Type'), 'image/png');
  assert.deepEqual(new Uint8Array(await response.arrayBuffer()), image);
  assert.deepEqual(fallback.calls.reads, ['private/fake-a-preview.jpg', 'private/fake-a.png']);
});

test('valid image link serves a mobile viewer pointing to its private image and download', async () => {
  const { env, calls } = await bindings();
  const response = await handleRequest(request(`/n/${token}`), env, now);
  const html = await response.text();
  assert.equal(response.status, 200);
  assert.match(response.headers.get('Content-Type'), /text\/html/);
  assert.equal(response.headers.get('Cache-Control'), 'private, no-store');
  assert.match(html, new RegExp(`/n/${token}/asset`));
  assert.match(html, new RegExp(`/n/${token}/download`));
  assert.match(html, /academy-mark\.svg/);
  assert.doesNotMatch(html, /Prototype/i);
  assert.doesNotMatch(html, /sample-notice\.svg|샘플 안내장|확대 보기/);
  assert.match(html, /이미지 저장/);
  assert.deepEqual(calls.heads, ['private/fake-a.png']);
  assert.deepEqual(calls.reads, []);
  assert.deepEqual(calls.templates, ['/']);
});

test('valid PDF link serves the in-browser renderer and private PDF URLs', async () => {
  const { env, calls } = await bindings({ mimeType: 'application/pdf' });
  const response = await handleRequest(request(`/n/${token}`), env, now);
  const html = await response.text();
  assert.equal(response.status, 200);
  assert.match(html, /\/pdf-viewer\.js/);
  assert.match(html, new RegExp(`data-pdf-url="/n/${token}/asset"`));
  assert.match(html, new RegExp(`href="/n/${token}/download"`));
  assert.doesNotMatch(html, /__PDF_ASSET__|__PDF_DOWNLOAD__|샘플 PDF 안내장/);
  assert.deepEqual(calls.templates, ['/pdf.html']);
});

test('invalid or missing notice cannot load the viewer template', async () => {
  const invalid = await bindings({ active: false });
  assert.equal((await handleRequest(request(`/n/${token}`), invalid.env, now)).status, 404);
  assert.deepEqual(invalid.calls.templates, []);

  const missing = await bindings({ file: false });
  assert.equal((await handleRequest(request(`/n/${token}`), missing.env, now)).status, 404);
  assert.deepEqual(missing.calls.templates, ['/']);
});

test('viewer starts loading its template while checking the R2 object', async () => {
  const { env } = await bindings();
  let releaseHead;
  let startedTemplate;
  const headWait = new Promise(resolve => { releaseHead = resolve; });
  const templateStarted = new Promise(resolve => { startedTemplate = resolve; });
  env.NOTICES.head = async () => { await headWait; return {}; };
  env.ASSETS.fetch = async () => {
    startedTemplate();
    return new Response('<html>샘플 안내장</html>');
  };

  const responsePromise = handleRequest(request(`/n/${token}`), env, now);
  try {
    await Promise.race([
      templateStarted,
      new Promise((_, reject) => setTimeout(() => reject(new Error('Template fetch waited for R2')), 500)),
    ]);
  } finally {
    releaseHead();
  }
  assert.equal((await responsePromise).status, 200);
});
