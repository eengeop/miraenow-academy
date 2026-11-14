import { createHash } from 'node:crypto';
import { appendFile, mkdir, readFile, realpath } from 'node:fs/promises';
import { dirname, isAbsolute, join, relative, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import { getManagedNotice } from './managed-notices.js';
import { defaultOriginalsLedger, defaultUploadsRoot, listOriginals } from './originals.js';

export const defaultRecipientChecks = fileURLToPath(new URL('../private/recipient-checks.jsonl', import.meta.url));

function digest(bytes) {
  return createHash('sha256').update(bytes).digest('hex');
}

async function checks(ledgerPath) {
  try {
    const lines = (await readFile(ledgerPath, 'utf8')).trim();
    return lines ? lines.split('\n').map((line) => JSON.parse(line)) : [];
  } catch (error) {
    if (error.code === 'ENOENT') return [];
    throw error;
  }
}

function validateSource(root, name) {
  const path = join(root, name);
  const inside = relative(root, path);
  if (!inside || inside === '..' || inside.startsWith(`..${sep}`) || isAbsolute(inside)) {
    throw new Error('Invalid original path');
  }
  return path;
}

async function readOriginal(uploadsRoot, name) {
  const sourcePath = validateSource(uploadsRoot, name);
  const realSource = await realpath(sourcePath);
  const realRoot = await realpath(uploadsRoot);
  validateSource(realRoot, relative(realRoot, realSource));
  return readFile(realSource);
}

export async function recordRecipientCheck(id, recipientCode, options = {}) {
  if (!/^[A-Za-z0-9_-]{4,40}$/.test(recipientCode)) {
    throw new Error('Use a 4-40 character roster code, not a name or phone number');
  }
  const uploadsRoot = options.uploadsRoot || defaultUploadsRoot;
  const originalsLedger = options.originalsLedger || defaultOriginalsLedger;
  const checksLedger = options.checksLedger || defaultRecipientChecks;
  const now = options.now ?? Date.now();
  const original = (await listOriginals(originalsLedger, now)).find((record) => record.id === id);
  if (!original) throw new Error('No open original record for notice');
  const managed = await getManagedNotice(id, options.managedRoot, now);
  if (!managed) throw new Error('No active managed copy for notice');
  const [sourceBytes, managedBytes] = await Promise.all([
    readOriginal(uploadsRoot, original.source), readFile(managed.file),
  ]);
  const sourceDigest = digest(sourceBytes);
  if (sourceDigest !== digest(managedBytes)) {
    throw new Error('Original and managed copy differ; review cannot be recorded');
  }
  const event = { id, recipientCode, sourceDigest, reviewedAt: new Date(now).toISOString() };
  await mkdir(dirname(checksLedger), { recursive: true });
  await appendFile(checksLedger, `${JSON.stringify(event)}\n`, { mode: 0o600 });
  return { id, reviewedAt: event.reviewedAt, deleteAt: original.deleteAt };
}

export async function listRecipientChecks(options = {}) {
  const originals = await listOriginals(options.originalsLedger || defaultOriginalsLedger, options.now ?? Date.now());
  const latest = new Map((await checks(options.checksLedger || defaultRecipientChecks))
    .map((entry) => [entry.id, entry]));
  return Promise.all(originals.map(async (original) => {
    const check = latest.get(original.id);
    let changed = false;
    if (check) {
      try {
        const sourceBytes = await readOriginal(options.uploadsRoot || defaultUploadsRoot, original.source);
        changed = digest(sourceBytes) !== check.sourceDigest;
      } catch (error) {
        if (error.code !== 'ENOENT') throw error;
        changed = true;
      }
    }
    return {
      id: original.id,
      deleteAt: original.deleteAt,
      due: original.due,
      reviewedAt: changed ? null : (check?.reviewedAt || null),
      sourceDigest: changed ? null : (check?.sourceDigest || null),
      changed,
    };
  }));
}
