import {useEffect,useLayoutEffect,useState} from 'react';
import {readTheme,resolvedTheme,themeKey,themePreference} from './theme';
import type {ThemePreference} from './theme';
export function useTheme(account:string){
 const [selection,setSelection]=useState(()=>({account,value:readTheme(account)})),[status,setStatus]=useState('');
 const preference=selection.account===account?selection.value:readTheme(account);
 useLayoutEffect(()=>{const media=window.matchMedia('(prefers-color-scheme:dark)');const apply=()=>{document.documentElement.dataset.theme=resolvedTheme(preference,media.matches);};apply();media.addEventListener('change',apply);return()=>media.removeEventListener('change',apply);},[preference,account]);
 useEffect(()=>{setStatus('');const changed=(event:StorageEvent)=>{if(event.key===themeKey(account)||event.key===null)setSelection({account,value:themePreference(event.newValue)});};window.addEventListener('storage',changed);return()=>window.removeEventListener('storage',changed);},[account]);
 function choose(value:ThemePreference){setSelection({account,value});try{localStorage.setItem(themeKey(account),value);setStatus('화면 모드를 이 브라우저에 저장했습니다.');}catch{setStatus('브라우저 저장이 차단돼 이번 화면에서만 적용됩니다.');}}
 return {preference,choose,status};
}
