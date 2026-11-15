import { hashToken, linkLifetimeMs } from './link-store.js';

function encode(bytes) {
  return btoa(String.fromCharCode(...bytes)).replaceAll('+', '-').replaceAll('/', '_').replace(/=+$/, '');
}

export async function importDerivationKey(secret) {
  if (!/^[A-Za-z0-9+/]{43}=$/.test(secret || '')) throw new Error('Missing link derivation key');
  const bytes = Uint8Array.from(atob(secret), (character) => character.charCodeAt(0));
  if (bytes.length !== 32) throw new Error('Invalid link derivation key');
  return crypto.subtle.importKey('raw', bytes, { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
}

export async function deriveAdminToken(key, noticeId, nonce) {
  const input = new TextEncoder().encode(`miraenow-admin-link-v1:${noticeId}:${nonce}`);
  return encode(new Uint8Array(await crypto.subtle.sign('HMAC', key, input)));
}

export async function issueAdminLink(db, key, noticeId, now = Date.now()) {
  const notice = await db.prepare('SELECT expires_at FROM notices WHERE id = ? AND expires_at > ?')
    .bind(noticeId, now).first();
  if (!notice) throw new Error('Unknown or expired notice');
  const nonce = encode(crypto.getRandomValues(new Uint8Array(16)));
  const token = await deriveAdminToken(key, noticeId, nonce);
  const digest = await hashToken(token);
  const expiresAt = Math.min(now + linkLifetimeMs, notice.expires_at);
  await db.batch([
    db.prepare('UPDATE links SET active = 0 WHERE notice_id = ? AND active = 1').bind(noticeId),
    db.prepare('INSERT INTO links (digest, notice_id, active, issued_at, expires_at) VALUES (?, ?, 1, ?, ?)')
      .bind(digest, noticeId, now, expiresAt),
    db.prepare('UPDATE notices SET admin_nonce = ? WHERE id = ?').bind(nonce, noticeId),
  ]);
  return token;
}

export async function registerAdminNotice(db, key, notice, now = Date.now(), finalStatement = null) {
  const nonce = encode(crypto.getRandomValues(new Uint8Array(16)));
  const token = await deriveAdminToken(key, notice.id, nonce);
  const digest = await hashToken(token);
  const expiresAt = Math.min(now + linkLifetimeMs, notice.expiresAt);
  await db.batch([
    db.prepare(`INSERT INTO notices
      (id, object_key, preview_key, mime_type, student_name, admin_nonce, registered_at, expires_at)
      VALUES (?, ?, ?, ?, ?, ?, ?, ?)`).bind(
      notice.id, notice.objectKey, notice.previewKey, notice.mimeType, notice.studentName, nonce, now, notice.expiresAt,
    ),
    db.prepare('INSERT INTO links (digest, notice_id, active, issued_at, expires_at) VALUES (?, ?, 1, ?, ?)')
      .bind(digest, notice.id, now, expiresAt),
    ...(finalStatement ? [finalStatement] : []),
  ]);
  return token;
}

export async function revokeAdminLink(db, noticeId) {
  const results = await db.batch([
    db.prepare('UPDATE links SET active = 0 WHERE notice_id = ? AND active = 1').bind(noticeId),
    db.prepare('UPDATE notices SET admin_nonce = NULL WHERE id = ?').bind(noticeId),
  ]);
  return (results[0]?.meta?.changes || results[0]?.changes || 0) > 0;
}

export async function restoreAdminToken(key, noticeId, nonce, activeDigest) {
  if (!nonce || !activeDigest) return null;
  const token = await deriveAdminToken(key, noticeId, nonce);
  if (await hashToken(token) !== activeDigest) return null;
  return token;
}
