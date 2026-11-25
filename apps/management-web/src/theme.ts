export type ThemePreference='light'|'dark'|'system';
export const themeKey=(account:string)=>'miraenow:theme:v1:'+encodeURIComponent(account);
export function themePreference(value:unknown):ThemePreference{return value==='light'||value==='dark'?value:'system';}
export function resolvedTheme(preference:ThemePreference,systemDark:boolean):'light'|'dark'{return preference==='system'?(systemDark?'dark':'light'):preference;}
export function readTheme(account:string):ThemePreference{try{return themePreference(localStorage.getItem(themeKey(account)));}catch{return 'system';}}
