import { createHash } from 'node:crypto';
import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { getManagedNotice, getManagedNoticeRegistration } from './managed-notices.js';
import { defaultOriginalsLedger, listOriginals } from './originals.js';
import { listRecipientChecks } from './recipient-checks.js';

export const defaultRegistrationRoot = fileURLToPath(new URL('../private/production-registration/', import.meta.url));

const extensionByMime = {
  'image/png': 'png',
  'image/jpeg': 'jpg',
  'application/pdf': 'pdf',
};

export async function buildProductionRegistration(id, options = {}) {
  const now = options.now ?? Date.now();
  const originalsLedger = options.originalsLedger || defaultOriginalsLedger;
  const original = (await listOriginals(originalsLedger, now)).find((entry) => entry.id === id);
  const registration = await getManagedNoticeRegistration(id, options.managedRoot);
  const managed = await getManagedNotice(id, options.managedRoot, now);
  if (!original || !registration || !managed) throw new Error('Notice must have an active local registration and original record');
  if (original.registeredAt !== registration.registeredAt || original.deleteAt !== registration.expiresAt) {
    throw new Error('Original deletion record does not match notice registration');
  }

  const review = (await listRecipientChecks({
    ...options, originalsLedger, now,
  })).find((entry) => entry.id === id);
  if (!review?.reviewedAt || review.changed || !review.sourceDigest) {
    throw new Error('Recipient review is missing or original changed');
  }
  const sha256 = createHash('sha256').update(await readFile(managed.file)).digest('hex');
  if (sha256 !== review.sourceDigest) throw new Error('Managed copy changed after recipient review');
  const extension = extensionByMime[managed.mime];
  if (!extension) throw new Error('Unsupported notice format');

  return {
    version: 1,
    id,
    objectKey: `notices/${id}.${extension}`,
    file: managed.file,
    mimeType: managed.mime,
    sha256,
    registeredAt: Date.parse(registration.registeredAt),
    expiresAt: Date.parse(registration.expiresAt),
    reviewedAt: review.reviewedAt,
  };
}

export async function prepareProductionRegistration(id, options = {}) {
  const manifest = await buildProductionRegistration(id, options);
  const root = options.registrationRoot || defaultRegistrationRoot;
  await mkdir(root, { recursive: true });
  await writeFile(join(root, `${id}.json`), `${JSON.stringify(manifest, null, 2)}\n`, {
    flag: 'wx', mode: 0o600,
  });
  return { id, expiresAt: new Date(manifest.expiresAt).toISOString() };
}
