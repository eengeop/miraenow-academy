import {useEffect,useState} from 'react';
import type {ReactNode} from 'react';
import {createClient} from '@supabase/supabase-js';
import type {Session,SupabaseClient} from '@supabase/supabase-js';
import './staff-login.css';
import {staffLoginAddress} from './staffUsername.mjs';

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
 async function logout(){setProfile(null);setSession(null);await client.auth.signOut({scope:'local'});}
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
   finally{const password=form.elements.namedItem('password') as HTMLInputElement|null;if(password)password.value='';setBusy(false);}
 }}><label>아이디<input type="text" name="username" placeholder="아이디 입력" maxLength={30} autoComplete="username" required disabled={busy}/></label><label>비밀번호<input type="password" name="password" autoComplete="current-password" minLength={6} required disabled={busy}/></label>{loginError&&<p role="alert" className="error">{loginError}</p>}<button className="primary" disabled={busy}>{busy?'로그인 중…':'로그인'}</button><p className="fee-help">원장님이 등록한 직원만 이용할 수 있습니다.</p></form>}</LoginFrame>;
}
function LoginFrame({children}:{children:ReactNode}){return <main className="staff-login"><section className="staff-login-card"><p className="eyebrow">MIRAE ACADEMY</p><h1>미래학원</h1><p>직원 전용 관리 공간</p>{children}</section></main>;}
