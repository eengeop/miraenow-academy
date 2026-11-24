import {useEffect,useState} from 'react';
import {Timetable} from './Timetable';
import type {ScheduledLesson,ScheduleStudent} from './Timetable';
import type {WeeklyDay} from './timetableStyle';
export type TimetableMonths={month:string;name:string;archives:{month:string;name:string;capturedAt:string;source:string}[]};
type Snapshot={name:string;month:string;source:string;capturedAt:string;students:Pick<ScheduleStudent,'id'|'name'|'school'|'grade'>[];lessons:ScheduledLesson[];week:WeeklyDay[]};
export function TimetableHistory({months,students,lessons,sectors,week,loading,onLoad,onEdit,onAdd}:{months:TimetableMonths|null;students:ScheduleStudent[];lessons:ScheduledLesson[];sectors:string[];week:WeeklyDay[];loading:boolean;onLoad:(month:string)=>Promise<Snapshot>;onEdit:(lesson:ScheduledLesson)=>void;onAdd:()=>void}){
  const [month,setMonth]=useState(''),[snapshot,setSnapshot]=useState<Snapshot|null>(null),[error,setError]=useState(''),[pending,setPending]=useState(false);
  useEffect(()=>{let active=true;setSnapshot(null);setError('');if(!month){setPending(false);return;}
    setPending(true);onLoad(month).then(data=>{if(active)setSnapshot(data);}).catch(error=>{if(active)setError(error.message);}).finally(()=>{if(active)setPending(false);});return()=>{active=false;};
  },[month]);
  if(loading&&!months)return <p className="empty" role="status">월별 시간표를 불러오는 중입니다.</p>;
  return <><div className="timetable-history-bar"><label>시간표 선택<select aria-label="월별 시간표 선택" value={month} onChange={event=>setMonth(event.target.value)}><option value="">{months?.name||'현재 시간표'} · 현재</option>{months?.archives.map(item=><option key={item.month} value={item.month}>{item.name} · 보관</option>)}</select></label><span>{month?'보관된 사본 · 읽기 전용':'월말 23:59:59에 이달 시간표를 자동 보관합니다.'}</span></div>{error?<p role="alert" className="error">{error}</p>:pending?<p role="status" className="empty">보관 시간표를 불러오는 중입니다.</p>:month&&!snapshot?null:<>
    {snapshot&&<div className="archive-note"><strong>{snapshot.name}</strong><span>{snapshot.source==='RECOVERED'?'서버가 꺼져 있어 마지막 저장 상태로 복구한 사본입니다.':'월말 자동 보관 사본입니다.'} · 보관 시각 {new Date(snapshot.capturedAt.replace(/\[.*\]$/,'')).toLocaleString('ko-KR',{timeZone:'Asia/Seoul'})}</span></div>}
    <Timetable key={month||months?.month||'current'} title={snapshot?.name||months?.name||'시간표'} students={snapshot?snapshot.students.map(student=>({...student,courses:[]})):students} lessons={snapshot?.lessons||lessons} sectors={snapshot?[...new Set(snapshot.week.flatMap(day=>day.columns.flatMap(column=>column.sector?[column.sector]:[])))]:sectors} week={snapshot?.week||week} loading={loading} readOnly={!!snapshot} onEdit={onEdit} onAdd={onAdd}/>
  </>}</>;
}
