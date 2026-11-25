import {test} from 'node:test';
import assert from 'node:assert/strict';
import {themeKey,themePreference,resolvedTheme} from '../src/theme.ts';
test('theme selection follows the device only in system mode and rejects unknown preferences',()=>{
 assert.equal(resolvedTheme('system',true),'dark');assert.equal(resolvedTheme('system',false),'light');
 assert.equal(resolvedTheme('light',true),'light');assert.equal(resolvedTheme('dark',false),'dark');
 assert.equal(themePreference(null),'system');assert.equal(themePreference('unexpected'),'system');assert.equal(themePreference('dark'),'dark');
 assert.notEqual(themeKey('owner'),themeKey('teacher-b'));
});
