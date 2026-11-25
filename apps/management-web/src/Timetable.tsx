import {useEffect, useRef, useState} from 'react';
import {StudentPicker} from './StudentPicker';
import {PersonalTimetable} from './PersonalTimetable';
import {studentLabel} from './studentLabel';
import {groupLessons} from './timetableGrouping';
import {WeeklyTimetable} from './WeeklyTimetable';
import {defaultLessonColor,timetableColors} from './timetableStyle';
import type {WeeklyDay} from './timetableStyle';

export type ScheduledLesson = {id:string;studentId:string;subject:string;day:number;start:string;end:string;sector:string;primaryTeacher:string;facilitator:string;color:string|null};
export type ScheduleStudent = {id:string;name:string;school:string;grade:string;courses:{subject:string;primaryTeacher:string;defaultSector:string;sectors:string[]}[]};
const days=['월','화','수','목','금','토','일'];
const minutes=(time:string)=>Number(time.slice(0,2))*60+Number(time.slice(3));
const rowHeight=42, scale=rowHeight/30;
const slots=Array.from({length:27},(_,i)=>`${String(9+Math.floor(i/2)).padStart(2,'0')}:${i%2?'30':'00'}`);
const today=()=>['Mon','Tue','Wed','Thu','Fri','Sat','Sun'].indexOf(new Intl.DateTimeFormat('en-US',{weekday:'short',timeZone:'Asia/Seoul'}).format(new Date()))+1;
export function Timetable({students,lessons,sectors,week,loading,onEdit,onAdd,readOnly=false,title}:{
  students:ScheduleStudent[];lessons:ScheduledLesson[];sectors:string[];week:WeeklyDay[];loading:boolean;readOnly?:boolean;title:string;
  onEdit:(lesson:ScheduledLesson)=>void;onAdd:()=>void;
}){
  const [view,setView]=useState('day'),[day,setDay]=useState(today),[student,setStudent]=useState('');
  const [subject,setSubject]=useState(''),[sector,setSector]=useState(''),[full,setFull]=useState(false);
  const [detailIds,setDetailIds]=useState<string[]>([]),[personal,setPersonal]=useState(false);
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
  const labels=sectors;
  const showDetail=(ids:string[],button:HTMLButtonElement)=>{opener.current=button;setDetailIds(ids);};
  const studentName=(id:string)=>students.find(s=>s.id===id)?.name||'학생';
  return <div className={'timetable-workspace'+(full?' is-fullscreen':'')}>
    <div className="timetable-current-title"><strong>{title}</strong>{readOnly&&<span>보관 사본</span>}</div>
    <div className="timetable-controls">
      <div className="view-switch" aria-label="시간표 보기 방식">{[['day','일간'],['week','주간']].map(([value,label])=><button key={value} aria-pressed={view===value} className={view===value?'chosen-view':''} onClick={()=>setView(value)}>{label}</button>)}</div>
      <StudentPicker students={students} value={student} onChange={setStudent}/>
      <label>과목<select aria-label="시간표 과목" value={subject} onChange={e=>{setSubject(e.target.value);setSector('');}}><option value="">전체 과목</option>{['국어','영어','수학','과학'].map(s=><option key={s}>{s}</option>)}</select></label>
      <label>섹터<select aria-label="시간표 섹터" value={sector} onChange={e=>setSector(e.target.value)}><option value="">전체 섹터</option>{sectors.map(s=><option key={s}>{s}</option>)}</select></label>
      <button aria-pressed={full} onClick={()=>setFull(!full)}>{full?'전체 화면 닫기':'전체 화면'}</button>
      {!readOnly&&<button className="primary" disabled={loading||!students.length} onClick={onAdd}>＋ 수업 배정</button>}
      <button disabled={loading||!students.length} onClick={()=>setPersonal(true)}>개인 시간표</button>
    </div>
    <div className="timetable-daybar">{view==='day'?<div className="weekday-buttons" aria-label="요일 선택">{days.map((d,i)=><button key={d} aria-pressed={day===i+1} className={day===i+1?'chosen-view':''} onClick={()=>setDay(i+1)}>{d}<span>요일</span></button>)}<button onClick={()=>setDay(today())}>오늘</button></div>:<strong>주간 시간표 · 요일 범위 선택</strong>}<span className="muted">수업을 누르면 학생별 시간을 확인할 수 있어요.</span></div>
    {view==='week'?<WeeklyTimetable week={week} lessons={visible} students={students} onOpen={showDetail}/>:<div className="sector-scroll" role="region" aria-label="시간표 가로 세로 스크롤" tabIndex={0}>
      <div className="sector-grid" style={{gridTemplateColumns:`64px repeat(${Math.max(1,labels.length)}, minmax(156px, 1fr))`}}>
        <div className="sector-corner">시간</div>{labels.map(label=><div className="sector-heading" key={label}>{label}</div>)}
        <div className="sector-times">{slots.map(time=><div key={time} style={{height:rowHeight}}>{time}</div>)}</div>
        {labels.map(label=>{
          const lane=visible.filter(l=>l.day===day&&l.sector===label);
          const {groups,columns}=groupLessons(lane);
          return <div className="sector-lane" key={label} style={{height:27*rowHeight}}>
            {groups.map(group=>{const first=group.lessons[0];const names=group.lessons.map(l=>`${studentName(l.studentId)} ${l.start}–${l.end}`).join(', ');
              return <button key={first.id} className={'lesson-block subject-'+first.subject} style={{background:first.color||defaultLessonColor(first.subject,first.sector),top:(minutes(group.start)-540)*scale+2,height:Math.max(16,(minutes(group.end)-minutes(group.start))*scale-4),left:`calc(${group.column*100/columns}% + 3px)`,width:`calc(${100/columns}% - 6px)`}}
                aria-label={`${days[day-1]} ${first.sector} ${first.subject} ${group.start}–${group.end}, ${names}`} onClick={event=>{opener.current=event.currentTarget;setDetailIds(group.lessons.map(l=>l.id));}}>
                <strong>{first.subject} · {new Set(group.lessons.map(l=>l.studentId)).size}명</strong><span>{group.start}–{group.end}</span><small>{first.facilitator}</small>
                <div className="block-students">{group.lessons.map(l=><span key={l.id}>{studentName(l.studentId)}<small>{l.start}–{l.end}</small></span>)}</div>
              </button>;
            })}
          </div>;
        })}
      </div>
    </div>}
    <p className="footnote" role="status">{loading?'시간표 불러오는 중…':`${view==='day'?days[day-1]+'요일 · ':''}${view==='day'?'현재 보기':'전체 조건의 배정'} ${visible.filter(l=>view==='week'||l.day===day).length}건 · 시간 미배정 학생 ${students.filter(s=>!lessons.some(l=>l.studentId===s.id)).length}명`}{!loading&&!visible.some(l=>view==='week'||l.day===day)&&' · 다른 요일을 선택하거나 수업을 배정해 주세요.'}</p>
    {personal&&<PersonalTimetable students={students} lessons={lessons} title={title} initialStudent={student} onClose={()=>setPersonal(false)}/>}
    {opened&&<div className="overlay timetable-overlay"><section className="dialog" role="dialog" aria-modal="true" aria-label="수업 상세" onKeyDown={event=>{
      if(event.key!=='Tab')return;
      const buttons=event.currentTarget.querySelectorAll<HTMLButtonElement>('button:not(:disabled)');
      const first=buttons[0],last=buttons[buttons.length-1];
      if(event.shiftKey&&document.activeElement===first){event.preventDefault();last?.focus();}
      else if(!event.shiftKey&&document.activeElement===last){event.preventDefault();first?.focus();}
    }}><h2>{detail[0].sector} · {detail[0].subject}</h2><p>기본 담당: {detail[0].primaryTeacher}<br/>이번 수업 진행: {detail[0].facilitator}</p><p className="muted">같은 섹터에서 시간이 겹치는 배정을 묶어 보여줍니다.</p><div className="lesson-attendance">{detail.map(l=><article key={l.id}><div><strong>{studentName(l.studentId)}</strong><small>{studentLabel(students.find(s=>s.id===l.studentId)!)} · {days[l.day-1]} {l.start}–{l.end}</small></div><button disabled={readOnly} onClick={()=>{setDetailIds([]);onEdit(l);}}>수정</button></article>)}</div><footer><button ref={closeButton} onClick={()=>setDetailIds([])}>닫기</button></footer></section></div>}
  </div>;
}

export function LessonAssignmentFields({students,studentId,onStudentChange}:{students:ScheduleStudent[];studentId:string;onStudentChange:(id:string)=>void}){
  const [group,setGroup]=useState(false);
  const student=students.find(s=>s.id===studentId);
  return <><div className="filter-tabs"><button type="button" className={!group?"chosen":""} onClick={()=>setGroup(false)}>개별 배정</button><button type="button" className={group?"chosen":""} onClick={()=>setGroup(true)}>여러 학생 함께 배정</button></div><input type="hidden" name="assignmentMode" value={group?"group":"single"}/>{group?<GroupAssignmentFields students={students}/>:<><p>기본 담당자와 실제 수업 진행자를 구분해 배정합니다.</p><label>학생<select name="studentId" value={studentId} onChange={e=>onStudentChange(e.target.value)}>{students.map(s=><option value={s.id} key={s.id}>{s.name} · {studentLabel(s)}</option>)}</select></label>{student&&<SubjectAssignment key={studentId} student={student}/>}</>}</>;
}
function SubjectAssignment({student}:{student:ScheduleStudent}){
  const [subject,setSubject]=useState(student.courses[0]?.subject||'');
  const course=student.courses.find(c=>c.subject===subject);
  return <><label>과목<select name="subject" value={subject} onChange={e=>setSubject(e.target.value)}>{student.courses.map(c=><option key={c.subject}>{c.subject}</option>)}</select></label>{course&&<AssignmentDetails key={subject} course={course}/>}<MultiDayTimes/></>;
}
function AssignmentDetails({course}:{course:ScheduleStudent['courses'][number]}){
  const [sector,setSector]=useState(course.defaultSector);
  const [color,setColor]=useState('');
  const defaultFacilitator=sector==='국어클'?'국어 조교':course.primaryTeacher;
  return <><label>시간표 섹터<select name="sector" value={sector} onChange={e=>{setSector(e.target.value);setColor('');}}>{course.sectors.map(s=><option key={s}>{s}</option>)}</select></label><p className="assignment-primary">기본 담당: <strong>{course.primaryTeacher}</strong></p><label>이번 수업 진행자<input key={sector} name="facilitator" defaultValue={defaultFacilitator} required maxLength={30}/></label><fieldset className="lesson-palette"><legend>수업 색상</legend><div className="palette-options">{[{value:'',label:'기본 색상'},...timetableColors].map(option=><label className={'palette-swatch'+(color===option.value?' selected-swatch':'')} key={option.value} title={option.label+(option.value?' '+option.value:'')}><input type="radio" name="color" value={option.value} checked={color===option.value} onChange={()=>setColor(option.value)} aria-label={option.label}/><span style={{background:option.value||defaultLessonColor(course.subject,sector)}} aria-hidden="true">{color===option.value?'✓':''}</span></label>)}</div><p className="palette-selection" role="status">{timetableColors.find(option=>option.value===color)?.label||'기본 색상'}{color?' · '+color:''}</p></fieldset>{sector==='국어클'&&<small className="muted">조교 또는 이번 클리닉을 진행하는 담당 선생님으로 수정할 수 있어요.</small>}</>;
}

function MultiDayTimes(){
  const [selected,setSelected]=useState<number[]>([today()]);
  return <fieldset className="multi-day-times"><legend>수업 요일·시간</legend><p>수업 요일을 모두 고르고 요일별 시작·종료 시간을 입력하세요.</p><div className="assignment-weekdays">{days.map((label,index)=>{const day=index+1;return <label key={day} className={selected.includes(day)?'selected-weekday':''}><input type="checkbox" name="lessonDays" value={day} checked={selected.includes(day)} onChange={event=>setSelected(all=>event.target.checked?[...all,day]:all.filter(value=>value!==day))}/>{label}</label>;})}</div><div className="day-time-list">{days.map((label,index)=>{const day=index+1;return <div key={day} className="day-time-row" hidden={!selected.includes(day)}><strong>{label}요일</strong><label>시작<input aria-label={`${label}요일 시작`} name={'start-'+day} type="time" min="09:00" max="22:29" defaultValue="14:30" required disabled={!selected.includes(day)}/></label><label>종료<input aria-label={`${label}요일 종료`} name={'end-'+day} type="time" min="09:01" max="22:30" defaultValue="18:00" required disabled={!selected.includes(day)}/></label></div>;})}</div><small role="status">주 {selected.length}회 선택{!selected.length?' · 요일을 한 개 이상 선택해 주세요.':''}</small></fieldset>;
}

function GroupAssignmentFields({students}:{students:ScheduleStudent[]}){
 const [subject,setSubject]=useState('국어'),[query,setQuery]=useState(''),[selected,setSelected]=useState<string[]>([]);
 const eligible=students.filter(student=>student.courses.some(course=>course.subject===subject));
 const filtered=eligible.filter(student=>(student.name+' '+studentLabel(student)).replace(/\s/g,'').includes(query.replace(/\s/g,'')));
 const first=eligible.find(student=>selected.includes(student.id))||eligible[0];
 const course=first?.courses.find(course=>course.subject===subject);
 return <><p>과목과 시간을 한 번 정하고 함께 수업하는 학생을 선택하세요. 한 명이라도 시간이 겹치면 모두 저장하지 않습니다.</p><label>과목<select name="subject" value={subject} onChange={event=>{setSubject(event.target.value);setSelected([]);}}>{['국어','영어','수학','과학'].map(item=><option key={item}>{item}</option>)}</select></label><input aria-label="함께 배정할 학생 검색" placeholder="학생 이름·학교·학년 검색" value={query} onChange={event=>setQuery(event.target.value)}/><label className="check"><input type="checkbox" checked={!!filtered.length&&filtered.every(student=>selected.includes(student.id))} onChange={event=>setSelected(event.target.checked?[...new Set([...selected,...filtered.map(student=>student.id)])]:selected.filter(id=>!filtered.some(student=>student.id===id)))}/>검색 결과 전체 선택</label><div className="group-students">{filtered.map(student=><label className="check" key={student.id}><input type="checkbox" name="studentIds" value={student.id} checked={selected.includes(student.id)} onChange={event=>setSelected(event.target.checked?[...selected,student.id]:selected.filter(id=>id!==student.id))}/>{student.name} · {studentLabel(student)}</label>)}</div>{selected.filter(id=>!filtered.some(student=>student.id===id)).map(id=><input key={id} type="hidden" name="studentIds" value={id}/>)}<p role="status">선택 {selected.length}명 · {subject} 수강생만 표시합니다. 기본 담당자는 각 학생의 학년을 기준으로 저장합니다.</p>{course&&<AssignmentDetails key={subject+first?.id} course={course}/>}<MultiDayTimes/></>;
}
