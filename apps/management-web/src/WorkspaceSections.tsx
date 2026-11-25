import {useEffect,useRef,useState} from 'react';
import {studentLabel,searchKey} from './studentLabel';
import {addMessageRecipients,recipientLabel} from './messageRecipients';
import type {QueuedRecipient} from './messageRecipients';
type Recipient={id:string;name:string;school:string;grade:string;studentPhone:string;parentPhone:string;fatherPhone:string;motherPhone:string};

export type TestRecord={text:string;recipients:{studentId:string;target:string}[];attachmentCount:number;scheduledAt:string|null};
export function MessagesPanel({students,onRecord}:{students:Recipient[];onRecord?:(input:TestRecord)=>Promise<void>}) {
  const [scheduled,setScheduled]=useState(''),[saving,setSaving]=useState(false);
  const [text,setText]=useState(''),[query,setQuery]=useState(''),[targets,setTargets]=useState(['부','모']);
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
    <div className="message-layout"><section><h3>받는 사람</h3><fieldset className="recipient-targets"><legend>수신 대상 · 복수 선택</legend>{['학생','부','모',...(students.some(student=>student.parentPhone)?['학부모']:[])].map(t=><label key={t}><input type="checkbox" checked={targets.includes(t)} onChange={e=>setTargets(all=>e.target.checked?[...all,t]:all.filter(x=>x!==t))}/>{t}</label>)}</fieldset><input className="recipient-search" aria-label="수신 학생 검색" placeholder="이름·학교·학년 검색 (예: 중1, 고1)" value={query} onChange={e=>setQuery(e.target.value)}/>
      <div className="recipient-list">{filtered.map(s=><label key={s.id}><input type="checkbox" checked={selected.includes(s.id)} onChange={e=>setSelected(all=>e.target.checked?[...all,s.id]:all.filter(id=>id!==s.id))}/><span><strong>{s.name}</strong><small>{studentLabel(s)}</small>{targets.map(t=><small key={t}>{t}: {(t==='학부모'?s.parentPhone:t==='부'?s.fatherPhone:t==='모'?s.motherPhone:s.studentPhone)||'연락처 미등록'}</small>)}</span></label>)}{!filtered.length&&<p className="empty">검색 결과가 없습니다.</p>}</div><button className="primary add-recipients" disabled={!selected.length||!targets.length} onClick={addRecipients}>발송인원추가</button><p className="fee-help">선택 후 추가 버튼을 눌러 발송인원 명단에 넣으세요. 연락처가 없는 대상은 제외됩니다.</p></section>
      <section className="message-compose"><div className="recipient-queue"><div><h3>발송인원 명단 · {recipients.length}명</h3><button disabled={!recipients.length} onClick={()=>{setRecipients([]);setRecipientNotice('발송인원 명단을 비웠습니다.');}}>전체 비우기</button></div>{!recipients.length?<p className="muted">왼쪽에서 대상을 선택한 후 발송인원추가를 눌러 주세요.</p>:<ul>{recipients.map(recipient=><li key={recipient.key}><span>{recipientLabel(recipient)}</span><button aria-label={`${recipientLabel(recipient)} 명단에서 제거`} onClick={()=>setRecipients(all=>all.filter(item=>item.key!==recipient.key))}>제거</button></li>)}</ul>}{recipientNotice&&<p role="status" className="fee-help">{recipientNotice}</p>}</div><h3>메시지 작성</h3><label>내용<textarea aria-label="메시지 내용" value={text} onChange={e=>setText(e.target.value)} placeholder="학원 안내 내용을 작성해 보세요." maxLength={2000}/></label><p className="muted">{text.length}자 · 발송인원 명단 {recipients.length}명 · 추가 대기 학생 {selected.length}명</p>
      <label className="image-upload">사진 첨부<input type="file" accept="image/png,image/jpeg,image/webp" multiple aria-label="메시지 사진 첨부" onChange={e=>{attach(e.target.files);e.target.value='';}}/></label><small className="muted">데모: 3장까지, 장당 5MB 이하 · 기기에서만 미리보기</small>{error&&<p role="alert" className="error">{error}</p>}
      <div className="attachment-grid">{images.map(img=><div key={img.url}><img src={img.url} alt={img.name}/><button aria-label={img.name+' 첨부 제거'} onClick={()=>{URL.revokeObjectURL(img.url);urls.current.delete(img.url);setImages(all=>all.filter(x=>x.url!==img.url));}}>제거</button></div>)}</div>
      <div className="message-preview"><small>미리보기{images.length?' · 사진 '+images.length+'장':''}</small><p>{text||'작성한 내용이 여기에 표시됩니다.'}</p></div><button className="primary" disabled>발송 기능 준비 중</button>{onRecord&&<div className="test-message-actions"><label>시험 예약 시각 · 선택<input type="datetime-local" value={scheduled} onChange={event=>setScheduled(event.target.value)}/></label><button disabled={saving||!text.trim()||!recipients.length} onClick={async()=>{setSaving(true);setError('');try{await onRecord({text,recipients:recipients.map(item=>{const position=item.key.lastIndexOf(':');return {studentId:item.key.slice(0,position),target:item.key.slice(position+1)};}),attachmentCount:images.length,scheduledAt:scheduled?scheduled+':00+09:00':null});setRecipientNotice('시험 기록을 저장했습니다. 실제 발송·예약은 하지 않았습니다.');}catch(error){setError((error as Error).message);}finally{setSaving(false);}}}>{saving?'저장 중…':scheduled?'시험 예약 기록 저장':'시험 발송 기록 저장'}</button></div>}<p className="fee-help">시험 기록에는 내용·수신 대상·사진 개수만 저장됩니다. 사진 파일은 저장하지 않으며, 실제 발송과 예약 처리는 하지 않습니다.</p></section>
    </div></div>;
}

export function WeeklyNewsPanel(){
  const [examples,setExamples]=useState(false),[filter,setFilter]=useState('전체');
  const cards=[{type:'보강',title:'가상학생 1 보강 일정 확인',text:'담당 선생님이 보강 가능 시간을 확인하는 예시입니다.'},{type:'결석',title:'가상학생 2 결석 전달',text:'수업 담당자에게 결석 사유와 후속 확인을 전달하는 예시입니다.'},{type:'신규 문의',title:'가상 신규생 상담 문의',text:'희망 과목과 상담 담당자를 정리하는 예시입니다.'}];
  return <div className="workspace-body"><div className="section-banner"><span className="pill">Slack 채널 미지정</span><p>지정 채널을 연결하면 이번 주의 보강·결석·신규 문의·공지 내용을 이곳에서 모아볼 예정입니다.</p><button onClick={()=>setExamples(!examples)}>{examples?'가상 예시 숨기기':'가상 예시 보기'}</button></div><div className="filter-tabs">{['전체','공지','보강','결석','신규 문의'].map(t=><button key={t} className={filter===t?'chosen':''} onClick={()=>setFilter(t)}>{t}</button>)}</div>
    {examples?<><p className="demo-label">아래는 화면 구성을 위한 가상 예시입니다. 실제 Slack 내용을 읽거나 요약하지 않았습니다.</p><div className="news-grid">{cards.filter(c=>filter==='전체'||c.type===filter).map(c=><article key={c.type}><span className="pill">{c.type}</span><h3>{c.title}</h3><p>{c.text}</p><small>가상 예시 · 연결 후 원문 이동 지원 예정</small></article>)}</div>{filter==='공지'&&<p className="empty">공지 예시가 없습니다.</p>}</>:<div className="empty"><h3>이번 주 소식을 한곳에서</h3><p>아직 연결된 학원 채널이 없습니다.</p></div>}
  </div>;
}
