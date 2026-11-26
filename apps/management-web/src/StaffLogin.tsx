import {useEffect,useState} from 'react';
import type {ReactNode} from 'react';
import {createClient} from '@supabase/supabase-js';
import type {Session,SupabaseClient} from '@supabase/supabase-js';
import './staff-login.css';
import {staffLoginAddress} from './staffUsername.mjs';
const academyMark=new URL('./assets/academy-mark.svg',import.meta.url).href;

export type StaffProfile={id:string;name:string;role:string;academyId:string|null};
export type StaffSession={profile:StaffProfile;headers:()=>Promise<Record<string,string>>;logout:()=>Promise<void>;changePassword:(current:string,next:string)=>Promise<void>};
type Config={mode:'demo'|'supabase';projectUrl?:string;publishableKey?:string};

export function StaffLogin({children}:{children:(session:StaffSession|null)=>ReactNode}){
 const [config,setConfig]=useState<Config|null>(null),[client,setClient]=useState<SupabaseClient|null>(null),[failure,setFailure]=useState('');
 useEffect(()=>{let active=true;fetch('/api/auth/config',{cache:'no-store'}).then(async response=>{
   if(!response.ok)throw new Error();const value:Config=await response.json();
   if(value.mode!=='demo'&&!(value.mode==='supabase'&&value.projectUrl&&value.publishableKey))throw new Error();
   if(active){if(value.mode==='supabase')setClient(createClient(value.projectUrl!,value.publishableKey!,{auth:{detectSessionInUrl:false}}));setConfig(value);}
 }).catch(()=>{if(active)setFailure('서버에 연결하지 못했습니다. 잠시 후 새로고침해 주세요.');});return()=>{active=false;};},[]);
 if(config?.mode==='demo')return children(null);
 if(client)return <LoginGate client={client}>{children}</LoginGate>;
 return <LoginFrame><p role="status">{failure||'로그인 설정을 확인하고 있습니다…'}</p>{failure&&<button onClick={()=>location.reload()}>다시 연결</button>}</LoginFrame>;
}

function LoginGate({client,children}:{client:SupabaseClient;children:(session:StaffSession|null)=>ReactNode}){
 const [session,setSession]=useState<Session|null>(null),[initialized,setInitialized]=useState(false),[profile,setProfile]=useState<StaffProfile|null>(null);
 const [passwordVisible,setPasswordVisible]=useState(false);
 const [checking,setChecking]=useState(false),[accessError,setAccessError]=useState(''),[loginError,setLoginError]=useState(''),[busy,setBusy]=useState(false),[revision,setRevision]=useState(0);
 useEffect(()=>{let active=true;client.auth.getSession().then(({data,error})=>{if(active){setSession(data.session);setInitialized(true);if(error)setLoginError('로그인 정보를 불러오지 못했습니다. 다시 로그인해 주세요.');}});
   const {data}=client.auth.onAuthStateChange((_event,value)=>{setSession(value);setInitialized(true);if(!value)setProfile(null);});
   return()=>{active=false;data.subscription.unsubscribe();};
 },[client]);
 useEffect(()=>{if(!session){setProfile(null);setAccessError('');return;}let active=true;setChecking(!profile);setAccessError('');
   fetch('/api/auth/me',{headers:{Authorization:'Bearer '+session.access_token},cache:'no-store'}).then(async response=>{
     if(!response.ok)throw new Error(response.status===403?'직원 등록을 확인해 주세요. 원장님에게 계정 등록을 요청하세요.':response.status===401?'로그인이 만료됐습니다. 다시 로그인해 주세요.':'직원 권한을 확인하지 못했습니다. 잠시 후 다시 시도해 주세요.');
     const next=await response.json();if(active)setProfile(next);
   }).catch(error=>{if(active){setProfile(null);setAccessError(error.message);}}).finally(()=>{if(active)setChecking(false);});
   return()=>{active=false;};
 },[session,revision]);
 useEffect(()=>{const refresh=()=>setRevision(value=>value+1);const timer=setInterval(refresh,60000);window.addEventListener('focus',refresh);window.addEventListener('staff-access-changed',refresh);return()=>{clearInterval(timer);window.removeEventListener('focus',refresh);window.removeEventListener('staff-access-changed',refresh);};},[]);
 async function logout(){setPasswordVisible(false);setProfile(null);setSession(null);await client.auth.signOut({scope:'local'});}
 if(session&&profile&&!accessError&&!checking)return children({profile,logout,headers:async()=>{
   const {data,error}=await client.auth.getSession();if(error||!data.session)throw new Error('다시 로그인해 주세요.');
   return {Authorization:'Bearer '+data.session.access_token};
 },changePassword:async(current,next)=>{
   if(!session.user.email)throw new Error('로그인 계정을 확인해 주세요.');
   const signed=await client.auth.signInWithPassword({email:session.user.email,password:current});
   if(signed.error)throw new Error('현재 비밀번호를 확인해 주세요.');
   const changed=await client.auth.updateUser({password:next});if(changed.error)throw new Error('비밀번호를 변경하지 못했습니다. 보안 기준을 확인한 뒤 다시 시도해 주세요.');
 }});
 return <LoginFrame>{!initialized||checking?<p role="status">직원 계정을 확인하고 있습니다…</p>:session?<><p role="alert" className="error">{accessError}</p><button onClick={()=>setRevision(value=>value+1)}>다시 확인</button><button onClick={logout}>로그아웃</button></>:<form onSubmit={async event=>{
   event.preventDefault();const form=event.currentTarget;const fields=new FormData(form);setBusy(true);setLoginError('');
   try{const result=await client.auth.signInWithPassword({email:await staffLoginAddress(String(fields.get('username'))),password:String(fields.get('password'))});if(result.error)setLoginError('아이디 또는 비밀번호를 확인해 주세요.');}
   catch{setLoginError('로그인 서버에 연결하지 못했습니다. 다시 시도해 주세요.');}
   finally{const password=form.elements.namedItem('password') as HTMLInputElement|null;if(password)password.value='';setPasswordVisible(false);setBusy(false);}
 }}><div className="staff-login-field"><label htmlFor="staff-username">아이디</label><div className="staff-login-input"><LoginIcon kind="user"/><input id="staff-username" type="text" name="username" placeholder="아이디 입력" maxLength={30} autoComplete="username" autoCapitalize="none" spellCheck={false} required disabled={busy}/></div></div><div className="staff-login-field"><label htmlFor="staff-password">비밀번호</label><div className="staff-login-input"><LoginIcon kind="lock"/><input id="staff-password" type={passwordVisible?'text':'password'} name="password" placeholder="비밀번호 입력" autoComplete="current-password" minLength={6} required disabled={busy}/><button type="button" className="staff-password-toggle" aria-label={passwordVisible?'비밀번호 숨기기':'비밀번호 보기'} aria-pressed={passwordVisible} onClick={()=>setPasswordVisible(value=>!value)}><LoginIcon kind={passwordVisible?'eye-off':'eye'}/></button></div></div>{loginError&&<p role="alert" className="error">{loginError}</p>}<button className="primary staff-login-submit" disabled={busy}><span>{busy?'로그인 중…':'로그인'}</span><span aria-hidden="true">→</span></button></form>}</LoginFrame>;
}
function LoginFrame({children}:{children:ReactNode}){
 return <main className="staff-login"><section className="staff-login-layout" aria-label="미래학원 직원 로그인"><div className="staff-login-brand-panel"><div className="staff-login-brand"><img src={academyMark} alt="" width="48" height="54"/><div><strong><span>미래</span>학원</strong><small>MIRAE ACADEMY</small></div></div><div className="staff-login-brand-copy"><span className="staff-login-eyebrow"><i aria-hidden="true"/> 선생님을 위한 공간</span><h2>가르침에 집중하는<br/><em>더 나은 하루.</em></h2><p>수업에 집중할 수 있도록,<br/>학원의 일상을 한곳에.</p></div><div className="staff-login-brand-footer"><span className="staff-login-line"/><span>공릉 · 포천</span></div><img className="staff-login-watermark" src={academyMark} alt="" aria-hidden="true"/></div><div className="staff-login-form-panel"><div className="staff-login-card"><div className="staff-login-heading"><p className="staff-login-welcome">WELCOME BACK</p><h1>로그인</h1><p>미래학원 관리 공간에 오신 것을 환영합니다.</p></div>{children}<div className="staff-login-help"><LoginIcon kind="shield"/><p>등록된 직원 계정으로 이용해 주세요.<br/>로그인이 어려우면 원장님 또는 실장님께 문의해 주세요.</p></div></div></div></section><p className="staff-login-copyright">© 미래학원. 함께 만들어가는 더 나은 내일.</p></main>;
}
function LoginIcon({kind}:{kind:'user'|'lock'|'eye'|'eye-off'|'shield'}){
 return <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{kind==='user'?<><circle cx="12" cy="8" r="3.5"/><path d="M5 21v-2a7 7 0 0 1 14 0v2"/></>:kind==='lock'?<><rect x="5" y="10" width="14" height="11" rx="2.5"/><path d="M8 10V7a4 4 0 0 1 8 0v3M12 14v3"/></>:kind==='shield'?<><path d="m12 3 8 3v5c0 5-4 8-8 10-4-2-8-5-8-10V6l8-3Z"/><path d="m8.5 12 2.5 2.5 4.5-5"/></>:<><path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12Z"/><circle cx="12" cy="12" r="3"/>{kind==='eye-off'&&<path d="m3 3 18 18"/>}</>}</svg>;
}
