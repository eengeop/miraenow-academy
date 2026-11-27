import {useEffect,useState} from 'react';

type Status={configured:boolean;connected:boolean;name:string;expiresAt:string};
export type SlackAccountRequest=(path:string,init?:RequestInit)=>Promise<unknown>;
export function SlackAccountSettings({request}:{request:SlackAccountRequest}){
 const [status,setStatus]=useState<Status|null>(null),[busy,setBusy]=useState(false),[error,setError]=useState(''),[confirm,setConfirm]=useState(false);
 const [notice]=useState(()=>{const url=new URL(location.href),result=url.searchParams.get('slack');if(result){url.searchParams.delete('slack');history.replaceState(null,'',url.pathname+url.search+url.hash);}return result==='connected'?'Slack 계정을 연결했습니다.':result==='failed'?'Slack 연결을 완료하지 못했습니다. 본인의 계정으로 다시 시도해 주세요.':'';});
 useEffect(()=>{let active=true;request('').then(result=>{if(active)setStatus(result as Status);}).catch(error=>{if(active)setError(error.message);});return()=>{active=false;};},[]);
 async function connect(){setBusy(true);setError('');try{const result=await request('/connect',{method:'POST'}) as {url:string};const target=new URL(result.url);if(target.protocol!=='https:'||target.hostname!=='slack.com'||target.pathname!=='/oauth/v2/authorize')throw Error('Slack 연결 주소를 확인해 주세요.');location.assign(target.href);}catch(error){setError((error as Error).message);setBusy(false);}}
 async function disconnect(){setBusy(true);setError('');try{await request('',{method:'DELETE'});setStatus(current=>current?{...current,connected:false,name:'',expiresAt:''}:current);setConfirm(false);}catch(error){setError((error as Error).message);}finally{setBusy(false);}}
 return <section className="settings-section"><h3>Slack 계정 연결</h3>
  {notice&&<p role="status" className="fee-help">{notice}</p>}
  <p>{status?.connected?`${status.name} 계정 연결됨`:status?'연결된 Slack 계정이 없습니다.':'연결 상태 확인 중…'}</p>
  <p className="fee-help">본인이 승인한 계정으로 명령어 소식을 게시합니다. Slack에서 원글을 삭제하면 웹에도 반영됩니다. 웹에서만 삭제하면 Slack 메시지는 유지됩니다.</p>
  {status&&!status.configured&&<p className="fee-help">운영자의 연결 준비가 끝나면 사용할 수 있습니다.</p>}
  {status?.expiresAt&&<p className="fee-help">연결 유효기간: {new Date(status.expiresAt).toLocaleString('ko-KR')} · 만료되면 다시 연결해 주세요.</p>}
  {error&&<p role="alert" className="error">{error}</p>}
  <div className="actions"><button disabled={busy||!status?.configured} onClick={()=>void connect()}>{busy?'처리 중…':status?.connected?'Slack 다시 연결':'Slack 계정 연결'}</button>{status?.connected&&!confirm&&<button disabled={busy} onClick={()=>setConfirm(true)}>연결 해제</button>}</div>
  {confirm&&<div><p className="fee-help">웹에 보관한 연결 정보만 지웁니다. 기존 Slack 메시지는 남으며, Slack의 앱 권한 취소는 Slack 설정에서 할 수 있습니다.</p><button disabled={busy} autoFocus onClick={()=>setConfirm(false)}>취소</button> <button disabled={busy} onClick={()=>void disconnect()}>연결 해제 확정</button></div>}
 </section>;
}
