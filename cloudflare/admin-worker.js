import { linkLifetimeMs } from './link-store.js';
import { importDerivationKey, issueAdminLink, registerAdminNotice, restoreAdminToken, revokeAdminLink } from './admin-links.js';
import { adminPage } from './admin-page.js';
import { beginDirectUpload, completeDirectUpload } from './direct-upload.js';

const headers = {
  'Cache-Control': 'private, no-store',
  'Referrer-Policy': 'no-referrer',
  'X-Content-Type-Options': 'nosniff',
  'X-Robots-Tag': 'noindex, nofollow, noarchive',
};
const maxBytes = 10 * 1024 * 1024;
const maxPreviewBytes = 3 * 1024 * 1024;
const types = new Map([['image/png', 'png'], ['image/jpeg', 'jpg'], ['application/pdf', 'pdf']]);

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status, headers: { ...headers, 'Content-Type': 'application/json; charset=utf-8' },
  });
}

function validFile(bytes, type) {
  if (type === 'image/png') return bytes.length >= 8 && [137, 80, 78, 71, 13, 10, 26, 10].every((b, i) => bytes[i] === b);
  if (type === 'image/jpeg') return bytes.length >= 4 && bytes[0] === 255 && bytes[1] === 216 && bytes.at(-2) === 255 && bytes.at(-1) === 217;
  if (type === 'application/pdf') return bytes.length >= 8 && new TextDecoder().decode(bytes.slice(0, 5)) === '%PDF-';
  return false;
}

function linkUrl(env, token) {
  const base = new URL(env.PUBLIC_NOTICE_BASE_URL);
  if (base.protocol !== 'https:' || base.pathname !== '/' || base.search || base.hash) throw new Error('Invalid public notice base URL');
  return new URL(`/n/${token}`, base).href;
}

function directUploadReady(env) {
  return /^[a-z0-9]{32}$/.test(env.R2_ACCOUNT_ID || '') && Boolean(env.R2_ACCESS_KEY_ID && env.R2_SECRET_ACCESS_KEY);
}

export async function handleAdminRequest(request, env, context, now = Date.now()) {
  // Access must protect the whole Worker. This check also keeps a deployment
  // without an Access application closed. Do not add a Static Assets binding:
  // Cloudflare's asset router does not forward context.access to this Worker.
  if (!context?.access) return json({ error: '접근 권한이 없습니다.' }, 403);
  const url = new URL(request.url);
  const path = url.pathname;
  if (request.method === 'GET' && path === '/') {
    const r2Origin = directUploadReady(env) ? ` https://${env.R2_ACCOUNT_ID}.r2.cloudflarestorage.com` : '';
    return new Response(adminPage, {
      headers: { ...headers, 'Content-Type': 'text/html; charset=utf-8',
        'Content-Security-Policy': `default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src 'self' blob:; connect-src 'self'${r2Origin}; form-action 'self'; base-uri 'none'; frame-ancestors 'none'` },
    });
  }
  if (request.method === 'GET' && path === '/api/upload-config') return json({ direct: directUploadReady(env) });
  if (request.method === 'GET' && path === '/api/notices') {
    const key = await importDerivationKey(env.LINK_DERIVATION_KEY);
    const { results } = await env.DB.prepare(`
      SELECT n.id, n.student_name AS studentName, n.mime_type AS mimeType,
        n.registered_at AS registeredAt, n.expires_at AS expiresAt,
        n.admin_nonce AS adminNonce,
        (SELECT l.digest FROM links l WHERE l.notice_id = n.id AND l.active = 1 AND l.expires_at > ?
          ORDER BY l.issued_at DESC LIMIT 1) AS activeDigest
      FROM notices n
      WHERE n.expires_at > ?
        AND EXISTS(SELECT 1 FROM links l WHERE l.notice_id = n.id AND l.active = 1 AND l.expires_at > ?)
      ORDER BY n.registered_at DESC LIMIT 100
    `).bind(now, now, now).all();
    const notices = await Promise.all(results.map(async ({ adminNonce, activeDigest, ...notice }) => {
      const token = await restoreAdminToken(key, notice.id, adminNonce, activeDigest);
      return { ...notice, active: Boolean(activeDigest), url: token ? linkUrl(env, token) : null };
    }));
    return json({ notices });
  }
  if (request.method !== 'POST') return json({ error: '찾을 수 없습니다.' }, 404);
  if (request.headers.get('Origin') !== url.origin) return json({ error: '잘못된 요청 출처입니다.' }, 403);
  if (path === '/api/uploads') {
    if (!directUploadReady(env)) return json({ error: '직접 업로드가 아직 설정되지 않았습니다.' }, 503);
    if (!request.headers.get('Content-Type')?.startsWith('application/json') || Number(request.headers.get('Content-Length')) > 4096) {
      return json({ error: '요청 형식이 올바르지 않습니다.' }, 400);
    }
    const data = await beginDirectUpload(env.DB, env, await request.json(), now);
    return data.error ? json({ error: data.error }, data.status) : json(data, 201);
  }
  const completion = path.match(/^\/api\/uploads\/([0-9a-f-]{36})\/complete$/);
  if (completion) {
    const data = await completeDirectUpload(env.DB, env.NOTICES, env, completion[1], now);
    return data.error ? json({ error: data.error }, data.status)
      : json({ id: data.id, studentName: data.studentName, url: linkUrl(env, data.token), expiresAt: data.expiresAt }, 201);
  }
  if (path === '/api/notices') {
    const startedAt = performance.now();
    const key = await importDerivationKey(env.LINK_DERIVATION_KEY);
    const length = Number(request.headers.get('Content-Length'));
    if (length > maxBytes + maxPreviewBytes + 64 * 1024) return json({ error: '업로드 용량이 너무 큽니다.' }, 413);
    if (!request.headers.get('Content-Type')?.startsWith('multipart/form-data;')) return json({ error: '파일과 학생 이름을 입력하세요.' }, 400);
    const form = await request.formData();
    const receivedAt = performance.now();
    const studentName = form.get('studentName');
    const file = form.get('file');
    const preview = form.get('preview');
    const uploadVersion = form.get('uploadVersion');
    if (typeof studentName !== 'string' || !studentName.trim() || studentName.trim().length > 80 || /[\u0000-\u001f\u007f]/.test(studentName)) {
      return json({ error: '학생 이름을 1~80자로 입력하세요.' }, 400);
    }
    if (!(file instanceof File) || !types.has(file.type) || !file.size || file.size > maxBytes) {
      return json({ error: '10 MB 이하 PNG, JPG, PDF 파일만 올릴 수 있습니다.' }, 400);
    }
    if (file.type.startsWith('image/') && file.size >= 1024 * 1024 && uploadVersion !== 'preview-v1') {
      return json({ error: '관리 화면을 새로고침한 뒤 다시 등록하세요.' }, 409);
    }
    if (preview !== null && (!(preview instanceof File) || file.type === 'application/pdf'
      || preview.type !== 'image/jpeg' || !preview.size || preview.size > maxPreviewBytes || preview.size >= file.size)) {
      return json({ error: '열람용 이미지 형식이나 크기가 올바르지 않습니다.' }, 400);
    }
    const bytes = new Uint8Array(await file.arrayBuffer());
    if (!validFile(bytes, file.type)) return json({ error: '파일 내용과 형식이 일치하지 않습니다.' }, 400);
    const previewBytes = preview === null ? null : new Uint8Array(await preview.arrayBuffer());
    if (previewBytes && !validFile(previewBytes, 'image/jpeg')) {
      return json({ error: '열람용 이미지 형식이나 크기가 올바르지 않습니다.' }, 400);
    }
    const validatedAt = performance.now();
    const id = crypto.randomUUID();
    const objectKey = `notices/${id}.${types.get(file.type)}`;
    const previewKey = previewBytes ? `notices/${id}-preview.jpg` : null;
    const expiresAt = now + linkLifetimeMs;
    try {
      const uploads = [Promise.resolve().then(() => env.NOTICES.put(objectKey, bytes, { httpMetadata: { contentType: file.type } }))];
      if (previewBytes) uploads.push(Promise.resolve().then(() => env.NOTICES.put(previewKey, previewBytes, { httpMetadata: { contentType: 'image/jpeg' } })));
      const results = await Promise.allSettled(uploads);
      const failed = results.find((result) => result.status === 'rejected');
      if (failed) throw failed.reason;
      const storedAt = performance.now();
      const token = await registerAdminNotice(env.DB, key, {
        id, objectKey, previewKey, mimeType: file.type, studentName: studentName.trim(), expiresAt,
      }, now);
      const finishedAt = performance.now();
      const response = json({ id, studentName: studentName.trim(), url: linkUrl(env, token), expiresAt }, 201);
      response.headers.set('Server-Timing', [
        `receive;dur=${(receivedAt - startedAt).toFixed(1)}`,
        `validate;dur=${(validatedAt - receivedAt).toFixed(1)}`,
        `storage;dur=${(storedAt - validatedAt).toFixed(1)}`,
        `database;dur=${(finishedAt - storedAt).toFixed(1)}`,
      ].join(', '));
      return response;
    } catch (error) {
      await env.DB.prepare('DELETE FROM links WHERE notice_id = ?').bind(id).run();
      await env.DB.prepare('DELETE FROM notices WHERE id = ?').bind(id).run();
      if (previewKey) await env.NOTICES.delete(previewKey);
      await env.NOTICES.delete(objectKey);
      throw error;
    }
  }
  const action = path.match(/^\/api\/notices\/([0-9a-f-]{36})\/(revoke|reissue)$/);
  if (!action) return json({ error: '찾을 수 없습니다.' }, 404);
  const notice = await env.DB.prepare('SELECT id, expires_at AS expiresAt FROM notices WHERE id = ? AND expires_at > ?')
    .bind(action[1], now).first();
  if (!notice) return json({ error: '안내장을 찾을 수 없습니다.' }, 404);
  if (action[2] === 'revoke') return json({ revoked: await revokeAdminLink(env.DB, notice.id) });
  const key = await importDerivationKey(env.LINK_DERIVATION_KEY);
  const token = await issueAdminLink(env.DB, key, notice.id, now);
  return json({ url: linkUrl(env, token), expiresAt: notice.expiresAt });
}

export default {
  async fetch(request, env, context) {
    try {
      return await handleAdminRequest(request, env, context);
    } catch {
      return json({ error: '처리하지 못했습니다. 잠시 후 다시 시도하세요.' }, 500);
    }
  },
};
