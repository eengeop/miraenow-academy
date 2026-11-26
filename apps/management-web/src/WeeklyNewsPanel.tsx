import {useEffect,useState} from 'react';

type Entry={id:string;category:string;text:string;postedAt:string;url:string;replyCount:number;attachments:boolean};
type Feed={state:'DISCONNECTED'|'CONNECTED'|'ERROR';message:string;weekStart:string;weekEnd:string;fetchedAt:string;truncated:boolean;entries:Entry[]};
type Request=(path:string,init?:RequestInit)=>Promise<Feed>;
const examples:Entry[]=[{id:'example-1',category:'보강',text:'[보강] 가상학생 1의 보강 가능 시간을 확인해 주세요.',postedAt:'',url:'',replyCount:0,attachments:false},{id:'example-2',category:'결석',text:'[결석] 가상학생 2 결석 전달 예시입니다.',postedAt:'',url:'',replyCount:0,attachments:false}];

export function WeeklyNewsPanel({request}:{request:Request}){
 const [feed,setFeed]=useState<Feed|null>(null),[loading,setLoading]=useState(true),[error,setError]=useState('');
 const [filter,setFilter]=useState('전체'),[query,setQuery]=useState(''),[showExamples,setShowExamples]=useState(false);
 useEffect(()=>{let active=true;request('').then(data=>{if(active)setFeed(data);}).catch(error=>{if(active)setError(error.message);}).finally(()=>{if(active)setLoading(false);});return()=>{active=false;};},[]);
 async function refresh(){setLoading(true);setShowExamples(false);setError('');try{setFeed(await request(''));}catch(error){setFeed(null);setError((error as Error).message);}finally{setLoading(false);}}
 const entries=showExamples?examples:feed?.entries||[];
 const filtered=entries.filter(entry=>(filter==='전체'||entry.category===filter)&&entry.text.toLocaleLowerCase().includes(query.trim().toLocaleLowerCase()));
 return <div className="workspace-body"><div className="section-banner"><span className="pill">{loading?'Slack 확인 중':feed?.state==='CONNECTED'?'Slack 채널 연결됨':feed?.state==='ERROR'?'Slack 연결 확인 필요':'Slack 미연결'}</span><p>{feed?.message||'학원별로 지정된 Slack 채널의 이번 주 글을 가져옵니다.'}</p><div className="actions"><button disabled={loading} onClick={refresh}>{loading?'불러오는 중…':'새로고침'}</button>{feed?.state==='DISCONNECTED'&&<button onClick={()=>setShowExamples(value=>!value)}>{showExamples?'가상 예시 숨기기':'가상 예시 보기'}</button>}</div></div>
 {error&&<p role="alert" className="error">{error}</p>}{feed?.state==='ERROR'&&<p role="alert" className="error">{feed.message}</p>}
 {feed&&<p className="fee-help">{feed.weekStart} ~ {feed.weekEnd} · 한국 시간 기준{feed.fetchedAt&&' · 마지막 확인 '+new Date(feed.fetchedAt).toLocaleString('ko-KR',{timeZone:'Asia/Seoul'})} · 새로고침은 최소 30초 간격으로 Slack에 반영됩니다.</p>}
 <div className="toolbar"><input aria-label="소식 검색" placeholder="소식 내용 검색" value={query} onChange={event=>setQuery(event.target.value)}/></div>
 <div className="filter-tabs">{['전체','공지','보강','결석','신규 문의','기타'].map(category=><button key={category} className={filter===category?'chosen':''} onClick={()=>setFilter(category)}>{category}</button>)}</div>
 {showExamples&&<p className="demo-label">화면 확인용 가상 예시입니다. Slack에서 가져온 글이 아닙니다.</p>}
 {feed?.truncated&&<p role="status" className="error">이번 주 글이 많아 최신 100개만 확인했습니다. 이전 글은 Slack 원문에서 확인하세요.</p>}
 <div className="news-grid">{filtered.map(entry=><article key={entry.id}><span className="pill">{entry.category}</span><p style={{whiteSpace:'pre-wrap',overflowWrap:'anywhere'}}>{entry.text}</p>{entry.postedAt&&<small>{new Date(entry.postedAt).toLocaleString('ko-KR',{timeZone:'Asia/Seoul'})}</small>}{entry.attachments&&<p className="fee-help">첨부파일은 Slack 원문에서 확인하세요.</p>}{entry.replyCount>0&&<p className="fee-help">댓글 {entry.replyCount}개 · 댓글 내용은 원문에서 확인하세요.</p>}{entry.url&&<p><a href={entry.url} target="_blank" rel="noopener noreferrer">Slack 원문 보기 ↗</a></p>}</article>)}</div>
 {!loading&&!filtered.length&&<div className="empty"><h3>{feed?.state==='CONNECTED'?'표시할 소식이 없습니다.':'Slack 채널을 연결해 주세요.'}</h3><p>{feed?.state==='CONNECTED'?'이번 주 글이나 검색·분류 조건을 확인하세요.':'연결 정보는 서버에만 저장하며, 설정 후 서버를 다시 실행해야 합니다.'}</p></div>}
 <p className="fee-help">채널의 본문 글을 표시합니다. [분류] 없는 글은 기타로 표시하며, 댓글·수정 이력·첨부파일 내용은 수집하지 않습니다. 학생 등록과 시간표는 자동으로 변경하지 않습니다.</p></div>;
}
