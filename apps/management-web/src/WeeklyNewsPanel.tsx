import {useEffect,useState} from 'react';

type Entry={id:string;category:string;text:string;postedAt:string;authorName?:string;url?:string;hasThread?:boolean;deliveryState?:string;deliveryMessage?:string};
type Feed={state:'DISCONNECTED'|'CONNECTED'|'SETUP';message:string;weekStart:string;weekEnd:string;fetchedAt:string;entries:Entry[]};
type Reply={id:string;authorName:string;text:string;postedAt:string;attachments:boolean};
type ThreadPage={replies:Reply[];nextCursor:string;fetchedAt:string};
type Request=(path:string,init?:RequestInit)=>Promise<unknown>;
const examples:Entry[]=[{id:'example-1',category:'보강',text:'가상학생 1의 보강 가능 시간을 확인해 주세요.',postedAt:'',authorName:'가상 선생님'},{id:'example-2',category:'결석',text:'가상학생 2 결석 전달 예시입니다.',postedAt:'',authorName:'가상 선생님'}];
const date=(value:string)=>value?new Date(value).toLocaleString('ko-KR',{timeZone:'Asia/Seoul'}):'';
const deliveryLabels:Record<string,string>={PENDING:'Slack 게시 대기',SENDING:'Slack 게시 중',PUBLISHED:'Slack 게시 완료',FAILED:'Slack 게시 실패',UNKNOWN:'Slack 게시 확인 필요',LEGACY:'이전 웹 전용 기록'};

function NewsThread({entry,request}:{entry:Entry;request:Request}){
 const [open,setOpen]=useState(false),[page,setPage]=useState<ThreadPage|null>(null),[loading,setLoading]=useState(false),[error,setError]=useState('');
 async function load(more=false){
  if(loading)return;setLoading(true);setError('');
  try{
   const next=await request(`/${encodeURIComponent(entry.id)}/thread${more&&page?.nextCursor?`?cursor=${encodeURIComponent(page.nextCursor)}`:''}`) as ThreadPage;
   setPage(previous=>more&&previous?{...next,replies:[...new Map([...previous.replies,...next.replies].map(reply=>[reply.id,reply])).values()]}:next);
  }catch(error){setError((error as Error).message);}finally{setLoading(false);}
 }
 return <div className="news-thread">
  <button aria-expanded={open} aria-controls={`thread-${entry.id}`} onClick={()=>{setOpen(value=>!value);if(!open&&!page)void load();}}>{open?'댓글 접기':`댓글 보기${page?` (${page.replies.length}${page.nextCursor?'+':''})`:''}`}</button>
  {open&&<section id={`thread-${entry.id}`} aria-label="Slack 스레드 댓글">
   <div className="news-thread-toolbar"><b>스레드 댓글</b><button disabled={loading} onClick={()=>void load()}>{loading?'불러오는 중…':'댓글 새로고침'}</button></div>
   {error&&<p role="alert" className="error">{error}</p>}
   {page&&<><ol>{page.replies.map(reply=><li key={reply.id}><div className="news-byline"><b>{reply.authorName}</b><time dateTime={reply.postedAt}>{date(reply.postedAt)}</time></div><p className="news-body">{reply.text||'(본문 없음)'}</p>{reply.attachments&&<small>첨부파일은 Slack에서 확인해 주세요.</small>}</li>)}</ol>
    {!page.replies.length&&<p>아직 댓글이 없습니다.</p>}
    {page.nextCursor&&<button disabled={loading} onClick={()=>void load(true)}>댓글 더 보기</button>}
    <small>조회: {date(page.fetchedAt)} · 새 조회는 최대 30초 간격으로 반영됩니다.</small></>}
  </section>}
 </div>;
}

export function WeeklyNewsPanel({request}:{request:Request}){
 const [feed,setFeed]=useState<Feed|null>(null),[loading,setLoading]=useState(true),[error,setError]=useState('');
 const [filter,setFilter]=useState('전체'),[query,setQuery]=useState(''),[showExamples,setShowExamples]=useState(false);
 useEffect(()=>{let active=true;request('').then(data=>{if(active)setFeed(data as Feed);}).catch(error=>{if(active)setError(error.message);}).finally(()=>{if(active)setLoading(false);});return()=>{active=false;};},[]);
 async function refresh(){setLoading(true);setShowExamples(false);setError('');try{setFeed(await request('') as Feed);}catch(error){setError((error as Error).message);}finally{setLoading(false);}}
 const entries=showExamples?examples:feed?.entries||[];
 const filtered=entries.filter(entry=>(filter==='전체'||entry.category===filter)&&`${entry.text} ${entry.authorName??''}`.toLocaleLowerCase().includes(query.trim().toLocaleLowerCase()));
 return <div className="workspace-body">
  <div className="section-banner"><span className="pill">{loading?'소식 확인 중':feed?.state==='CONNECTED'?'Slack 명령어 연결됨':feed?.state==='SETUP'?'Slack 명령어 설정 필요':'Slack 미연결'}</span>
   <p>{feed?.message||'명령어로 등록한 소식과 해당 게시글의 댓글만 표시합니다.'}</p>
   <div className="actions"><button disabled={loading} onClick={refresh}>{loading?'불러오는 중…':'새로고침'}</button>{feed?.state==='DISCONNECTED'&&<button onClick={()=>setShowExamples(value=>!value)}>{showExamples?'가상 예시 숨기기':'가상 예시 보기'}</button>}</div>
  </div>
  {error&&<p role="alert" className="error">{error}</p>}
  <p className="fee-help">Slack에서 /공지 · /보강 · /결석 · /신규 → 내용 입력 → 등록하면 웹에 저장하고 현재 Slack 채널에도 게시합니다.</p>
  {feed&&<p className="fee-help">{feed.weekStart} ~ {feed.weekEnd} · 한국 시간 기준 · 새로고침하면 게시 상태를 확인할 수 있습니다.</p>}
  <div className="toolbar"><input aria-label="소식 검색" placeholder="소식 내용·작성자 검색" value={query} onChange={event=>setQuery(event.target.value)}/></div>
  <div className="filter-tabs">{['전체','공지','보강','결석','신규 문의'].map(category=><button key={category} className={filter===category?'chosen':''} onClick={()=>setFilter(category)}>{category}</button>)}</div>
  {showExamples&&<p className="demo-label">화면 확인용 가상 예시입니다. Slack에서 등록한 글이 아닙니다.</p>}
  <div className="news-grid">{filtered.map(entry=><article key={entry.id}>
   <div className="news-card-heading"><span className="pill">{entry.category}</span>{entry.deliveryState&&<small className={['FAILED','UNKNOWN'].includes(entry.deliveryState)?'news-warning':''}>{deliveryLabels[entry.deliveryState]??'게시 상태 확인 필요'}</small>}</div>
   <div className="news-byline"><b>{entry.authorName||'작성자 확인 전'}</b>{entry.postedAt&&<time dateTime={entry.postedAt}>{date(entry.postedAt)}</time>}</div>
   <p className="news-body">{entry.text}</p>
   {entry.deliveryMessage&&<p className="news-warning" role="status">{entry.deliveryMessage}</p>}
   {entry.url&&<a href={entry.url} target="_blank" rel="noopener noreferrer">Slack 채널 열기 ↗</a>}
   {entry.hasThread&&<NewsThread entry={entry} request={request}/>}
  </article>)}</div>
  {!loading&&!filtered.length&&<div className="empty"><h3>표시할 소식이 없습니다.</h3><p>이번 주에 명령어로 등록한 소식과 검색·분류 조건을 확인하세요.</p></div>}
  <p className="fee-help">일반 채널 글은 가져오지 않습니다. 댓글 보기를 누르면 해당 게시글의 스레드만 조회합니다. 댓글 작성·수정·삭제와 첨부파일 확인은 Slack에서 해 주세요. 이전 웹 전용 기록은 자동으로 게시하지 않습니다.</p>
 </div>;
}
