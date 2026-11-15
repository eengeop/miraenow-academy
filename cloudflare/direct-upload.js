import { AwsClient } from 'aws4fetch';
import { linkLifetimeMs } from './link-store.js';
import { importDerivationKey, registerAdminNotice } from './admin-links.js';

export const uploadLifetimeMs = 5 * 60 * 1000;
const types = new Map([['image/png', 'png'], ['image/jpeg', 'jpg'], ['application/pdf', 'pdf']]);
const maxBytes = 10 * 1024 * 1024;
const maxPreviewBytes = 3 * 1024 * 1024;

function validName(value) {
  return typeof value === 'string' && value.trim().length > 0 && value.trim().length <= 80
    && !/[\u0000-\u001f\u007f]/.test(value);
}

function validSize(value, max) {
  return Number.isSafeInteger(value) && value > 0 && value <= max;
}

function signer(env) {
  if (!/^[a-z0-9]{32}$/.test(env.R2_ACCOUNT_ID || '') || !env.R2_ACCESS_KEY_ID || !env.R2_SECRET_ACCESS_KEY) {
    throw new Error('Direct upload is not configured');
  }
  return new AwsClient({ accessKeyId: env.R2_ACCESS_KEY_ID, secretAccessKey: env.R2_SECRET_ACCESS_KEY, region: 'auto', service: 's3' });
}

async function signedPut(client, env, key, mimeType) {
  const url = new URL(`https://${env.R2_ACCOUNT_ID}.r2.cloudflarestorage.com/miraenow-notices/${key}`);
  url.searchParams.set('X-Amz-Expires', '300');
  const headers = { 'Content-Type': mimeType, 'If-None-Match': '*' };
  const signed = await client.sign(url.href, { method: 'PUT', headers, aws: { signQuery: true, allHeaders: true } });
  return { url: signed.url, headers };
}

export async function beginDirectUpload(db, env, data, now = Date.now()) {
  const { studentName, mimeType, size, previewSize } = data || {};
  if (!validName(studentName) || !types.has(mimeType) || !validSize(size, maxBytes)
    || (previewSize != null && (mimeType === 'application/pdf' || !validSize(previewSize, maxPreviewBytes) || previewSize >= size))) {
    return { error: '학생 이름, 파일 형식 또는 크기를 확인하세요.', status: 400 };
  }
  const client = signer(env);
  const id = crypto.randomUUID();
  const objectKey = `notices/${id}.${types.get(mimeType)}`;
  const previewKey = previewSize ? `notices/${id}-preview.jpg` : null;
  const [original, preview] = await Promise.all([
    signedPut(client, env, objectKey, mimeType),
    previewKey ? signedPut(client, env, previewKey, 'image/jpeg') : null,
  ]);
  await db.prepare(`INSERT INTO upload_sessions
    (id, object_key, preview_key, mime_type, student_name, original_size, preview_size, created_at, expires_at)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`).bind(
    id, objectKey, previewKey, mimeType, studentName.trim(), size, previewSize || null, now, now + uploadLifetimeMs,
  ).run();
  return { id, original, preview, expiresAt: now + uploadLifetimeMs };
}

async function matchesObject(bucket, key, size, mimeType) {
  const head = await bucket.head(key);
  if (!head || head.size !== size || head.httpMetadata?.contentType !== mimeType) return false;
  const object = await bucket.get(key, { range: { offset: 0, length: mimeType === 'image/png' ? 8 : 5 } });
  if (!object) return false;
  const bytes = new Uint8Array(await object.arrayBuffer());
  if (mimeType === 'image/png') return bytes.length >= 8 && [137, 80, 78, 71, 13, 10, 26, 10].every((b, i) => bytes[i] === b);
  if (mimeType === 'image/jpeg') return bytes.length >= 2 && bytes[0] === 255 && bytes[1] === 216;
  return new TextDecoder().decode(bytes.slice(0, 5)) === '%PDF-';
}

export async function completeDirectUpload(db, bucket, env, id, now = Date.now()) {
  const session = await db.prepare(`SELECT id, object_key AS objectKey, preview_key AS previewKey,
    mime_type AS mimeType, student_name AS studentName, original_size AS originalSize,
    preview_size AS previewSize, expires_at AS expiresAt
    FROM upload_sessions WHERE id = ? AND expires_at > ?`).bind(id, now).first();
  if (!session) return { error: '업로드 시간이 지났습니다. 다시 등록하세요.', status: 410 };
  const [originalOkay, previewOkay] = await Promise.all([
    matchesObject(bucket, session.objectKey, session.originalSize, session.mimeType),
    session.previewKey ? matchesObject(bucket, session.previewKey, session.previewSize, 'image/jpeg') : true,
  ]);
  if (!originalOkay || !previewOkay) return { error: '업로드된 파일을 확인할 수 없습니다. 다시 시도하세요.', status: 409 };
  const key = await importDerivationKey(env.LINK_DERIVATION_KEY);
  const expiresAt = now + linkLifetimeMs;
  const token = await registerAdminNotice(db, key, {
    id, objectKey: session.objectKey, previewKey: session.previewKey,
    mimeType: session.mimeType, studentName: session.studentName, expiresAt,
  }, now, db.prepare('DELETE FROM upload_sessions WHERE id = ? AND expires_at > ?').bind(id, now));
  return { id, studentName: session.studentName, token, expiresAt };
}
