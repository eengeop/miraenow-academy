import {test} from 'node:test';
import assert from 'node:assert/strict';
import {addMessageRecipients,recipientLabel} from '../src/messageRecipients.ts';
const student={id:'fake-1',name:'가상학생1',studentPhone:'010-0000-0001',parentPhone:'010-0000-0002'};
test('student and guardian are separate explicitly added recipients',()=>{
  const result=addMessageRecipients([], [student], ['학생','학부모']);
  assert.equal(result.recipients.length,2);
  assert.equal(recipientLabel(result.recipients[0]),'가상학생1(010-0000-0001)');
  assert.equal(recipientLabel(result.recipients[1]),'가상학생1(보)(010-0000-0002)');
});
test('repeated addition does not duplicate a recipient and refreshes its contact',()=>{
  const first=addMessageRecipients([], [student], ['학부모']);
  const next=addMessageRecipients(first.recipients,[{...student,parentPhone:'010-0000-0003'}],['학부모']);
  assert.equal(next.recipients.length,1);assert.equal(next.recipients[0].phone,'010-0000-0003');
  assert.equal(first.recipients[0].phone,'010-0000-0002');
});
test('missing phones are excluded and existing entries are retained',()=>{
  const first=addMessageRecipients([], [student], ['학생']);
  const next=addMessageRecipients(first.recipients,[{...student,id:'fake-2',studentPhone:'',parentPhone:''}],['학생','학부모']);
  assert.equal(next.recipients.length,1);assert.equal(next.missing,2);
});
