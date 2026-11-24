import {test} from 'node:test';
import assert from 'node:assert/strict';
import {weekdayRange} from '../src/weekdayRange.ts';

test('weekday selection follows the clicked direction, including Sunday wrap',()=>{
  assert.deepEqual(weekdayRange(1,3),[1,2,3]);
  assert.deepEqual(weekdayRange(1,6),[1,2,3,4,5,6]);
  assert.deepEqual(weekdayRange(6,1),[6,7,1]);
  assert.deepEqual(weekdayRange(7,2),[7,1,2]);
});

test('all weekdays, pending end, and same start/end have clear results',()=>{
  assert.deepEqual(weekdayRange(null,null),[1,2,3,4,5,6,7]);
  assert.deepEqual(weekdayRange(6,null),[6]);
  assert.deepEqual(weekdayRange(3,3),[3]);
});

test('every endpoint pair contains unique days and preserves both endpoints',()=>{
  for(let start=1;start<=7;start++)for(let end=1;end<=7;end++){
    const result=weekdayRange(start,end);
    assert.equal(result[0],start);assert.equal(result.at(-1),end);
    assert.equal(result.length,new Set(result).size);
    assert.ok(result.every(day=>day>=1&&day<=7));
    for(let index=1;index<result.length;index++)assert.equal(result[index],result[index-1]%7+1);
  }
});
