import test from 'node:test';
import assert from 'node:assert/strict';
import {staffLoginAddress} from '../apps/management-web/src/staffUsername.mjs';
test('Korean staff usernames map consistently without exposing names in internal addresses',async()=>{
 const address=await staffLoginAddress('가상교사');
 assert.match(address,/^[a-f0-9]{64}@staff\.miraenow\.invalid$/);
 assert.equal(address,await staffLoginAddress(' 가상교사 '));
 assert.notEqual(address,await staffLoginAddress('가상교사2'));
 assert.equal(await staffLoginAddress('ＴＥＡＣＨＥＲ'),await staffLoginAddress('teacher'));
});
test('rejects invalid and email-style staff usernames',async()=>{
 for(const name of ['','가','교사 이름','staff@example.com','a'.repeat(31)])await assert.rejects(staffLoginAddress(name));
});
