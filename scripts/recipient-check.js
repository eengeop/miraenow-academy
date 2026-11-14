import { createInterface } from 'node:readline/promises';
import { recordRecipientCheck, listRecipientChecks } from '../lib/recipient-checks.js';

const [command, id] = process.argv.slice(2);

try {
  if (command === 'status' && !id) {
    const records = await listRecipientChecks();
    if (!records.length) console.log('No open original records');
    for (const record of records) {
      console.log(`${record.changed ? 'CHANGED' : record.reviewedAt ? 'REVIEWED' : 'PENDING'} ${record.id} original-delete-due ${record.deleteAt}`);
    }
  } else if (command === 'review' && id && process.stdin.isTTY) {
    const input = createInterface({ input: process.stdin, output: process.stdout });
    try {
      console.log('Open the original locally and compare its student details with the private roster.');
      const code = (await input.question('Roster code (no name or phone number): ')).trim();
      const confirmation = (await input.question('Confirm the file belongs to that recipient? Type YES: ')).trim();
      if (confirmation !== 'YES') throw new Error('Recipient review cancelled');
      const result = await recordRecipientCheck(id, code);
      console.log(`Recorded recipient review for ${result.id}; original deletion due ${result.deleteAt}`);
    } finally {
      input.close();
    }
  } else {
    throw new Error('Usage: npm run recipient-check -- <status|review notice-id> (review requires a terminal)');
  }
} catch (error) {
  console.error(error.message);
  process.exitCode = 1;
}
