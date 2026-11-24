import {useEffect, useRef, useState} from 'react';
import {StudentPicker} from './StudentPicker';
import {studentLabel} from './studentLabel';

export type ScheduledLesson = {id:string;studentId:string;subject:string;day:number;start:string;end:string;sector:string;primaryTeacher:string;facilitator:string};
export type ScheduleStudent = {id:string;name:string;school:string;grade:string;courses:{subject:string;primaryTeacher:string;defaultSector:string;sectors:string[]}[]};
const days=['월','화','수','목','금','토','일'];
const minutes=(time:string)=>Number(time.slice(0,2))*60+Number(time.slice(3));
const rowHeight=42, scale=rowHeight/30;
const slots=Array.from({length:26},(_,i)=>`${String(9+Math.floor(i/2)).padStart(2,'0')}:${i%2?'30':'00'}`);
const today=()=>['Mon','Tue','Wed','Thu','Fri','Sat','Sun'].indexOf(new Intl.DateTimeFormat('en-US',{weekday:'short',timeZone:'Asia/Seoul'}).format(new Date()))+1;
type Group={lessons:ScheduledLesson[];start:string;end:string;column:number};

// Group only for display. Every student's exact attendance interval remains an independent record.
function groupLessons(lessons:ScheduledLesson[]):{groups:Group[];columns:number} {
  const buckets=new Map<string,ScheduledLesson[]>();
  for(const lesson of lessons){
    const key=JSON.stringify([lesson.day,lesson.sector,lesson.subject,lesson.primaryTeacher,lesson.facilitator]);
    buckets.set(key,[...(buckets.get(key)||[]),lesson]);
  }
  const groups:Group[]=[];
  for(const bucket of buckets.values()){
    let current:Group|undefined;
    for(const lesson of bucket.sort((a,b)=>a.start.localeCompare(b.start))){
      if(!current||lesson.start>=current.end){current={lessons:[lesson],start:lesson.start,end:lesson.end,column:0};groups.push(current);}
      else{current.lessons.push(lesson);if(lesson.end>current.end)current.end=lesson.end;}
    }
  }
  const ends:string[]=[];
  for(const group of groups.sort((a,b)=>a.start.localeCompare(b.start))){
    let column=ends.findIndex(end=>end<=group.start);
    if(column<0)column=ends.length;
    ends[column]=group.end;group.column=column;
  }
  return {groups,columns:Math.max(1,ends.length)};
}

export function Timetable({students,lessons,sectors,busy,loading,onRemove,onAdd}:{
  students:ScheduleStudent[];lessons:ScheduledLesson[];sectors:string[];busy:boolean;loading:boolean;
  onRemove:(lesson:ScheduledLesson)=>Promise<void>;onAdd:()=>void;
}){
  const [view,setView]=useState('day'),[day,setDay]=useState(today),[student,setStudent]=useState('');
  const [subject,setSubject]=useState(''),[sector,setSector]=useState(''),[full,setFull]=useState(false);
  const [detailIds,setDetailIds]=useState<string[]>([]);
  const closeButton=useRef<HTMLButtonElement>(null);
  const opener=useRef<HTMLButtonElement|null>(null);
  const detail=lessons.filter(l=>detailIds.includes(l.id));
  const opened=detail.length>0;
  useEffect(()=>{
    if(!full&&!opened)return;
    const previous=document.body.style.overflow;document.body.style.overflow='hidden';
    const escape=(e:KeyboardEvent)=>{if(e.key==='Escape'){if(opened)setDetailIds([]);else setFull(false);}};
    document.addEventListener('keydown',escape);
    return()=>{document.body.style.overflow=previous;document.removeEventListener('keydown',escape);};
  },[full,opened]);
  useEffect(()=>{
    if(!opened)return;
    closeButton.current?.focus();
    return()=>opener.current?.focus();
  },[opened]);
  const visible=lessons.filter(l=>(!student||l.studentId===student)&&(!subject||l.subject===subject)&&(!sector||l.sector===sector));
  const labels=view==='day'?sectors:days.map(d=>d+'요일');
  const studentName=(id:string)=>students.find(s=>s.id===id)?.name||'학생';
  return <div className={'timetable-workspace'+(full?' is-fullscreen':'')}>
    <div className="timetable-controls">
      <div className="view-switch" aria-label="시간표 보기 방식">{[['day','일간'],['week','주간']].map(([value,label])=><button key={value} aria-pressed={view===value} className={view===value?'chosen-view':''} onClick={()=>setView(value)}>{label}</button>)}</div>
      <StudentPicker students={students} value={student} onChange={setStudent}/>
      <label>과목<select aria-label="시간표 과목" value={subject} onChange={e=>{setSubject(e.target.value);setSector('');}}><option value="">전체 과목</option>{['국어','영어','수학','과학'].map(s=><option key={s}>{s}</option>)}</select></label>
      <label>섹터<select aria-label="시간표 섹터" value={sector} onChange={e=>setSector(e.target.value)}><option value="">전체 섹터</option>{sectors.map(s=><option key={s}>{s}</option>)}</select></label>
      <button aria-pressed={full} onClick={()=>setFull(!full)}>{full?'전체 화면 닫기':'전체 화면'}</button>
      {full&&<button className="primary" disabled={loading||!students.length} onClick={onAdd}>＋ 수업 배정</button>}
    </div>
    <div className="timetable-daybar">{view==='day'?<div className="weekday-buttons" aria-label="요일 선택">{days.map((d,i)=><button key={d} aria-pressed={day===i+1} className={day===i+1?'chosen-view':''} onClick={()=>setDay(i+1)}>{d}<span>요일</span></button>)}<button onClick={()=>setDay(today())}>오늘</button></div>:<strong>월요일부터 일요일까지</strong>}<span className="muted">수업을 누르면 학생별 시간을 확인할 수 있어요.</span></div>
    <div className="sector-scroll" role="region" aria-label="시간표 가로 세로 스크롤" tabIndex={0}>
      <div className="sector-grid" style={{gridTemplateColumns:`64px repeat(${Math.max(1,labels.length)}, minmax(156px, 1fr))`}}>
        <div className="sector-corner">시간</div>{labels.map(label=><div className="sector-heading" key={label}>{label}</div>)}
        <div className="sector-times">{slots.map(time=><div key={time} style={{height:rowHeight}}>{time}</div>)}</div>
        {labels.map((label,index)=>{
          const lane=visible.filter(l=>view==='day'?l.day===day&&l.sector===label:l.day===index+1);
          const {groups,columns}=groupLessons(lane);
          return <div className="sector-lane" key={label} style={{height:26*rowHeight}}>
            {groups.map(group=>{const first=group.lessons[0];const names=group.lessons.map(l=>`${studentName(l.studentId)} ${l.start}–${l.end}`).join(', ');
              return <button key={first.id} className={'lesson-block subject-'+first.subject} style={{top:(minutes(group.start)-540)*scale+2,height:Math.max(16,(minutes(group.end)-minutes(group.start))*scale-4),left:`calc(${group.column*100/columns}% + 3px)`,width:`calc(${100/columns}% - 6px)`}}
                aria-label={`${view==='day'?days[day-1]:days[index]} ${first.sector} ${first.subject} ${group.start}–${group.end}, ${names}`} onClick={event=>{opener.current=event.currentTarget;setDetailIds(group.lessons.map(l=>l.id));}}>
                <strong>{first.subject} · {new Set(group.lessons.map(l=>l.studentId)).size}명</strong><span>{group.start}–{group.end}</span><small>{view==='week'?first.sector+' · ':''}{first.facilitator}</small>
                <div className="block-students">{group.lessons.map(l=><span key={l.id}>{studentName(l.studentId)}<small>{l.start}–{l.end}</small></span>)}</div>
              </button>;
            })}
          </div>;
        })}
      </div>
    </div>
    <p className="footnote" role="status">{loading?'시간표 불러오는 중…':`${view==='day'?days[day-1]+'요일 · ':''}현재 보기 ${visible.filter(l=>view==='week'||l.day===day).length}건 · 시간 미배정 학생 ${students.filter(s=>!lessons.some(l=>l.studentId===s.id)).length}명`}{!loading&&!visible.some(l=>view==='week'||l.day===day)&&' · 다른 요일을 선택하거나 수업을 배정해 주세요.'}</p>
    {opened&&<div className="overlay timetable-overlay"><section className="dialog" role="dialog" aria-modal="true" aria-label="수업 상세" onKeyDown={event=>{
      if(event.key!=='Tab')return;
      const buttons=event.currentTarget.querySelectorAll<HTMLButtonElement>('button:not(:disabled)');
      const first=buttons[0],last=buttons[buttons.length-1];
      if(event.shiftKey&&document.activeElement===first){event.preventDefault();last?.focus();}
      else if(!event.shiftKey&&document.activeElement===last){event.preventDefault();first?.focus();}
    }}><h2>{detail[0].sector} · {detail[0].subject}</h2><p>기본 담당: {detail[0].primaryTeacher}<br/>이번 수업 진행: {detail[0].facilitator}</p><p className="muted">같은 섹터에서 시간이 겹치는 배정을 묶어 보여줍니다.</p><div className="lesson-attendance">{detail.map(l=><article key={l.id}><div><strong>{studentName(l.studentId)}</strong><small>{studentLabel(students.find(s=>s.id===l.studentId)!)} · {days[l.day-1]} {l.start}–{l.end}</small></div><button disabled={busy} onClick={()=>onRemove(l)}>배정 해제</button></article>)}</div><footer><button ref={closeButton} onClick={()=>setDetailIds([])}>닫기</button></footer></section></div>}
  </div>;
}

export function LessonAssignmentFields({students,studentId,onStudentChange}:{students:ScheduleStudent[];studentId:string;onStudentChange:(id:string)=>void}){
  const student=students.find(s=>s.id===studentId);
  return <><p>기본 담당자와 실제 수업 진행자를 구분해 배정합니다.</p><label>학생<select name="studentId" value={studentId} onChange={e=>onStudentChange(e.target.value)}>{students.map(s=><option value={s.id} key={s.id}>{s.name} · {studentLabel(s)}</option>)}</select></label>{student&&<SubjectAssignment key={studentId} student={student}/>}</>;
}
function SubjectAssignment({student}:{student:ScheduleStudent}){
  const [subject,setSubject]=useState(student.courses[0]?.subject||'');
  const course=student.courses.find(c=>c.subject===subject);
  return <><label>과목<select name="subject" value={subject} onChange={e=>setSubject(e.target.value)}>{student.courses.map(c=><option key={c.subject}>{c.subject}</option>)}</select></label>{course&&<AssignmentDetails key={subject} course={course}/>}<label>요일<select name="day" defaultValue={today()}>{days.map((d,i)=><option key={d} value={i+1}>{d}요일</option>)}</select></label><div className="two"><label>시작<input name="start" type="time" min="09:00" max="21:59" defaultValue="14:30" required/></label><label>종료<input name="end" type="time" min="09:01" max="22:00" defaultValue="18:00" required/></label></div></>;
}
function AssignmentDetails({course}:{course:ScheduleStudent['courses'][number]}){
  const [sector,setSector]=useState(course.defaultSector);
  const defaultFacilitator=sector==='국어클'?'국어 조교':course.primaryTeacher;
  return <><label>시간표 섹터<select name="sector" value={sector} onChange={e=>setSector(e.target.value)}>{course.sectors.map(s=><option key={s}>{s}</option>)}</select></label><p className="assignment-primary">기본 담당: <strong>{course.primaryTeacher}</strong></p><label>이번 수업 진행자<input key={sector} name="facilitator" defaultValue={defaultFacilitator} required maxLength={30}/></label>{sector==='국어클'&&<small className="muted">조교 또는 이번 클리닉을 진행하는 담당 선생님으로 수정할 수 있어요.</small>}</>;
}
