import {useRef,useState} from 'react';
import type {CSSProperties} from 'react';
import type {ScheduledLesson,ScheduleStudent} from './Timetable';
import {groupLessons} from './timetableGrouping';
import {defaultLessonColor} from './timetableStyle';
import {weekdayRange} from './weekdayRange';
import type {WeeklyDay} from './timetableStyle';

const days=['월','화','수','목','금','토','일'];
const rowHeight=42;
const rows=[540,600,...Array.from({length:23},(_,i)=>660+i*30)];
const time=(value:number)=>`${String(Math.floor(value/60)).padStart(2,'0')}:${String(value%60).padStart(2,'0')}`;
const minutes=(value:string)=>Number(value.slice(0,2))*60+Number(value.slice(3));
// The reference has one-hour rows at 09/10, then half-hour rows from 11:00.
const position=(value:string)=>{
  const minute=minutes(value);
  return (Math.min(minute,660)-540)/60*rowHeight+Math.max(0,minute-660)/30*rowHeight;
};

export function WeeklyTimetable({week,lessons,students,onOpen}:{week:WeeklyDay[];lessons:ScheduledLesson[];students:ScheduleStudent[];onOpen:(ids:string[],button:HTMLButtonElement)=>void}){
  const [size,setSize]=useState(100);
  const scroll=useRef<HTMLDivElement>(null);
  const [rangeStart,setRangeStart]=useState<number|null>(null);
  const [rangeEnd,setRangeEnd]=useState<number|null>(null);
  const selectedDays=weekdayRange(rangeStart,rangeEnd);
  const rangeLabel=selectedDays.map(day=>days[day-1]).join('·');
  function chooseDay(day:number){
    if(rangeStart===null||rangeEnd!==null){setRangeStart(day);setRangeEnd(null);}
    else setRangeEnd(day);
    scroll.current?.scrollTo({left:0});
  }
  // Keep an out-of-template assignment visible rather than silently dropping it on weekends.
  const layout=selectedDays.flatMap(day=>week.filter(entry=>entry.day===day)).map(day=>{
    const extra=[...new Set(lessons.filter(l=>l.day===day.day&&!day.columns.some(c=>c.sector===l.sector)).map(l=>l.sector))];
    return {...day,columns:[...day.columns,...extra.map(sector=>({label:sector,sector}))]};
  });
  const columns=layout.flatMap(day=>day.columns.map((column,index)=>({...column,day:day.day,first:index===0,last:index===day.columns.length-1})));
  const studentName=(id:string)=>students.find(s=>s.id===id)?.name||'학생';
  let headerColumn=2;
  return <>
    <div className="sheet-navigation"><div aria-label="주간 시간표 요일 범위">{days.map((label,index)=><button key={label} aria-label={`${label}요일 범위 선택`} aria-pressed={selectedDays.includes(index+1)} className={(rangeStart===index+1?' range-start':'')+(rangeEnd===index+1?' range-end':'')} onClick={()=>chooseDay(index+1)}>{label}</button>)}<button onClick={()=>{setRangeStart(null);setRangeEnd(null);scroll.current?.scrollTo({left:0});}}>전체 요일</button></div><label>표 크기<select aria-label="주간 시간표 표 크기" value={size} onChange={e=>setSize(Number(e.target.value))}>{[20,30,40,50,60,70,80,100,120].map(value=><option key={value} value={value}>{value}%</option>)}</select></label><span role="status">{rangeStart===null?'전체 요일':rangeEnd===null?`${rangeLabel}요일 · 끝 요일을 선택하세요`:`${rangeLabel}요일 표시 · 다음 클릭은 새 범위 시작`}</span></div>
    <div ref={scroll} className="sector-scroll sheet-scroll" role="region" tabIndex={0} aria-label="스프레드시트형 주간 시간표 가로 세로 스크롤">
      <div className="sheet-grid" style={{'--sheet-scale':size/100,gridTemplateColumns:`104px repeat(${columns.length},${108*size/100}px)`,gridTemplateRows:`32px 28px ${rows.length*rowHeight}px`} as CSSProperties}>
        <div className="sheet-corner">시간</div>
        {layout.map(day=>{
          const start=headerColumn;headerColumn+=day.columns.length;
          return <div className="sheet-weekday" key={day.day} style={{gridColumn:`${start} / span ${day.columns.length}`,gridRow:1}}>{days[day.day-1]}요일</div>;
        })}
        {columns.map((column,index)=><div key={`${column.day}-${index}`} title={column.label} className={'sheet-sector'+(column.first?' day-start':'')+(column.last?' day-end':'')} style={{gridColumn:index+2,gridRow:2}}>{column.label}</div>)}
        <div className="sheet-time-rail" style={{gridColumn:1,gridRow:3}}>{rows.map((value,index)=><div key={value} className={value>=660&&Math.floor(value/60)%2===1?'blue-time':''} style={{height:rowHeight}}><span>{time(value)}</span><span>~{time(rows[index+1]??1350)}</span></div>)}</div>
        {columns.map((column,index)=>{
          const lane=column.sector?lessons.filter(l=>l.day===column.day&&l.sector===column.sector):[];
          const {groups,columns:parallel}=groupLessons(lane);
          return <div key={`${column.day}-${index}`} className={'sheet-lane'+(column.first?' day-start':'')+(column.last?' day-end':'')} style={{gridColumn:index+2,gridRow:3}}>
            <div className="sheet-row-stripes" aria-hidden="true">{rows.map(value=><div key={value} className={value>=660&&Math.floor(value/60)%2===1?'gray-row':''} style={{height:rowHeight}}/>)}</div>
            {groups.map(group=>{
              const first=group.lessons[0],names=group.lessons.map(l=>`${studentName(l.studentId)} ${l.start}–${l.end}`).join(', ');
              return <button key={first.id} className="sheet-lesson" style={{background:first.color||defaultLessonColor(first.subject,first.sector),top:position(group.start),height:Math.max(16,position(group.end)-position(group.start)),left:`${group.column*100/parallel}%`,width:`${100/parallel}%`}}
                aria-label={`${days[column.day-1]} ${column.label} ${group.start}–${group.end}, ${names}`} onClick={event=>onOpen(group.lessons.map(l=>l.id),event.currentTarget)}>
                <strong>{first.subject} · {new Set(group.lessons.map(l=>l.studentId)).size}명</strong><small>{group.start}–{group.end}</small>
                {group.lessons.map(l=><span key={l.id}>{studentName(l.studentId)}<small>{l.start}–{l.end}</small></span>)}
              </button>;
            })}
          </div>;
        })}
      </div>
    </div>
    <p className="sheet-range-count">선택 범위의 수업 {lessons.filter(lesson=>selectedDays.includes(lesson.day)).length}건 · 시작 요일과 끝 요일을 차례로 선택하세요. 토→월은 토·일·월입니다.</p>
  </>;
}
