import {test} from 'node:test';
import assert from 'node:assert/strict';
import {groupLessons} from '../src/timetableGrouping.ts';

const lesson=(id,overrides={})=>({id,studentId:id,subject:'국어',sector:'국어정',primaryTeacher:'원장님',facilitator:'원장님',day:2,start:'14:30',end:'18:00',color:null,...overrides});

test('staggered attendance is grouped without rewriting individual times',()=>{
  const input=[lesson('fake-1'),lesson('fake-2',{start:'15:00',end:'18:30'})];
  const {groups,columns}=groupLessons(input);
  assert.equal(groups.length,1);assert.equal(columns,1);
  assert.equal(groups[0].start,'14:30');assert.equal(groups[0].end,'18:30');
  assert.equal(input[0].end,'18:00');assert.equal(input[1].start,'15:00');
});

test('adjacent lessons stay separate and reuse a display column',()=>{
  const {groups,columns}=groupLessons([lesson('fake-1',{end:'15:00'}),lesson('fake-2',{start:'15:00'})]);
  assert.equal(groups.length,2);assert.equal(columns,1);
});

test('different colors remain separate and get parallel columns',()=>{
  const {groups,columns}=groupLessons([lesson('fake-1',{color:'#ead1dc'}),lesson('fake-2',{color:'#d9d2e9'})]);
  assert.equal(groups.length,2);assert.equal(columns,2);
  assert.notEqual(groups[0].column,groups[1].column);
});

test('different facilitators or sectors are never merged',()=>{
  const {groups}=groupLessons([lesson('fake-1'),lesson('fake-2',{facilitator:'국어 조교'}),lesson('fake-3',{sector:'국어클'})]);
  assert.equal(groups.length,3);
});

test('empty lanes still reserve one display column',()=>{
  assert.deepEqual(groupLessons([]),{groups:[],columns:1});
});
