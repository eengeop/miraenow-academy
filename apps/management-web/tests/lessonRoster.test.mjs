import {test} from 'node:test';
import assert from 'node:assert/strict';
import {lessonRoster} from '../src/lessonRoster.ts';
test('exact intervals collect names under grades without merging staggered attendance',()=>{
 const students=[{id:'s1',name:'가상학생 1',grade:'초5'},{id:'s2',name:'가상학생 2',grade:'초5'},{id:'s3',name:'가상학생 3',grade:'중1'},{id:'s4',name:'가상학생 4',grade:'초5'}];
 const lessons=[{studentId:'s4',start:'09:30',end:'12:00'},{studentId:'s3',start:'09:00',end:'12:00'},{studentId:'s1',start:'09:00',end:'12:00'},{studentId:'s2',start:'09:00',end:'12:00'},{studentId:'s1',start:'09:00',end:'11:30'}];
 const result=lessonRoster(lessons,students);
 assert.deepEqual(result.map(item=>[item.start,item.end]),[['09:00','11:30'],['09:00','12:00'],['09:30','12:00']]);
 assert.deepEqual(result[1].grades.map(group=>[group.grade,group.students.map(student=>student.name)]),[['초5',['가상학생 1','가상학생 2']],['중1',['가상학생 3']]]);
 assert.equal(lessons[0].start,'09:30');assert.equal(lessons.length,5);
});
test('same names retain distinct student identities and missing metadata stays visible',()=>{
 const lessons=['s1','s2','missing'].map(studentId=>({studentId,start:'10:00',end:'12:00'}));
 const result=lessonRoster(lessons,[{id:'s1',name:'가상 동명이인',grade:'고1'},{id:'s2',name:'가상 동명이인',grade:'고1'}]);
 assert.equal(result[0].grades[0].students.length,2);assert.equal(result[0].grades[1].grade,'학년 미등록');assert.deepEqual(lessonRoster([],[]),[]);
});
