import React, {useEffect, useState} from 'react';
import {createRoot} from 'react-dom/client';
import './styles.css';
import {studentLabel} from './studentLabel';
import {StudentPicker} from './StudentPicker';
import {MessagesPanel,WeeklyNewsPanel,MaterialsPanel,DocumentsPanel} from './WorkspaceSections';
import {ContactInputs,StudentContactDialog} from './StudentContactDialog';
import {CourseFeeFields} from './CourseFeeFields';
import {TuitionPanel} from './TuitionPanel';
import type {TuitionRate,RateInput} from './tuition';
type Course={subject:string;monthlyFee?:number};
type Student={id:string;academyId:string;name:string;school:string;grade:string;courses:Course[];studentPhone:string;parentPhone:string;notes:string;status:string;schoolPending:boolean};
type Lesson={id:string;studentId:string;subject:string;day:number;start:string;end:string};
type Account={id:string;name:string;role:string;academyId:string|null};
type Academy={id:string;name:string};
const days=['월','화','수','목','금','토','일'],subjects=['국어','영어','수학','과학'];
const slots=Array.from({length:26},(_,i)=>`${String(9+Math.floor(i/2)).padStart(2,'0')}:${i%2?'30':'00'}`);
const grades=['초1','초2','초3','초4','초5','초6','중1','중2','중3','고1','고2','고3'];
const money=(n:number)=>n.toLocaleString('ko-KR')+'원';
function App(){
 const [account,setAccount]=useState('owner'),[accounts,setAccounts]=useState<Account[]>([]);
 const [academy,setAcademy]=useState('a'),[academies,setAcademies]=useState<Academy[]>([]);
 const [studentStatus,setStudentStatus]=useState('ACTIVE');
 const [editingStudent,setEditingStudent]=useState<Student|null>(null);
 const [registrationGrade,setRegistrationGrade]=useState('고1');
 const [rates,setRates]=useState<TuitionRate[]>([]);
 const [students,setStudents]=useState<Student[]>([]),[lessons,setLessons]=useState<Lesson[]>([]),[tab,setTab]=useState('시간표');
 const [selected,setSelected]=useState(''),[subjectFilter,setSubjectFilter]=useState(''),[query,setQuery]=useState('');
 const [form,setForm]=useState<'student'|'lesson'|null>(null),[chosen,setChosen]=useState<string[]>([]),[lessonStudent,setLessonStudent]=useState('');
 const [error,setError]=useState(''),[busy,setBusy]=useState(false),[loading,setLoading]=useState(true),[notice,setNotice]=useState('');
 const canFinance=account==='owner'||account==='manager-a';
 async function api(path:string,init:RequestInit={}){
   const r=await fetch('/api'+path,{...init,headers:{'Content-Type':'application/json','X-Demo-Account':account}});
   if(!r.ok){const data=await r.json().catch(()=>({}));throw new Error(data.message||(r.status===403?'이 작업을 수행할 권한이 없습니다.':'요청을 완료하지 못했습니다. 서버와 입력값을 확인해 주세요.'));}
   return r.status===204?null:r.json();
 }
 useEffect(()=>{let active=true;setLoading(true);setError('');setStudents([]);setLessons([]);setRates([]);setSelected('');setForm(null);setEditingStudent(null);
   (async()=>{const [acc,acs]=await Promise.all([api('/demo-accounts'),api('/academies')]);
     if(!active)return;setAccounts(acc);setAcademies(acs);
     const target=acs.some((a:Academy)=>a.id===academy)?academy:acs[0].id;
     if(target!==academy){setAcademy(target);return;}
     const [data,schedule,tuition]=await Promise.all([api(`/academies/${target}/students`),api(`/academies/${target}/lessons`),canFinance?api(`/academies/${target}/tuition-rates`):Promise.resolve([])]);
     if(active){setStudents(data);setLessons(schedule);setRates(tuition);}
   })().catch(e=>{if(active)setError(e.message)}).finally(()=>{if(active)setLoading(false)});
   return()=>{active=false};
 },[account,academy]);
 useEffect(()=>{
   if(loading)return;
   let active=true,pending=false;
   const seoulDay=()=>new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Seoul',year:'numeric',month:'2-digit',day:'2-digit'}).format(new Date());
   let lastDay=seoulDay();
   async function refreshDate(){
     const today=seoulDay();if(!active||pending||today===lastDay)return;pending=true;
     try{const [data,schedule]=await Promise.all([api(`/academies/${academy}/students`),api(`/academies/${academy}/lessons`)]);
       if(active){setStudents(data);setLessons(schedule);lastDay=today;}
     }catch{if(active)setError('날짜 변경 후 학생 정보를 갱신하지 못했습니다. 다시 접속해 주세요.');}finally{pending=false;}
   }
   const timer=window.setInterval(refreshDate,60000);window.addEventListener('focus',refreshDate);
   return()=>{active=false;window.clearInterval(timer);window.removeEventListener('focus',refreshDate);};
 },[account,academy,loading]);
 const activeTab=!canFinance&&['청구 초안','원비표','운영 서류'].includes(tab)?'시간표':tab;
 const activeStudents=students.filter(s=>s.status==='ACTIVE');
 const listedStudents=(activeTab==='학생 관리'?students.filter(s=>studentStatus==='ALL'||s.status===studentStatus):activeStudents);
 const studentFor=(id:string)=>students.find(s=>s.id===id);
 const selectedStudent=studentFor(lessonStudent);
 const shownLessons=lessons.filter(l=>(!selected||l.studentId===selected)&&(!subjectFilter||l.subject===subjectFilter));
 async function register(e:React.FormEvent<HTMLFormElement>){e.preventDefault();const f=new FormData(e.currentTarget);setBusy(true);setError('');
   try{
     if(form==='student'){
       if(!chosen.length)throw new Error('수강 과목을 한 개 이상 선택하세요.');
       const data=await api(`/academies/${academy}/students`,{method:'POST',body:JSON.stringify({name:f.get('name'),school:f.get('school'),grade:f.get('grade'),studentPhone:f.get('studentPhone'),parentPhone:f.get('parentPhone'),notes:f.get('notes'),courses:chosen.map(subject=>({subject,monthlyFee:Number(f.get('fee-'+subject)),rateId:f.get('rate-'+subject)||null}))})});
       setStudents(s=>[...s,data]);setNotice('학생을 등록했습니다. 수업 시간은 시간표에서 별도로 배정해 주세요.');
     }else{
       const data=await api(`/academies/${academy}/lessons`,{method:'POST',body:JSON.stringify({studentId:f.get('studentId'),subject:f.get('subject'),day:Number(f.get('day')),start:f.get('start'),end:f.get('end')})});
       setLessons(s=>[...s,data]);setNotice('수업을 배정했습니다. 전체·학생별 시간표에 반영됐어요.');
     }
     setForm(null);
   }catch(e){setError((e as Error).message)}finally{setBusy(false)}
 }
 async function removeLesson(l:Lesson){setBusy(true);setError('');try{await api(`/academies/${academy}/lessons/${l.id}`,{method:'DELETE'});setLessons(all=>all.filter(x=>x.id!==l.id));setNotice('수업 배정을 해제했습니다. 학생과 수강 과목은 유지됩니다.');}catch(e){setError((e as Error).message)}finally{setBusy(false)}}
 function openForm(kind:'student'|'lesson'){setChosen([]);setRegistrationGrade('고1');setLessonStudent(activeStudents[0]?.id||'');setError('');setForm(kind);}
 async function saveRate(input:RateInput,id?:string){
   const rate=await api(`/academies/${academy}/tuition-rates${id?'/'+id:''}`,{method:id?'PUT':'POST',body:JSON.stringify(input)});
   setRates(all=>id?all.map(r=>r.id===id?rate:r):[...all,rate]);
   setNotice('원비표를 저장했습니다. 기존 학생의 원비는 유지됩니다.');
 }
 const navs=canFinance?['시간표','학생 관리','메시지','이번 주 소식','학습 자료','청구 초안','원비표','운영 서류']:['시간표','학생 관리','메시지','이번 주 소식','학습 자료'];
 return <div className="shell"><aside><div className="brand"><b>m<span>·</span></b><div>미래학원<small>ACADEMY WORKSPACE</small></div></div><p className="nav-label">학원 운영</p><nav>{navs.map(t=><button className={activeTab===t?'active':''} onClick={()=>setTab(t)} key={t}>{t}</button>)}</nav><div className="aside-bottom"><strong>학생과 일정을 한곳에</strong><p>등록은 먼저,<br/>수업 배정은 준비된 뒤에.</p><span>가상 자료 데모</span></div></aside>
 <main><header><span>워크스페이스 / {activeTab}</span><label>가상 계정 <select aria-label="가상 계정" value={account} onChange={e=>{setForm(null);setStudents([]);setLessons([]);setAccount(e.target.value);setNotice('')}}>{accounts.map(a=><option key={a.id} value={a.id}>{a.name}</option>)}</select></label></header>
 <section className={"content "+(activeTab==='시간표'?'schedule-content':'')}><div className="intro"><div><p className="eyebrow">MIRAE ACADEMY</p><h1>{activeTab}</h1><p>한눈에 확인하고, 간편하게 관리하세요.</p></div><select aria-label="학원 선택" value={academy} disabled={loading} onChange={e=>{setForm(null);setNotice('');setAcademy(e.target.value)}}>{academies.map(a=><option key={a.id} value={a.id}>{a.name}</option>)}</select></div>
 <div className="demo-note">가상 자료만 입력해 주세요. 계정 선택은 실제 로그인이 아니며 서버를 재시작하면 초기화됩니다.</div>
 {error&&!form&&<div role="alert" className="error">{error}</div>}{notice&&<div role="status" className="success">{notice}</div>}
 {activeTab==='청구 초안'&&(<div className={'stats '+(!canFinance?'no-finance':'')}><article><span>등록 학생</span><strong>{loading?'—':activeStudents.length}<small>명</small></strong></article><article><span>운영 과목</span><strong>{loading?'—':new Set(activeStudents.flatMap(s=>s.courses.map(c=>c.subject))).size}<small>개</small></strong></article>{canFinance&&<article><span>월 원비 합계 · 가상 요금</span><strong className="fee">{loading?'—':money(activeStudents.reduce((n,s)=>n+s.courses.reduce((sum,c)=>sum+(c.monthlyFee??0),0),0))}</strong></article>}</div>)}
 <section className="panel"><div className="panel-head"><div><h2>{activeTab==='시간표'?'정규 수업 시간표':activeTab}</h2><p>{activeTab==='메시지'?'개인·단체 안내를 준비하세요.':activeTab==='이번 주 소식'?'보강·결석·신규 문의를 한눈에 확인하세요.':activeTab==='학습 자료'?'과목별 자료를 찾고 PDF를 미리보세요.':activeTab==='운영 서류'?'학원 운영에 필요한 서류를 모아보세요.':activeTab==='시간표'?'월~일 · 09~22시 · 학생별 일정 별도 배정':activeTab==='학생 관리'?'학교·학년과 수강 과목을 먼저 등록하세요.':activeTab==='원비표'?'학년·과목·주간 횟수에 따른 기준 원비를 확인하는 곳입니다.':'학생별로 입력한 과목별 월 원비입니다. 실제 청구는 발송되지 않습니다.'}</p></div><div className="actions">{activeTab==='시간표'&&<button className="primary" disabled={loading||!activeStudents.length} onClick={()=>openForm('lesson')}>＋ 수업 배정</button>}{canFinance&&activeTab==='학생 관리'&&<button className="primary" disabled={loading} onClick={()=>openForm('student')}>＋ 학생 등록</button>}</div></div>
 {activeTab==='메시지'?<MessagesPanel key={account+academy} students={activeStudents}/>:activeTab==='이번 주 소식'?<WeeklyNewsPanel key={account+academy}/>:activeTab==='학습 자료'?<MaterialsPanel key={account+academy} loadTags={()=>api(`/academies/${academy}/materials/sample/tags`)} saveTags={tags=>api(`/academies/${academy}/materials/sample/tags`,{method:"PUT",body:JSON.stringify({tags})})}/>:activeTab==='운영 서류'?<DocumentsPanel key={account+academy} load={()=>api(`/academies/${academy}/documents`)}/>:activeTab==='원비표'?<TuitionPanel key={account+academy} rates={rates} loading={loading} academyName={academies.find(a=>a.id===academy)?.name??""} onSave={saveRate}/>:activeTab==='시간표'?<><div className="toolbar"><StudentPicker key={account+academy} students={activeStudents} value={selected} onChange={setSelected}/><label>과목 <select value={subjectFilter} onChange={e=>setSubjectFilter(e.target.value)}><option value="">전체 과목</option>{subjects.map(s=><option key={s}>{s}</option>)}</select></label></div>
 <div className="grid-scroll timetable-scroll" tabIndex={0} role="region" aria-label="전체 시간표 가로 세로 스크롤"><div className="schedule"><div className="corner">시간</div>{days.map(d=><div className="day" key={d}>{d}요일</div>)}{slots.map((time,index)=><React.Fragment key={time}><div className="time">{time}</div>{days.map((_,i)=>{const list=shownLessons.filter(l=>l.day===i+1&&l.start<(slots[index+1]||'22:00')&&l.end>time);return <div className={'cell '+(list.length?'filled':'')} key={i}>{list.length>0&&<><strong>{[...new Set(list.map(l=>l.subject))].join(' · ')} <em>{new Set(list.map(l=>l.studentId)).size}명</em></strong><div>{list.map(l=><span title={`${l.subject} ${l.start}–${l.end}`} key={l.id}>{studentFor(l.studentId)?.name}<small>{l.subject} {l.start}–{l.end}</small></span>)}</div></>}</div>})}</React.Fragment>)}</div></div><p className="footnote">시간 미배정 학생 {activeStudents.filter(s=>!lessons.some(l=>l.studentId===s.id)).length}명 · 아직 시간이 정해지지 않은 학생은 표에 표시되지 않습니다.</p>
 <details className="lesson-list"><summary>배정 목록 · 시간 변경 시 기존 배정을 해제하고 다시 배정하세요</summary>{shownLessons.map(l=><div key={l.id}><span>{studentFor(l.studentId)?.name} · {l.subject} · {days[l.day-1]} {l.start}–{l.end}</span><button disabled={busy} onClick={()=>removeLesson(l)} aria-label={`${studentFor(l.studentId)?.name} ${l.subject} ${days[l.day-1]} ${l.start} 배정 해제`}>배정 해제</button></div>)}</details></>:<><div className="toolbar">{activeTab==='학생 관리'&&<select aria-label="학생 상태" value={studentStatus} onChange={e=>setStudentStatus(e.target.value)}><option value="ACTIVE">재원생</option><option value="GRADUATED">졸업생</option><option value="ALL">전체</option></select>}<input placeholder="학생 이름 검색" aria-label="학생 이름 검색" value={query} onChange={e=>setQuery(e.target.value)}/><span className="muted">학생 등록과 수업 배정을 따로 관리합니다.</span></div><div className="table-scroll"><table><thead><tr><th>학생</th><th>학교·학년</th><th>수강 과목</th><th>수업 일정</th>{activeTab==='학생 관리'&&<><th>연락처</th><th>비고</th>{canFinance&&<th>관리</th>}</>}{activeTab==='청구 초안'&&<th>과목별 월 원비</th>}</tr></thead><tbody>{listedStudents.filter(s=>s.name.includes(query)).map(s=><tr key={s.id}><td><b>{s.name}</b></td><td>{studentLabel(s)}{s.schoolPending&&<small className="school-pending">학교 입력 대기</small>}{s.status==='GRADUATED'&&<small className="school-pending">졸업생</small>}</td><td>{s.courses.map(c=><span className="pill" key={c.subject}>{c.subject} </span>)}</td><td>{lessons.filter(l=>l.studentId===s.id).map(l=><div key={l.id}>{l.subject} {days[l.day-1]} {l.start}–{l.end}</div>)}{!lessons.some(l=>l.studentId===s.id)&&<span className="muted">미배정</span>}</td>{activeTab==='학생 관리'&&<><td><div>학생: {s.studentPhone||'미등록'}</div><div>학부모: {s.parentPhone||'미등록'}</div></td><td className="notes-cell">{s.notes||'—'}</td>{canFinance&&<td><button onClick={()=>setEditingStudent(s)}>정보 수정</button></td>}</>}{activeTab==='청구 초안'&&<td>{s.courses.map(c=><div key={c.subject}>{c.subject} {money(c.monthlyFee??0)}</div>)}<b>합계 {money(s.courses.reduce((n,c)=>n+(c.monthlyFee??0),0))}</b></td>}</tr>)}</tbody></table>{!loading&&!listedStudents.filter(s=>s.name.includes(query)).length&&<p className="empty">표시할 학생이 없습니다.</p>}</div></>}
 </section><p className="footnote">모두 가상 자료입니다. 담당 선생님·교실별 열 구성은 후속 화면에서 확장합니다.</p></section></main>
 {editingStudent&&<StudentContactDialog key={editingStudent.id+account+academy} student={editingStudent} onClose={()=>setEditingStudent(null)} onSave={async input=>{const updated=await api(`/academies/${academy}/students/${editingStudent.id}/contact`,{method:"PUT",body:JSON.stringify(input)});setStudents(all=>all.map(s=>s.id===updated.id?updated:s));setNotice("학생 연락처와 비고를 저장했습니다.");}}/>}
 {form&&<div className="overlay"><form role="dialog" aria-modal="true" aria-label={form==='student'?'학생 등록':'수업 배정'} className="dialog" onSubmit={register}><h2>{form==='student'?'학생 등록':'수업 배정'}</h2>{form==='student'?<><p>시간은 담당 선생님이 나중에 배정합니다.</p><label>학생 이름<input name="name" required maxLength={30} placeholder="가상학생 9"/></label><div className="two"><label>학교명<input name="school" required maxLength={30} placeholder="가상고"/></label><label>학년<select name="grade" value={registrationGrade} onChange={e=>setRegistrationGrade(e.target.value)}>{grades.map(g=><option key={g}>{g}</option>)}</select></label></div><ContactInputs/><fieldset><legend>수강 과목 · 복수 선택</legend>{subjects.map(s=><label className="check" key={s}><input type="checkbox" checked={chosen.includes(s)} onChange={e=>setChosen(all=>e.target.checked?[...all,s]:all.filter(x=>x!==s))}/>{s}</label>)}</fieldset>{chosen.map(s=><CourseFeeFields key={registrationGrade+s} subject={s} grade={registrationGrade} rates={rates}/>)}</>:<><p>수강 중인 과목에 주간 반복 일정을 배정합니다.</p><label>학생<select name="studentId" value={lessonStudent} onChange={e=>setLessonStudent(e.target.value)}>{activeStudents.map(s=><option value={s.id} key={s.id}>{s.name} · {studentLabel(s)}</option>)}</select></label><label>과목<select name="subject" key={lessonStudent}>{selectedStudent?.courses.map(c=><option key={c.subject}>{c.subject}</option>)}</select></label><label>요일<select name="day">{days.map((d,i)=><option key={d} value={i+1}>{d}요일</option>)}</select></label><div className="two"><label>시작<input name="start" type="time" min="09:00" max="21:59" defaultValue="14:30" required/></label><label>종료<input name="end" type="time" min="09:01" max="22:00" defaultValue="18:00" required/></label></div></>}{error&&<p role="alert" className="error">{error}</p>}<footer><button type="button" disabled={busy} onClick={()=>{setForm(null);setError('')}}>취소</button><button className="primary" disabled={busy}>{busy?'저장 중…':form==='student'?'학생 등록':'수업 배정'}</button></footer></form></div>}</div>
}
createRoot(document.getElementById('root')!).render(<App/>);
