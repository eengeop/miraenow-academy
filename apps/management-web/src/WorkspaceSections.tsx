import {lazy,Suspense,useEffect,useState} from 'react';
const PdfPreview=lazy(()=>import('./PdfPreview'));
type Recipient={id:string;name:string;school:string;grade:string;studentPhone:string;parentPhone:string};

export function MessagesPanel({students}:{students:Recipient[]}) {
  const [text,setText]=useState(''),[query,setQuery]=useState(''),[target,setTarget]=useState('학부모');
  const [selected,setSelected]=useState<string[]>([]);
  const filtered=students.filter(s=>s.name.includes(query));
  return <div className="workspace-body"><div className="section-banner"><span className="pill">발송 업체 미연결</span><p>개인·단체 메시지를 준비하는 화면입니다. 실제 문자 발송과 예약은 아직 지원하지 않습니다.</p></div>
    <div className="message-layout"><section><h3>받는 사람</h3><div className="toolbar"><select aria-label="메시지 수신 대상" value={target} onChange={e=>setTarget(e.target.value)}><option>학부모</option><option>학생</option></select><input aria-label="수신 학생 검색" placeholder="학생 검색" value={query} onChange={e=>setQuery(e.target.value)}/></div>
      <div className="recipient-list">{filtered.map(s=><label key={s.id}><input type="checkbox" checked={selected.includes(s.id)} onChange={e=>setSelected(all=>e.target.checked?[...all,s.id]:all.filter(id=>id!==s.id))}/><span><strong>{s.name}</strong><small>{s.school}{s.grade.slice(1)} · {(target==='학부모'?s.parentPhone:s.studentPhone)||'연락처 미등록'}</small></span></label>)}{!filtered.length&&<p className="empty">검색 결과가 없습니다.</p>}</div></section>
      <section className="message-compose"><h3>메시지 작성</h3><label>내용<textarea aria-label="메시지 내용" value={text} onChange={e=>setText(e.target.value)} placeholder="학원 안내 내용을 작성해 보세요." maxLength={2000}/></label><p className="muted">{text.length}자 · 선택 {selected.length}명</p><div className="message-preview"><small>미리보기</small><p>{text||'작성한 내용이 여기에 표시됩니다.'}</p></div><button className="primary" disabled>발송 기능 준비 중</button><p className="fee-help">작성 내용은 이 화면에서만 유지됩니다.</p></section>
    </div></div>;
}

export function WeeklyNewsPanel(){
  const [examples,setExamples]=useState(false),[filter,setFilter]=useState('전체');
  const cards=[{type:'보강',title:'가상학생 1 보강 일정 확인',text:'담당 선생님이 보강 가능 시간을 확인하는 예시입니다.'},{type:'결석',title:'가상학생 2 결석 전달',text:'수업 담당자에게 결석 사유와 후속 확인을 전달하는 예시입니다.'},{type:'신규 문의',title:'가상 신규생 상담 문의',text:'희망 과목과 상담 담당자를 정리하는 예시입니다.'}];
  return <div className="workspace-body"><div className="section-banner"><span className="pill">Slack 채널 미지정</span><p>지정 채널을 연결하면 이번 주의 보강·결석·신규 문의·공지 내용을 이곳에서 모아볼 예정입니다.</p><button onClick={()=>setExamples(!examples)}>{examples?'가상 예시 숨기기':'가상 예시 보기'}</button></div><div className="filter-tabs">{['전체','공지','보강','결석','신규 문의'].map(t=><button key={t} className={filter===t?'chosen':''} onClick={()=>setFilter(t)}>{t}</button>)}</div>
    {examples?<><p className="demo-label">아래는 화면 구성을 위한 가상 예시입니다. 실제 Slack 내용을 읽거나 요약하지 않았습니다.</p><div className="news-grid">{cards.filter(c=>filter==='전체'||c.type===filter).map(c=><article key={c.type}><span className="pill">{c.type}</span><h3>{c.title}</h3><p>{c.text}</p><small>가상 예시 · 연결 후 원문 이동 지원 예정</small></article>)}</div>{filter==='공지'&&<p className="empty">공지 예시가 없습니다.</p>}</>:<div className="empty"><h3>이번 주 소식을 한곳에서</h3><p>아직 연결된 학원 채널이 없습니다.</p></div>}
  </div>;
}

export function MaterialsPanel(){
  const [folder,setFolder]=useState('전체 자료'),[query,setQuery]=useState(''),[preview,setPreview]=useState(false);
  const hasSample=(folder==='전체 자료'||folder==='국어')&&'샘플 학습지.pdf'.includes(query);
  return <div className="workspace-body"><div className="section-banner"><span className="pill">자료실 데모</span><p>과목별 자료를 찾고 PDF를 바로 열어보는 공간입니다. 실제 업로드·저장소 연결은 준비 중입니다.</p></div><div className="library-layout"><nav aria-label="학습 자료 폴더">{['전체 자료','국어','영어','수학','과학'].map(f=><button key={f} className={folder===f?'chosen':''} onClick={()=>setFolder(f)}>{f}</button>)}</nav><section><div className="toolbar"><h3>{folder}</h3><input aria-label="학습 자료 검색" value={query} onChange={e=>setQuery(e.target.value)} placeholder="자료 이름 검색"/></div>{hasSample?<button className="file-card" onClick={()=>setPreview(true)}><span className="pdf-icon">PDF</span><strong>샘플 학습지.pdf</strong><small>국어 · 가상 자료 · 1페이지</small><span>클릭하여 미리보기 →</span></button>:<p className="empty">표시할 자료가 없습니다.</p>}</section></div>{preview&&<Suspense fallback={<div className="overlay"><div className="dialog"><p role="status">PDF 뷰어를 준비하는 중입니다.</p><button onClick={()=>setPreview(false)}>닫기</button></div></div>}><PdfPreview onClose={()=>setPreview(false)}/></Suspense>}</div>;
}

export function DocumentsPanel({load}:{load:()=>Promise<{categories:string[];files:unknown[]}>}){
  const [categories,setCategories]=useState<string[]>([]),[error,setError]=useState(''),[loading,setLoading]=useState(true);
  useEffect(()=>{let active=true;load().then(data=>{if(active)setCategories(data.categories);}).catch(()=>{if(active)setError('서류 목록에 접근할 수 없습니다.');}).finally(()=>{if(active)setLoading(false);});return()=>{active=false;};},[]);
  return <div className="workspace-body"><div className="section-banner"><span className="pill">원장·실장 전용</span><p>사업자 등록증, 날인 자료, 계약서, 이수증 등을 관리할 공간입니다. 실제 업로드·파일 보관 기능은 아직 연결되지 않았습니다.</p></div>{error?<p role="alert" className="error">{error}</p>:loading?<p className="empty">불러오는 중입니다.</p>:<div className="document-grid">{categories.map(c=><article key={c}><span className="folder-icon">▱</span><h3>{c}</h3><p>등록된 서류 없음</p></article>)}</div>}</div>;
}
