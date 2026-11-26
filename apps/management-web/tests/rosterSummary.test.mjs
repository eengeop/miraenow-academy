import {test} from 'node:test';
import assert from 'node:assert/strict';
import {rosterGroup,rosterSummary} from '../src/rosterSummary.ts';
test('roster counts unique students by grade, school, and school-grade without merging pending schools',()=>{
 const students=[{id:'a',school:'가상중',grade:'중1'},{id:'b',school:'가상중',grade:'중2'},{id:'c',school:'',grade:'중1'},{id:'a',school:'가상중',grade:'중1'}];
 assert.deepEqual(rosterSummary(students,'grade').map(group=>[group.label,group.count]),[['중1',2],['중2',1]]);
 assert.equal(rosterSummary(students,'school').find(group=>group.label==='가상중').count,2);
 assert.equal(rosterSummary(students,'schoolGrade').length,3);
 assert.notEqual(rosterGroup(students[0],'schoolGrade').key,rosterGroup(students[2],'schoolGrade').key);
 assert.deepEqual(rosterSummary([],'grade'),[]);
 assert.deepEqual(rosterSummary([{id:'h',school:'가상고',grade:'고1'},{id:'e',school:'가상초',grade:'초5'},{id:'m',school:'가상중',grade:'중1'}],'grade').map(group=>group.label),['초5','중1','고1']);
});
