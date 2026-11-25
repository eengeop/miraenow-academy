import {test} from 'node:test';
import assert from 'node:assert/strict';
import {menuOrderKey,moveMenuItem,normalizeMenuOrder} from '../src/menuOrder.ts';
test('saved order cannot add inaccessible tabs or duplicates and appends newly available tabs',()=>{
 const allowed=['시간표','학생 관리','메시지'];
 assert.deepEqual(normalizeMenuOrder(['메시지','운영 서류','메시지',null,123,'시간표'],allowed),['메시지','시간표','학생 관리']);
 for(const damaged of [null,{},'bad',42])assert.deepEqual(normalizeMenuOrder(damaged,allowed),allowed);
});
test('moving tabs handles both directions and endpoints without mutating the default order',()=>{
 const order=['시간표','학생 관리','메시지','학습 자료'];
 assert.deepEqual(moveMenuItem(order,'메시지','시간표'),['메시지','시간표','학생 관리','학습 자료']);
 assert.deepEqual(moveMenuItem(order,'시간표','학습 자료',true),['학생 관리','메시지','학습 자료','시간표']);
 assert.deepEqual(moveMenuItem(order,'메시지','학생 관리',true),order);
 assert.deepEqual(moveMenuItem(order,'없는 메뉴','시간표'),order);
 assert.deepEqual(order,['시간표','학생 관리','메시지','학습 자료']);
 assert.notEqual(menuOrderKey('owner'),menuOrderKey('teacher-b'));
});
