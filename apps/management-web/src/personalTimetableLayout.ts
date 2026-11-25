import type {ScheduledLesson} from './Timetable';
export function personalTimetableLayout(lessons:ScheduledLesson[],studentId:string){
  const own=lessons.filter(lesson=>lesson.studentId===studentId).sort((a,b)=>a.day-b.day||a.start.localeCompare(b.start));
  const minute=(time:string)=>Number(time.slice(0,2))*60+Number(time.slice(3));
  const days=[...new Set(own.map(lesson=>lesson.day))];
  const start=own.length?Math.floor(Math.min(...own.map(lesson=>minute(lesson.start)))/30)*30:540;
  const end=own.length?Math.ceil(Math.max(...own.map(lesson=>minute(lesson.end)))/30)*30:600;
  return {days,start,end,lessons:own.map(lesson=>({...lesson,offset:minute(lesson.start)-start,duration:minute(lesson.end)-minute(lesson.start)}))};
}
