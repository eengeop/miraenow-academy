import { prepareProductionRegistration } from '../lib/production-registration.js';

const [id, extra] = process.argv.slice(2);
try {
  if (!id || extra) throw new Error('Usage: npm run prepare:production-registration -- <notice-id>');
  const result = await prepareProductionRegistration(id);
  console.log(`Prepared local production manifest for notice ${result.id}; retention ends ${result.expiresAt}`);
  console.log('No file was uploaded and no link was issued. Manifest stays in private/production-registration/.');
} catch (error) {
  console.error(error.message);
  process.exitCode = 1;
}
