import {lazy,Suspense,useEffect,useRef,useState} from 'react';
import {studentLabel,searchKey} from './studentLabel';
import {addMessageRecipients,recipientLabel} from './messageRecipients';
import type {QueuedRecipient} from './messageRecipients';
const PdfPreview=lazy(()=>import('./PdfPreview'));
type Recipient={id:string;name:string;school:string;grade:string;studentPhone:string;parentPhone:string};

export function MessagesPanel({students}:{students:Recipient[]}) {
  const [text,setText]=useState(''),[query,setQuery]=useState(''),[targets,setTargets]=useState(['학부모']);
  const [selected,setSelected]=useState<string[]>([]),[images,setImages]=useState<{name:string;url:string}[]>([]),[error,setError]=useState('');
  const [recipients,setRecipients]=useState<QueuedRecipient[]>([]),[recipientNotice,setRecipientNotice]=useState('');
  const urls=useRef(new Set<string>());
  useEffect(()=>()=>{urls.current.forEach(url=>URL.revokeObjectURL(url));},[]);
  const filtered=students.filter(s=>searchKey(s.name+' '+s.school+' '+s.grade).includes(searchKey(query)));
  function addRecipients(){
    const added=addMessageRecipients(recipients,students.filter(student=>selected.includes(student.id)),targets);
    setRecipients(added.recipients);setSelected([]);
    setRecipientNotice(`발송인원 명단에 반영했습니다${added.missing?' · 연락처 미등록 '+added.missing+'건 제외':''}`);
  }
  function attach(files:FileList|null){
    setError('');if(!files)return;
    const incoming=Array.from(files);
    if(incoming.length+images.length>3){setError('데모에서는 사진을 3장까지 첨부할 수 있습니다.');return;}
    if(incoming.some(f=>!['image/png','image/jpeg','image/webp'].includes(f.type)||f.size>5*1024*1024)){setError('PNG·JPG·WebP, 장당 5MB 이하의 사진을 선택하세요.');return;}
    setImages(all=>[...all,...incoming.map(f=>{const url=URL.createObjectURL(f);urls.current.add(url);return {name:f.name,url};})]);
  }
  return <div className="workspace-body"><div className="section-banner"><span className="pill">발송 업체 미연결</span><p>사진 첨부와 메시지를 준비하는 화면입니다. 실제 문자·사진 발송과 예약은 아직 지원하지 않습니다.</p></div>
    <div className="message-layout"><section><h3>받는 사람</h3><fieldset className="recipient-targets"><legend>수신 대상 · 복수 선택</legend>{['학생','학부모'].map(t=><label key={t}><input type="checkbox" checked={targets.includes(t)} onChange={e=>setTargets(all=>e.target.checked?[...all,t]:all.filter(x=>x!==t))}/>{t}</label>)}</fieldset><input className="recipient-search" aria-label="수신 학생 검색" placeholder="이름·학교·학년 검색 (예: 중1, 고1)" value={query} onChange={e=>setQuery(e.target.value)}/>
      <div className="recipient-list">{filtered.map(s=><label key={s.id}><input type="checkbox" checked={selected.includes(s.id)} onChange={e=>setSelected(all=>e.target.checked?[...all,s.id]:all.filter(id=>id!==s.id))}/><span><strong>{s.name}</strong><small>{studentLabel(s)}</small>{targets.map(t=><small key={t}>{t}: {(t==='학부모'?s.parentPhone:s.studentPhone)||'연락처 미등록'}</small>)}</span></label>)}{!filtered.length&&<p className="empty">검색 결과가 없습니다.</p>}</div><button className="primary add-recipients" disabled={!selected.length||!targets.length} onClick={addRecipients}>발송인원추가</button><p className="fee-help">선택 후 추가 버튼을 눌러 발송인원 명단에 넣으세요. 연락처가 없는 대상은 제외됩니다.</p></section>
      <section className="message-compose"><div className="recipient-queue"><div><h3>발송인원 명단 · {recipients.length}명</h3><button disabled={!recipients.length} onClick={()=>{setRecipients([]);setRecipientNotice('발송인원 명단을 비웠습니다.');}}>전체 비우기</button></div>{!recipients.length?<p className="muted">왼쪽에서 대상을 선택한 후 발송인원추가를 눌러 주세요.</p>:<ul>{recipients.map(recipient=><li key={recipient.key}><span>{recipientLabel(recipient)}</span><button aria-label={`${recipientLabel(recipient)} 명단에서 제거`} onClick={()=>setRecipients(all=>all.filter(item=>item.key!==recipient.key))}>제거</button></li>)}</ul>}{recipientNotice&&<p role="status" className="fee-help">{recipientNotice}</p>}</div><h3>메시지 작성</h3><label>내용<textarea aria-label="메시지 내용" value={text} onChange={e=>setText(e.target.value)} placeholder="학원 안내 내용을 작성해 보세요." maxLength={2000}/></label><p className="muted">{text.length}자 · 발송인원 명단 {recipients.length}명 · 추가 대기 학생 {selected.length}명</p>
      <label className="image-upload">사진 첨부<input type="file" accept="image/png,image/jpeg,image/webp" multiple aria-label="메시지 사진 첨부" onChange={e=>{attach(e.target.files);e.target.value='';}}/></label><small className="muted">데모: 3장까지, 장당 5MB 이하 · 기기에서만 미리보기</small>{error&&<p role="alert" className="error">{error}</p>}
      <div className="attachment-grid">{images.map(img=><div key={img.url}><img src={img.url} alt={img.name}/><button aria-label={img.name+' 첨부 제거'} onClick={()=>{URL.revokeObjectURL(img.url);urls.current.delete(img.url);setImages(all=>all.filter(x=>x.url!==img.url));}}>제거</button></div>)}</div>
      <div className="message-preview"><small>미리보기{images.length?' · 사진 '+images.length+'장':''}</small><p>{text||'작성한 내용이 여기에 표시됩니다.'}</p></div><button className="primary" disabled>발송 기능 준비 중</button><p className="fee-help">내용·사진은 전송되지 않으며 이 화면에서만 유지됩니다.</p></section>
    </div></div>;
}

export function WeeklyNewsPanel(){
  const [examples,setExamples]=useState(false),[filter,setFilter]=useState('전체');
  const cards=[{type:'보강',title:'가상학생 1 보강 일정 확인',text:'담당 선생님이 보강 가능 시간을 확인하는 예시입니다.'},{type:'결석',title:'가상학생 2 결석 전달',text:'수업 담당자에게 결석 사유와 후속 확인을 전달하는 예시입니다.'},{type:'신규 문의',title:'가상 신규생 상담 문의',text:'희망 과목과 상담 담당자를 정리하는 예시입니다.'}];
  return <div className="workspace-body"><div className="section-banner"><span className="pill">Slack 채널 미지정</span><p>지정 채널을 연결하면 이번 주의 보강·결석·신규 문의·공지 내용을 이곳에서 모아볼 예정입니다.</p><button onClick={()=>setExamples(!examples)}>{examples?'가상 예시 숨기기':'가상 예시 보기'}</button></div><div className="filter-tabs">{['전체','공지','보강','결석','신규 문의'].map(t=><button key={t} className={filter===t?'chosen':''} onClick={()=>setFilter(t)}>{t}</button>)}</div>
    {examples?<><p className="demo-label">아래는 화면 구성을 위한 가상 예시입니다. 실제 Slack 내용을 읽거나 요약하지 않았습니다.</p><div className="news-grid">{cards.filter(c=>filter==='전체'||c.type===filter).map(c=><article key={c.type}><span className="pill">{c.type}</span><h3>{c.title}</h3><p>{c.text}</p><small>가상 예시 · 연결 후 원문 이동 지원 예정</small></article>)}</div>{filter==='공지'&&<p className="empty">공지 예시가 없습니다.</p>}</>:<div className="empty"><h3>이번 주 소식을 한곳에서</h3><p>아직 연결된 학원 채널이 없습니다.</p></div>}
  </div>;
}

export function MaterialsPanel({loadTags,saveTags}:{loadTags:()=>Promise<string[]>;saveTags:(tags:string[])=>Promise<string[]>}){
  const [folder,setFolder]=useState('전체 자료'),[query,setQuery]=useState(''),[preview,setPreview]=useState(false);
  const [tags,setTags]=useState<string[]>([]),[tagInput,setTagInput]=useState(''),[tagError,setTagError]=useState('');
  useEffect(()=>{let active=true;loadTags().then(tags=>{if(active)setTags(tags);}).catch(()=>{if(active)setTagError('태그를 불러오지 못했습니다.');});return()=>{active=false;};},[]);
  const key=searchKey(query);
  const hasSample=(folder==='전체 자료'||folder==='국어')&&('샘플 학습지.pdf'.includes(query)||tags.some(tag=>searchKey(tag).includes(key)));
  async function updateTags(next:string[]){try{setTags(await saveTags(next));setTagError('');return true;}catch{setTagError('태그를 저장하지 못했습니다. 다시 시도하세요.');return false;}}
  async function addTag(){const tag=searchKey(tagInput);setTagError('');if(!tag)return;if(tag.length>30||tags.length>=20){setTagError('태그는 30자 이하, 20개까지 입력하세요.');return;}if(await updateTags(tags.includes(tag)?tags:[...tags,tag]))setTagInput('');}
  return <div className="workspace-body"><div className="section-banner"><span className="pill">자료실 데모</span><p>파일명 또는 학생 해시태그로 검색하고 PDF를 열어보세요. 태그는 학원별로 저장되며 서버 재시작 시 초기화됩니다.</p></div><div className="library-layout"><nav aria-label="학습 자료 폴더">{['전체 자료','국어','영어','수학','과학'].map(f=><button key={f} className={folder===f?'chosen':''} onClick={()=>setFolder(f)}>{f}</button>)}</nav><section><div className="toolbar"><h3>{folder}</h3><input aria-label="학습 자료 검색" value={query} onChange={e=>setQuery(e.target.value)} placeholder="파일명·해시태그 검색"/></div>{hasSample?<article className="material-item"><button className="file-card" onClick={()=>setPreview(true)}><span className="pdf-icon">PDF</span><strong>샘플 학습지.pdf</strong><small>국어 · 가상 자료 · 1페이지</small><span>클릭하여 미리보기 →</span></button><div className="material-tags">{tags.map(tag=><span key={tag}>#{tag}<button aria-label={tag+' 태그 삭제'} onClick={()=>updateTags(tags.filter(x=>x!==tag))}>×</button></span>)}</div><div className="tag-editor"><input aria-label="자료 해시태그 추가" value={tagInput} maxLength={31} placeholder="학생 태그 추가" onChange={e=>setTagInput(e.target.value)} onKeyDown={e=>{if(e.key==='Enter'){e.preventDefault();addTag();}}}/><button onClick={addTag}>추가</button></div>{tagError&&<p role="alert" className="error">{tagError}</p>}</article>:<p className="empty">표시할 자료가 없습니다.</p>}</section></div>{preview&&<Suspense fallback={<div className="overlay"><div className="dialog"><p role="status">PDF 뷰어를 준비하는 중입니다.</p><button onClick={()=>setPreview(false)}>닫기</button></div></div>}><PdfPreview onClose={()=>setPreview(false)}/></Suspense>}</div>;
}

export function DocumentsPanel({load}:{load:()=>Promise<{categories:string[];files:unknown[]}>}){
  const [categories,setCategories]=useState<string[]>([]),[error,setError]=useState(''),[loading,setLoading]=useState(true);
  useEffect(()=>{let active=true;load().then(data=>{if(active)setCategories(data.categories);}).catch(()=>{if(active)setError('서류 목록에 접근할 수 없습니다.');}).finally(()=>{if(active)setLoading(false);});return()=>{active=false;};},[]);
  return <div className="workspace-body"><div className="section-banner"><span className="pill">원장·실장 전용</span><p>사업자 등록증, 날인 자료, 계약서, 이수증 등을 관리할 공간입니다. 실제 업로드·파일 보관 기능은 아직 연결되지 않았습니다.</p></div>{error?<p role="alert" className="error">{error}</p>:loading?<p className="empty">불러오는 중입니다.</p>:<div className="document-grid">{categories.map(c=><article key={c}><span className="folder-icon">▱</span><h3>{c}</h3><p>등록된 서류 없음</p></article>)}</div>}</div>;
}
