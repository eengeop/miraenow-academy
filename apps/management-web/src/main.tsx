import React, {useEffect, useState} from 'react';
import {createRoot} from 'react-dom/client';
import './styles.css';
import './theme.css';
import {SettingsDialog} from './SettingsDialog';
import {StaffLogin} from './StaffLogin';
import type {StaffSession} from './StaffLogin';
import {useTheme} from './useTheme';
import {PersonalNavigation} from './PersonalNavigation';
import {studentLabel} from './studentLabel';
import {LessonAssignmentFields} from './Timetable';
import type {BlockAction} from './LessonBlockDialog';
import {LessonEditDialog} from './LessonEditDialog';
import {TimetableHistory} from './TimetableHistory';
import type {TimetableMonths} from './TimetableHistory';
import type {ScheduledLesson,ScheduleStudent} from './Timetable';
import type {WeeklyDay} from './timetableStyle';
import {MyStudentsPanel} from './MyStudentsPanel';
import {WeeklyNewsPanel} from './WeeklyNewsPanel';
import {MessagesWorkspace} from './MessagesWorkspace';
import {LibraryPanel} from './LibraryPanel';
import {StudentCoursesDialog,StudentWithdrawalDialog} from './StudentEnrollmentDialogs';
import {ContactInputs,StudentContactDialog} from './StudentContactDialog';
import {CourseFeeFields} from './CourseFeeFields';
import {TuitionPanel} from './TuitionPanel';
import {ColumnFilter} from './ColumnFilter';
import {matchesStudent} from './studentMatching';
import type {TuitionRate,RateInput} from './tuition';
type Course=ScheduleStudent['courses'][number]&{monthlyFee?:number};
type Student={id:string;academyId:string;name:string;school:string;grade:string;courses:Course[];studentPhone:string;parentPhone:string;fatherPhone:string;motherPhone:string;notes:string;status:string;schoolPending:boolean};
type Lesson=ScheduledLesson;
type Account={id:string;name:string;role:string;academyId:string|null};
type Academy={id:string;name:string};
const days=['월','화','수','목','금','토','일'],subjects=['국어','영어','수학','과학'];
const grades=['초1','초2','초3','초4','초5','초6','중1','중2','중3','고1','고2','고3'];
const money=(n:number)=>n.toLocaleString('ko-KR')+'원';
function App({session}:{session:StaffSession|null}){
 const [account,setAccount]=useState(session?.profile.id||'owner'),[accounts,setAccounts]=useState<Account[]>([]);
 const [settingsOpen,setSettingsOpen]=useState(false);
 useEffect(()=>{if(!session||!new URLSearchParams(location.search).has("slack"))return;const timer=setTimeout(()=>setSettingsOpen(true),0);return()=>clearTimeout(timer);},[session]);
 const theme=useTheme(account);
 const [academy,setAcademy]=useState('a'),[academies,setAcademies]=useState<Academy[]>([]);
 const [studentStatus,setStudentStatus]=useState('ACTIVE');
 const [filterGrades,setFilterGrades]=useState<string[]|null>(null),[filterSubjects,setFilterSubjects]=useState<string[]|null>(null);
 const [months,setMonths]=useState<TimetableMonths|null>(null),[editingLesson,setEditingLesson]=useState<Lesson|null>(null);
 const [editingScope,setEditingScope]=useState(''),[timetableRevision,setTimetableRevision]=useState(0);
 const [editingStudent,setEditingStudent]=useState<Student|null>(null),[courseStudent,setCourseStudent]=useState<Student|null>(null),[withdrawalStudent,setWithdrawalStudent]=useState<Student|null>(null);
 const [registrationGrade,setRegistrationGrade]=useState('고1');
 const [rates,setRates]=useState<TuitionRate[]>([]);
 const [students,setStudents]=useState<Student[]>([]),[lessons,setLessons]=useState<Lesson[]>([]),[tab,setTab]=useState('시간표');
 const [week,setWeek]=useState<WeeklyDay[]>([]);
 const [sectors,setSectors]=useState<string[]>([]),[query,setQuery]=useState('');
 const [form,setForm]=useState<'student'|'lesson'|null>(null),[chosen,setChosen]=useState<string[]>([]),[lessonStudent,setLessonStudent]=useState('');
 const [error,setError]=useState(''),[busy,setBusy]=useState(false),[loading,setLoading]=useState(true),[notice,setNotice]=useState('');
 const canFinance=session?session.profile.role!=='TEACHER':account==='owner'||account==='manager-a';
 async function api(path:string,init:RequestInit={}){
   const authHeaders=session?await session.headers():{'X-Demo-Account':account};
   const r=await fetch('/api'+path,{...init,headers:{...Object.fromEntries(new Headers(init.headers)),...authHeaders,'Content-Type':'application/json'}});
   if(session&&(r.status===401||r.status===403))window.dispatchEvent(new Event('staff-access-changed'));
   if(!r.ok){const data=await r.json().catch(()=>({}));throw Object.assign(new Error(data.message||(r.status===403?'이 작업을 수행할 권한이 없습니다.':'요청을 완료하지 못했습니다. 서버와 입력값을 확인해 주세요.')),{code:data.code});}
   return r.status===204?null:r.json();
 }
 useEffect(()=>{let active=true;setLoading(true);setError('');setStudents([]);setLessons([]);setRates([]);setSectors([]);setWeek([]);setMonths(null);setSettingsOpen(false);setFilterGrades(null);setFilterSubjects(null);setEditingScope('');setForm(null);setEditingStudent(null);setCourseStudent(null);setWithdrawalStudent(null);setEditingLesson(null);
   (async()=>{const [acc,acs]=await Promise.all([api('/demo-accounts'),api('/academies')]);
     if(!active)return;setAccounts(acc);setAcademies(acs);
     const target=acs.some((a:Academy)=>a.id===academy)?academy:acs[0].id;
     if(target!==academy){setAcademy(target);return;}
     const [data,schedule,tuition,config,history]=await Promise.all([api(`/academies/${target}/students`),api(`/academies/${target}/lessons`),canFinance?api(`/academies/${target}/tuition-rates`):Promise.resolve([]),api(`/academies/${target}/timetable-config`),api(`/academies/${target}/timetables`)]);
     if(active){setStudents(data);setLessons(schedule);setRates(tuition);setSectors(config.sectors);setWeek(config.week);setMonths(history);}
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
     try{const [data,schedule,history]=await Promise.all([api(`/academies/${academy}/students`),api(`/academies/${academy}/lessons`),api(`/academies/${academy}/timetables`)]);
       if(active){setStudents(data);setLessons(schedule);setMonths(history);lastDay=today;}
     }catch{if(active)setError('날짜 변경 후 학생 정보를 갱신하지 못했습니다. 다시 접속해 주세요.');}finally{pending=false;}
   }
   const timer=window.setInterval(refreshDate,60000);window.addEventListener('focus',refreshDate);
   return()=>{active=false;window.clearInterval(timer);window.removeEventListener('focus',refreshDate);};
 },[account,academy,loading]);
 const activeTab=!canFinance&&['청구 초안','원비표','운영 서류'].includes(tab)?'시간표':tab;
 const activeStudents=students.filter(s=>s.status==='ACTIVE');
 const listedStudents=(activeTab==='학생 관리'?students.filter(s=>(studentStatus==='ALL'||s.status===studentStatus)&&(filterGrades===null||filterGrades.includes(studentLabel(s)))):activeStudents);
 async function register(e:React.FormEvent<HTMLFormElement>){e.preventDefault();const f=new FormData(e.currentTarget);setBusy(true);setError('');
   try{
     if(form==='student'){
       if(!chosen.length)throw new Error('수강 과목을 한 개 이상 선택하세요.');
       const data=await api(`/academies/${academy}/students`,{method:'POST',body:JSON.stringify({name:f.get('name'),school:f.get('school'),grade:f.get('grade'),studentPhone:f.get('studentPhone'),parentPhone:f.get('parentPhone'),fatherPhone:f.get('fatherPhone'),motherPhone:f.get('motherPhone'),notes:f.get('notes'),courses:chosen.map(subject=>({subject,monthlyFee:Number(f.get('fee-'+subject)),rateId:f.get('rate-'+subject)||null}))})});
       setStudents(s=>[...s,data]);setNotice('학생을 등록했습니다. 수업 시간은 시간표에서 별도로 배정해 주세요.');
     }else{
       const lessonDays=f.getAll('lessonDays').map(Number);
       if(!lessonDays.length)throw new Error('수업 요일을 한 개 이상 선택하세요.');
       const studentIds=f.get('assignmentMode')==='group'?f.getAll('studentIds').map(String):[String(f.get('studentId')||'')];
       if(!studentIds.length||!studentIds[0])throw new Error('배정할 학생을 선택하세요.');
       const prefix=editingScope?`/timetables/plans/${editingScope}`:'';
       const data=await api(`/academies/${academy}${prefix}/lessons/group`,{method:'POST',body:JSON.stringify({studentIds,times:lessonDays.map(day=>({studentId:studentIds[0],subject:f.get('subject'),day,start:f.get('start-'+day),end:f.get('end-'+day),sector:f.get('sector'),facilitator:f.get('facilitator'),color:f.get('color')||null}))})});
       if(editingScope)setTimetableRevision(value=>value+1);else setLessons(s=>[...s,...data]);setNotice(`${studentIds.length}명 · ${data.length}건의 수업을 ${editingScope||'현재 시간표'}에 배정했습니다.`);
     }
     setForm(null);
   }catch(e){
     if(form==='student'&&(e as Error&{code?:string}).code==='TUITION_RATE_CHANGED'){
       try{setRates(await api(`/academies/${academy}/tuition-rates`));setError('최신 원비표로 갱신했습니다. 입력한 학생 정보와 금액은 유지했습니다. 수강 구분과 금액을 확인한 뒤 학생 등록을 다시 눌러 주세요.');}
       catch{setError('원비표를 갱신하지 못했습니다. 서버 연결을 확인한 뒤 다시 시도해 주세요. 입력 내용은 유지됩니다.');}
     }else setError((e as Error).message);
   }finally{setBusy(false)}
 }
 async function removeLesson(l:Lesson){await api(`/academies/${academy}${editingScope?"/timetables/plans/"+editingScope:""}/lessons/${l.id}`,{method:'DELETE'});if(editingScope)setTimetableRevision(value=>value+1);else setLessons(all=>all.filter(x=>x.id!==l.id));setNotice('수업 배정을 해제했습니다.');}
 async function editLesson(l:Lesson,day:number,start:string,end:string){const updated=await api(`/academies/${academy}${editingScope?"/timetables/plans/"+editingScope:""}/lessons/${l.id}`,{method:'PUT',body:JSON.stringify({...l,day,start,end})});if(editingScope)setTimetableRevision(value=>value+1);else setLessons(all=>all.map(item=>item.id===l.id?updated:item));setNotice('수업의 요일과 시간을 수정했습니다.');}

 function openForm(kind:'student'|'lesson',scope=''){setEditingScope(scope);setChosen([]);setRegistrationGrade('고1');setLessonStudent(activeStudents[0]?.id||'');setError('');setForm(kind);}
 async function saveRate(input:RateInput,id?:string){
   const rate=await api(`/academies/${academy}/tuition-rates${id?'/'+id:''}`,{method:id?'PUT':'POST',body:JSON.stringify(input)});
   setRates(all=>id?all.map(r=>r.id===id?rate:r):[...all,rate]);
   setNotice('원비표를 저장했습니다. 기존 학생의 원비는 유지됩니다.');
 }
 async function changeLessonBlock(block:Lesson[],scope:string,action:BlockAction,color?:string){
   const prefix=scope?`/timetables/plans/${scope}`:'';
   const updated=await api(`/academies/${academy}${prefix}/lessons/block/${action}`,{method:'POST',body:JSON.stringify({lessons:block,color:action==='color'?(color||null):null})});
   if(scope)setTimetableRevision(value=>value+1);else{const ids=new Set(block.map(lesson=>lesson.id));setLessons(all=>action==='remove'?all.filter(lesson=>!ids.has(lesson.id)):all.map(lesson=>updated.find((value:Lesson)=>value.id===lesson.id)||lesson));}
   setNotice(action==='color'?`${block.length}명 수업의 색상을 변경했습니다.`:`선택한 수업의 ${block.length}명 전체 배정을 해제했습니다. 학생 정보와 다른 수업은 유지됩니다.`);
 }
 async function refreshRates(){setRates(await api(`/academies/${academy}/tuition-rates`));}
 async function enrollmentSaved(updated:Student,message:string){
   setStudents(all=>all.map(student=>student.id===updated.id?updated:student));
   setLessons(all=>all.filter(lesson=>lesson.studentId!==updated.id||(updated.status==='ACTIVE'&&updated.courses.some(course=>course.subject===lesson.subject))));
   setTimetableRevision(value=>value+1);setNotice(message);
   try{setMonths(await api(`/academies/${academy}/timetables`));}catch{setError('학생 변경은 저장됐지만 시간표 목록을 다시 불러오지 못했습니다. 잠시 후 새로고침해 주세요.');}
 }
 const navs=canFinance?['시간표','학생 관리','내 학생 관리','메시지','이번 주 소식','학습 자료','청구 초안','원비표','운영 서류']:['시간표','학생 관리','내 학생 관리','메시지','이번 주 소식','학습 자료'];
 return <div className="shell"><aside><div className="brand"><b>m<span>·</span></b><div>미래학원<small>ACADEMY WORKSPACE</small></div></div><PersonalNavigation key={account} account={account} items={navs} active={activeTab} onSelect={setTab}/><div className="aside-settings"><button className="settings-launch" aria-label="설정 열기" onClick={()=>setSettingsOpen(true)}><span aria-hidden="true">⚙</span> 설정</button><small>가상 자료 데모</small></div></aside>
 <main><header><span>워크스페이스 / {activeTab}</span><>{session?<div className="staff-account"><span>{session.profile.name}</span> <button onClick={()=>session.logout()}>로그아웃</button></div>:<label>가상 계정 <select aria-label="가상 계정" value={account} onChange={e=>{setForm(null);setStudents([]);setLessons([]);setAccount(e.target.value);setNotice('')}}>{accounts.map(a=><option key={a.id} value={a.id}>{a.name}</option>)}</select></label>}</></header>
 <section className={"content "+(activeTab==='시간표'?'schedule-content':'')}><div className="intro"><div><p className="eyebrow">MIRAE ACADEMY</p><h1>{activeTab}</h1><p>한눈에 확인하고, 간편하게 관리하세요.</p></div><select aria-label="학원 선택" value={academy} disabled={loading} onChange={e=>{setForm(null);setNotice('');setAcademy(e.target.value)}}>{academies.map(a=><option key={a.id} value={a.id}>{a.name}</option>)}</select></div>
 <div className="demo-note">{session?'가상 자료만 사용하는 데모입니다. 로그인한 직원의 역할과 소속 학원에 따라 접근할 수 있습니다.':'가상 자료만 입력해 주세요. 계정 선택은 실제 로그인이 아닙니다. 학생·시간표·원비표·교사 메모·시험 내역은 저장됩니다.'}</div>
 {error&&!form&&<div role="alert" className="error">{error}</div>}{notice&&<div role="status" className="success">{notice}</div>}
 {activeTab==='청구 초안'&&(<div className={'stats '+(!canFinance?'no-finance':'')}><article><span>등록 학생</span><strong>{loading?'—':activeStudents.length}<small>명</small></strong></article><article><span>운영 과목</span><strong>{loading?'—':new Set(activeStudents.flatMap(s=>s.courses.map(c=>c.subject))).size}<small>개</small></strong></article>{canFinance&&<article><span>월 원비 합계 · 가상 요금</span><strong className="fee">{loading?'—':money(activeStudents.reduce((n,s)=>n+s.courses.reduce((sum,c)=>sum+(c.monthlyFee??0),0),0))}</strong></article>}</div>)}
 <section className="panel"><div className="panel-head"><div><h2>{activeTab==='시간표'?'시간표 관리':activeTab}</h2><p>{activeTab==='메시지'?'개인·단체 안내를 준비하세요.':activeTab==='이번 주 소식'?'보강·결석·신규 문의를 한눈에 확인하세요.':activeTab==='학습 자료'?'과목별 자료를 찾고 PDF를 미리보세요.':activeTab==='운영 서류'?'학원 운영에 필요한 서류를 모아보세요.':activeTab==='시간표'?'월~일 · 09~22:30 · 학생별 일정 별도 배정':activeTab==='내 학생 관리'?'담당 학생의 현황과 나만의 진도·특이사항을 관리하세요.':activeTab==='학생 관리'?'학교·학년과 수강 과목을 먼저 등록하세요.':activeTab==='원비표'?'학년·과목·주간 횟수에 따른 기준 원비를 확인하는 곳입니다.':'학생별로 입력한 과목별 월 원비입니다. 실제 청구는 발송되지 않습니다.'}</p></div><div className="actions">{canFinance&&activeTab==='학생 관리'&&<button className="primary" disabled={loading} onClick={()=>openForm('student')}>＋ 학생 등록</button>}</div></div>
 {activeTab==='내 학생 관리'?<MyStudentsPanel key={account+academy} revision={students} request={(path,init)=>api(`/academies/${academy}/my-students${path}`,init)}/>:activeTab==='메시지'?<MessagesWorkspace key={account+academy} students={activeStudents} request={(path,init)=>api(`/academies/${academy}/messages${path}`,init)}/>:activeTab==='이번 주 소식'?<WeeklyNewsPanel key={account+academy} request={(path,init)=>api(`/academies/${academy}/weekly-news${path}`,init)}/>:activeTab==='학습 자료'?<LibraryPanel key={'materials'+account+academy} kind="materials" request={(path,init)=>api(`/academies/${academy}/library/materials${path}`,init)} onTags={tags=>api(`/academies/${academy}/materials/sample/tags`,{method:'PUT',body:JSON.stringify({tags})})}/>:activeTab==='운영 서류'?<LibraryPanel key={'documents'+account+academy} kind="documents" request={(path,init)=>api(`/academies/${academy}/library/documents${path}`,init)}/>:activeTab==='원비표'?<TuitionPanel key={account+academy} rates={rates} loading={loading} academyName={academies.find(a=>a.id===academy)?.name??""} onSave={saveRate}/>:activeTab==='시간표'?<TimetableHistory key={account+academy} months={months} students={activeStudents} lessons={lessons} sectors={sectors} week={week} loading={loading} revision={timetableRevision} onBlockChange={changeLessonBlock} canCreate={canFinance} onLoad={(month,plan)=>api(`/academies/${academy}/timetables/${plan?'plans/':''}${month}`)} onCreate={async (month,copyCurrent)=>{await api(`/academies/${academy}/timetables/plans`,{method:'POST',body:JSON.stringify({month,copyCurrent})});setMonths(await api(`/academies/${academy}/timetables`));}} onEdit={(lesson,scope)=>{setEditingScope(scope);setEditingLesson(lesson);}} onAdd={scope=>openForm('lesson',scope)}/>:<><div className="toolbar">{activeTab==='학생 관리'&&<select aria-label="학생 상태" value={studentStatus} onChange={e=>setStudentStatus(e.target.value)}><option value="ACTIVE">재원생</option><option value="WITHDRAWN">퇴원생</option><option value="ALL">전체</option></select>}<input placeholder="학생 이름 검색" aria-label="학생 이름 검색" value={query} onChange={e=>setQuery(e.target.value)}/><span className="muted">학생 등록과 수업 배정을 따로 관리합니다.</span></div><div className="table-scroll"><table><thead><tr><th>학생</th><th>학교·학년{activeTab==='학생 관리'&&<ColumnFilter label="학교·학년" options={[...new Set(students.map(studentLabel))].sort((a,b)=>a.localeCompare(b,'ko'))} value={filterGrades} onChange={setFilterGrades}/>}</th><th>수강 과목{activeTab==='학생 관리'&&<ColumnFilter label="과목" options={subjects.filter(subject=>students.some(student=>student.courses.some(course=>course.subject===subject)))} value={filterSubjects} onChange={setFilterSubjects}/>}</th><th>수업 일정</th>{activeTab==='학생 관리'&&<><th>연락처</th><th>비고</th>{canFinance&&<th>관리</th>}</>}{activeTab==='청구 초안'&&<th>과목별 월 원비</th>}</tr></thead><tbody>{listedStudents.filter(s=>matchesStudent(s,query,null,activeTab==='학생 관리'?filterSubjects:null)).map(s=><tr key={s.id}><td><b>{s.name}</b></td><td>{studentLabel(s)}{s.schoolPending&&<small className="school-pending">학교 입력 대기</small>}{s.status==='WITHDRAWN'&&<small className="school-pending">퇴원생</small>}</td><td>{s.courses.map(c=><span className="pill" key={c.subject}>{c.subject} </span>)}</td><td>{lessons.filter(l=>l.studentId===s.id).map(l=><div key={l.id}>{l.subject} {days[l.day-1]} {l.start}–{l.end}</div>)}{!lessons.some(l=>l.studentId===s.id)&&<span className="muted">미배정</span>}</td>{activeTab==='학생 관리'&&<><td><div>학생: {s.studentPhone||'미등록'}</div><div>부: {s.fatherPhone||'미등록'}</div><div>모: {s.motherPhone||'미등록'}</div>{s.parentPhone&&<div>기존 학부모: {s.parentPhone}</div>}</td><td className="notes-cell">{s.notes||'—'}</td>{canFinance&&<td><div className="student-manage-actions"><button onClick={()=>setEditingStudent(s)}>정보 수정</button>{s.status==='ACTIVE'&&<><button onClick={async()=>{try{await refreshRates();setCourseStudent(s);}catch(error){setError((error as Error).message);}}}>수강 과목 변경</button><button className="danger-button" onClick={()=>setWithdrawalStudent(s)}>퇴원 처리</button></>}</div></td>}</>}{activeTab==='청구 초안'&&<td>{s.courses.map(c=><div key={c.subject}>{c.subject} {money(c.monthlyFee??0)}</div>)}<b>합계 {money(s.courses.reduce((n,c)=>n+(c.monthlyFee??0),0))}</b></td>}</tr>)}</tbody></table>{!loading&&!listedStudents.filter(s=>matchesStudent(s,query,null,activeTab==='학생 관리'?filterSubjects:null)).length&&<p className="empty">표시할 학생이 없습니다.</p>}</div></>}
 </section><p className="footnote">모두 가상 자료입니다. 기본 담당자는 학년·과목을 기준으로 제안하며 수업 진행자는 배정할 때 수정할 수 있습니다.</p></section></main>
 {settingsOpen&&<SettingsDialog slackRequest={session?(path,init)=>api(`/slack/account${path}`,init):undefined} account={accounts.find(item=>item.id===account)?.name||'가상 계정'} academy={academies.find(item=>item.id===academy)?.name||'학원 선택 중'} changePassword={session?.changePassword} preference={theme.preference} onThemeChange={theme.choose} status={theme.status} onClose={()=>setSettingsOpen(false)}/>}
 {editingLesson&&<LessonEditDialog key={editingLesson.id} lesson={editingLesson} scope={editingScope} name={students.find(student=>student.id===editingLesson.studentId)?.name||'학생'} onClose={()=>setEditingLesson(null)} onSave={(day,start,end)=>editLesson(editingLesson,day,start,end)} onDelete={()=>removeLesson(editingLesson)}/>}
 {editingStudent&&<StudentContactDialog key={editingStudent.id+account+academy} student={editingStudent} onClose={()=>setEditingStudent(null)} onSave={async input=>{const updated=await api(`/academies/${academy}/students/${editingStudent.id}/contact`,{method:"PUT",body:JSON.stringify(input)});setStudents(all=>all.map(s=>s.id===updated.id?updated:s));setNotice("학생 연락처와 비고를 저장했습니다.");}}/>}
 {courseStudent&&<StudentCoursesDialog key={courseStudent.id+account+academy} student={courseStudent} rates={rates} onRefreshRates={refreshRates} onClose={()=>setCourseStudent(null)} onSave={async courses=>{const updated=await api(`/academies/${academy}/students/${courseStudent.id}/courses`,{method:'PUT',body:JSON.stringify({courses})});await enrollmentSaved(updated,'수강 과목과 원비를 저장했습니다. 종료 과목의 시간표 배정은 해제했습니다.');}}/>}
 {withdrawalStudent&&<StudentWithdrawalDialog name={withdrawalStudent.name} onClose={()=>setWithdrawalStudent(null)} onWithdraw={async()=>{const updated=await api(`/academies/${academy}/students/${withdrawalStudent.id}/withdraw`,{method:'POST'});await enrollmentSaved(updated,'퇴원 처리했습니다. 퇴원생 목록에서 확인할 수 있습니다.');}}/>}
 {form&&<div className="overlay"><form role="dialog" aria-modal="true" aria-label={form==='student'?'학생 등록':'수업 배정'} className="dialog" onSubmit={register}><h2>{form==='student'?'학생 등록':'수업 배정'}</h2>{form==='student'?<><p>시간은 담당 선생님이 나중에 배정합니다.</p><label>학생 이름<input name="name" required maxLength={30} placeholder="가상학생 9"/></label><div className="two"><label>학교명<input name="school" required maxLength={30} placeholder="가상고"/></label><label>학년<select name="grade" value={registrationGrade} onChange={e=>setRegistrationGrade(e.target.value)}>{grades.map(g=><option key={g}>{g}</option>)}</select></label></div><ContactInputs/><fieldset><legend>수강 과목 · 복수 선택</legend>{subjects.map(s=><label className="check" key={s}><input type="checkbox" checked={chosen.includes(s)} onChange={e=>setChosen(all=>e.target.checked?[...all,s]:all.filter(x=>x!==s))}/>{s}</label>)}</fieldset>{chosen.map(s=><CourseFeeFields key={registrationGrade+s} subject={s} grade={registrationGrade} rates={rates}/>)}</>:<><p className="archive-note">대상: {editingScope||months?.name||'현재 시간표'}{editingScope?' · 계획':''}</p><LessonAssignmentFields students={activeStudents} studentId={lessonStudent} onStudentChange={setLessonStudent}/></>}{error&&<p role="alert" className="error">{error}</p>}<footer><button type="button" disabled={busy} onClick={()=>{setForm(null);setError('')}}>취소</button><button className="primary" disabled={busy}>{busy?'저장 중…':form==='student'?'학생 등록':'수업 배정'}</button></footer></form></div>}</div>
}
createRoot(document.getElementById('root')!).render(<StaffLogin>{session=><App key={session?`${session.profile.id}:${session.profile.role}:${session.profile.academyId}`:"demo"} session={session}/>}</StaffLogin>);
