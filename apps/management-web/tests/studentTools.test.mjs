import {test} from 'node:test';
import assert from 'node:assert/strict';
import {personalTimetableLayout} from '../src/personalTimetableLayout.ts';
import {matchesStudent} from '../src/studentMatching.ts';
import {addMessageRecipients,recipientLabel} from '../src/messageRecipients.ts';
test('personal timetable includes only the selected student and active weekdays',()=>{
  const input=[{studentId:'fake-1',day:6,start:'10:10',end:'12:40'},{studentId:'fake-2',day:1,start:'09:00',end:'22:00'},{studentId:'fake-1',day:2,start:'16:30',end:'18:00'}];
  const result=personalTimetableLayout(input,'fake-1');
  assert.deepEqual(result.days,[2,6]);assert.equal(result.lessons.length,2);assert.equal(result.start,600);assert.equal(result.end,1080);
  assert.equal(result.lessons[1].offset,10);assert.equal(result.lessons[1].duration,150);
  assert.equal(input[0].start,'10:10');assert.equal(personalTimetableLayout(input,'missing').lessons.length,0);
});
test('grade and subject filters combine OR within groups and AND across groups',()=>{
  const student={name:'가상학생 1',grade:'고1',courses:[{subject:'국어'},{subject:'과학'}]};
  assert.equal(matchesStudent(student,'가상학생1',['중1','고1'],['국어','영어']),true);
  assert.equal(matchesStudent(student,'',['중1'],['국어']),false);
  assert.equal(matchesStudent(student,'',['고1'],['영어','수학']),false);
  assert.equal(matchesStudent(student,'',null,null),true);
  assert.equal(matchesStudent(student,'',[],null),false);
  assert.equal(matchesStudent(student,'',null,[]),false);
});
test('father, mother and legacy contact keep independent recipient identities',()=>{
  const student={id:'fake-1',name:'가상학생1',studentPhone:'',parentPhone:'000-0000-0009',fatherPhone:'000-0000-0001',motherPhone:'000-0000-0002'};
  const result=addMessageRecipients([], [student], ['부','모','학부모']);
  assert.deepEqual(result.recipients.map(recipientLabel),['가상학생1(부)(000-0000-0001)','가상학생1(모)(000-0000-0002)','가상학생1(보)(000-0000-0009)']);
});

import {resolveRateId} from '../src/tuition.ts';
test('tuition selection recovers a stale ID while retaining manual or valid selection',()=>{
  const options=[{id:'new-seed'},{id:'second'}];
  assert.equal(resolveRateId('old-seed',options),'new-seed');
  assert.equal(resolveRateId('second',options),'second');
  assert.equal(resolveRateId('',options),'');
  assert.equal(resolveRateId('old-seed',[]),'');
});
