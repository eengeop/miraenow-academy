import {useEffect,useState} from 'react';

type Entry={id:string;category:string;text:string;postedAt:string};
type Feed={state:'DISCONNECTED'|'CONNECTED'|'SETUP';message:string;weekStart:string;weekEnd:string;fetchedAt:string;entries:Entry[]};
type Request=(path:string,init?:RequestInit)=>Promise<Feed>;
const examples:Entry[]=[{id:'example-1',category:'보강',text:'가상학생 1의 보강 가능 시간을 확인해 주세요.',postedAt:''},{id:'example-2',category:'결석',text:'가상학생 2 결석 전달 예시입니다.',postedAt:''}];

export function WeeklyNewsPanel({request}:{request:Request}){
 const [feed,setFeed]=useState<Feed|null>(null),[loading,setLoading]=useState(true),[error,setError]=useState('');
 const [filter,setFilter]=useState('전체'),[query,setQuery]=useState(''),[showExamples,setShowExamples]=useState(false);
 useEffect(()=>{let active=true;request('').then(data=>{if(active)setFeed(data);}).catch(error=>{if(active)setError(error.message);}).finally(()=>{if(active)setLoading(false);});return()=>{active=false;};},[]);
 async function refresh(){setLoading(true);setShowExamples(false);setError('');try{setFeed(await request(''));}catch(error){setFeed(null);setError((error as Error).message);}finally{setLoading(false);}}
 const entries=showExamples?examples:feed?.entries||[];
 const filtered=entries.filter(entry=>(filter==='전체'||entry.category===filter)&&entry.text.toLocaleLowerCase().includes(query.trim().toLocaleLowerCase()));
 return <div className="workspace-body">
  <div className="section-banner"><span className="pill">{loading?'소식 확인 중':feed?.state==='CONNECTED'?'Slack 명령어 연결됨':feed?.state==='SETUP'?'Slack 명령어 설정 필요':'Slack 미연결'}</span>
   <p>{feed?.message||'명령어로 등록한 소식만 표시합니다. 일반 채널 글은 수집하지 않습니다.'}</p>
   <div className="actions"><button disabled={loading} onClick={refresh}>{loading?'불러오는 중…':'새로고침'}</button>{feed?.state==='DISCONNECTED'&&<button onClick={()=>setShowExamples(value=>!value)}>{showExamples?'가상 예시 숨기기':'가상 예시 보기'}</button>}</div>
  </div>
  {error&&<p role="alert" className="error">{error}</p>}
  <p className="fee-help">Slack에서 /공지 · /보강 · /결석 · /신규 → 내용 입력 → 등록. 일반 채팅이나 [보강]처럼 직접 쓴 글은 가져오지 않습니다.</p>
  {feed&&<p className="fee-help">{feed.weekStart} ~ {feed.weekEnd} · 한국 시간 기준 · 화면을 새로고침하면 등록된 소식을 확인할 수 있습니다.</p>}
  <div className="toolbar"><input aria-label="소식 검색" placeholder="소식 내용 검색" value={query} onChange={event=>setQuery(event.target.value)}/></div>
  <div className="filter-tabs">{['전체','공지','보강','결석','신규 문의'].map(category=><button key={category} className={filter===category?'chosen':''} onClick={()=>setFilter(category)}>{category}</button>)}</div>
  {showExamples&&<p className="demo-label">화면 확인용 가상 예시입니다. Slack에서 등록한 글이 아닙니다.</p>}
  <div className="news-grid">{filtered.map(entry=><article key={entry.id}><span className="pill">{entry.category}</span><p style={{whiteSpace:'pre-wrap',overflowWrap:'anywhere'}}>{entry.text}</p>{entry.postedAt&&<small>{new Date(entry.postedAt).toLocaleString('ko-KR',{timeZone:'Asia/Seoul'})}</small>}</article>)}</div>
  {!loading&&!filtered.length&&<div className="empty"><h3>표시할 소식이 없습니다.</h3><p>이번 주에 명령어로 등록한 소식과 검색·분류 조건을 확인하세요.</p></div>}
  <p className="fee-help">명령어 입력창에서 제출한 내용만 학원별로 보관합니다. 취소한 입력, 일반 채널 글, 댓글, 첨부파일은 저장하지 않습니다. 이번 단계에서는 Slack 채널에 별도 글을 게시하거나 학생·시간표를 자동 변경하지 않습니다.</p>
 </div>;
}
