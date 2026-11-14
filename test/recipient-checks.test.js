import assert from 'node:assert/strict';
import { mkdtemp, readFile, rm, writeFile, mkdir } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import test from 'node:test';
import { registerManagedNotice } from '../lib/managed-notices.js';
import { recordOriginal } from '../lib/originals.js';
import { listRecipientChecks, recordRecipientCheck } from '../lib/recipient-checks.js';

test('recipient review records only a private code after matching original and managed bytes', async () => {
  const root = await mkdtemp(join(tmpdir(), 'miraenow-review-'));
  try {
    const uploadsRoot = join(root, 'uploads');
    const managedRoot = join(root, 'managed');
    const originalsLedger = join(root, 'originals.jsonl');
    const checksLedger = join(root, 'recipient-checks.jsonl');
    await mkdir(uploadsRoot);
    const source = join(uploadsRoot, 'fake.png');
    const fakePng = Buffer.from('89504e470d0a1a0a66616b65', 'hex');
    await writeFile(source, fakePng);
    const now = Date.UTC(2026, 0, 1);
    const notice = await registerManagedNotice(source, managedRoot, now);
    await recordOriginal(notice, source, uploadsRoot, originalsLedger);
    const options = { uploadsRoot, managedRoot, originalsLedger, checksLedger, now: now + 1000 };

    assert.equal((await listRecipientChecks(options))[0].reviewedAt, null);
    await assert.rejects(recordRecipientCheck(notice.id, 'Student Name', options), /roster code/);
    const reviewed = await recordRecipientCheck(notice.id, 'ROSTER_001', options);
    assert.equal(reviewed.deleteAt, notice.expiresAt);
    assert.equal((await listRecipientChecks(options))[0].changed, false);
    assert.ok((await listRecipientChecks(options))[0].reviewedAt);
    const saved = JSON.parse(await readFile(checksLedger, 'utf8'));
    assert.equal(saved.recipientCode, 'ROSTER_001');
    assert.match(saved.sourceDigest, /^[a-f0-9]{64}$/);

    await writeFile(source, Buffer.concat([fakePng, Buffer.from('changed')]));
    const changed = (await listRecipientChecks(options))[0];
    assert.equal(changed.changed, true);
    assert.equal(changed.reviewedAt, null);
    await assert.rejects(recordRecipientCheck(notice.id, 'ROSTER_001', options), /differ/);
  } finally {
    await rm(root, { recursive: true, force: true });
  }
});
