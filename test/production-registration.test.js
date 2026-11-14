import assert from 'node:assert/strict';
import { mkdtemp, mkdir, readFile, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import test from 'node:test';
import { registerManagedNotice } from '../lib/managed-notices.js';
import { recordOriginal } from '../lib/originals.js';
import { recordRecipientCheck } from '../lib/recipient-checks.js';
import { buildProductionRegistration, prepareProductionRegistration } from '../lib/production-registration.js';

test('production preflight requires reviewed unchanged bytes and writes a private manifest without a recipient code', async () => {
  const root = await mkdtemp(join(tmpdir(), 'miraenow-production-'));
  try {
    const uploadsRoot = join(root, 'uploads');
    const managedRoot = join(root, 'managed');
    const originalsLedger = join(root, 'originals.jsonl');
    const checksLedger = join(root, 'recipient-checks.jsonl');
    const registrationRoot = join(root, 'production-registration');
    await mkdir(uploadsRoot);
    const source = join(uploadsRoot, 'fictional.png');
    const bytes = Buffer.from('89504e470d0a1a0a66696374696f6e616c', 'hex');
    await writeFile(source, bytes);
    const registeredAt = Date.UTC(2026, 0, 1);
    const notice = await registerManagedNotice(source, managedRoot, registeredAt);
    await recordOriginal(notice, source, uploadsRoot, originalsLedger);
    const options = {
      uploadsRoot, managedRoot, originalsLedger, checksLedger, registrationRoot,
      now: registeredAt + 1000,
    };

    await assert.rejects(buildProductionRegistration(notice.id, options), /review is missing/);
    await recordRecipientCheck(notice.id, 'ROSTER_001', options);
    const manifest = await buildProductionRegistration(notice.id, options);
    assert.equal(manifest.objectKey, `notices/${notice.id}.png`);
    assert.equal(manifest.expiresAt, Date.parse(notice.expiresAt));
    assert.equal(manifest.registeredAt, registeredAt);
    assert.equal(manifest.mimeType, 'image/png');
    assert.equal(manifest.sha256.length, 64);
    assert.equal('recipientCode' in manifest, false);
    await prepareProductionRegistration(notice.id, options);
    const saved = JSON.parse(await readFile(join(registrationRoot, `${notice.id}.json`), 'utf8'));
    assert.deepEqual(saved, manifest);
    await assert.rejects(prepareProductionRegistration(notice.id, options), /EEXIST/);

    await writeFile(source, Buffer.concat([bytes, Buffer.from('changed')]));
    await assert.rejects(buildProductionRegistration(notice.id, options), /review is missing or original changed/);
    await writeFile(source, bytes);
    await writeFile(manifest.file, Buffer.concat([bytes, Buffer.from('changed')]));
    await assert.rejects(buildProductionRegistration(notice.id, options), /Managed copy changed/);
    await assert.rejects(buildProductionRegistration(notice.id, { ...options, now: manifest.expiresAt }), /active local registration/);
  } finally {
    await rm(root, { recursive: true, force: true });
  }
});
