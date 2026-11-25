import {useEffect,useRef,useState} from 'react';
import {LessonColorPalette} from './LessonColorPalette';
import {studentLabel} from './studentLabel';
import type {ScheduledLesson,ScheduleStudent} from './Timetable';
export type BlockAction='color'|'remove';
const days=['월','화','수','목','금','토','일'];
export function LessonBlockDialog({lessons,students,title,readOnly,onEdit,onChange,onClose}:{lessons:ScheduledLesson[];students:ScheduleStudent[];title:string;readOnly:boolean;onEdit:(lesson:ScheduledLesson)=>void;onChange:(lessons:ScheduledLesson[],action:BlockAction,color?:string)=>Promise<void>;onClose:()=>void}){
 const [block]=useState(()=>[...lessons]),[mode,setMode]=useState<'detail'|'color'|'remove'>('detail'),[color,setColor]=useState(lessons[0].color||''),[busy,setBusy]=useState(false),[error,setError]=useState('');
 const first=block[0],close=useRef<HTMLButtonElement>(null);
 useEffect(()=>{close.current?.focus();},[]);
 const studentName=(id:string)=>students.find(student=>student.id===id)?.name||'학생';
 async function change(action:BlockAction){setBusy(true);setError('');try{await onChange(block,action,color);onClose();}catch(error){setError((error as Error).message);}finally{setBusy(false);}}
 return <div className="overlay timetable-overlay"><section className="dialog lesson-block-dialog" role="dialog" aria-modal="true" aria-label="수업 상세" onKeyDown={event=>{
  if(event.key==='Escape'){event.stopPropagation();if(!busy)onClose();}
  if(event.key==='Tab'){const controls=event.currentTarget.querySelectorAll<HTMLElement>('button:not(:disabled),input:not(:disabled)');const first=controls[0],last=controls[controls.length-1];if(event.shiftKey&&document.activeElement===first){event.preventDefault();last?.focus();}else if(!event.shiftKey&&document.activeElement===last){event.preventDefault();first?.focus();}}
 }}><h2>{first.sector} · {first.subject}</h2><p className="archive-note">{title} · {days[first.day-1]}요일 · 선택한 블록 {block.length}명</p><p>기본 담당: {first.primaryTeacher}<br/>이번 수업 진행: {first.facilitator}</p><p className="muted">아래 명단 전체가 색상 변경·수업 폐기 대상입니다. 학생별 보기 등으로 필터한 경우 현재 표시된 명단에만 적용됩니다.</p>
 <div className="lesson-attendance">{block.map(lesson=><article key={lesson.id}><div><strong>{studentName(lesson.studentId)}</strong><small>{students.find(student=>student.id===lesson.studentId)?studentLabel(students.find(student=>student.id===lesson.studentId)!):''} · {days[lesson.day-1]} {lesson.start}–{lesson.end}</small></div><button disabled={readOnly||busy} onClick={()=>onEdit(lesson)}>학생별 수정</button></article>)}</div>
 {!readOnly&&<div className="block-tools"><button disabled={busy} onClick={()=>{setMode('color');setError('');}}>수업 색상 변경</button><button className="danger-button" disabled={busy} onClick={()=>{setMode('remove');setError('');}}>수업 전체 폐기</button></div>}
 {mode==='color'&&<div className="block-action-panel"><LessonColorPalette subject={first.subject} sector={first.sector} value={color} onChange={setColor} disabled={busy} name="block-color"/><p className="fee-help">이 블록의 {block.length}명에게 함께 적용합니다. 다른 요일·다른 월 시간표는 바뀌지 않습니다.</p><button className="primary" disabled={busy} onClick={()=>change('color')}>{busy?'저장 중…':'색상 저장'}</button></div>}
 {mode==='remove'&&<div className="block-action-panel"><p className="error">{days[first.day-1]}요일의 이 수업에 묶인 {block.length}명 전체 배정을 해제합니다. 학생 퇴원이나 과목 수강 종료는 아닙니다. 다른 요일과 다른 월의 시간표는 유지되며 해제한 배정은 자동 복구되지 않습니다.</p><button disabled={busy} onClick={()=>setMode('detail')}>폐기 취소</button><button className="danger-button" disabled={busy} onClick={()=>change('remove')}>{busy?'처리 중…':'전체 배정 해제 확정'}</button></div>}
 {error&&<p className="error" role="alert">{error}</p>}{readOnly&&<p className="fee-help">보관 사본은 읽기 전용입니다.</p>}<footer><button ref={close} disabled={busy} onClick={onClose}>닫기</button></footer></section></div>;
}
