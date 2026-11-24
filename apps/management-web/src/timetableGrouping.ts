import type {ScheduledLesson} from './Timetable';

export type Group={lessons:ScheduledLesson[];start:string;end:string;column:number};

// Group only for display. Every student's exact attendance interval remains an independent record.
export function groupLessons(lessons:ScheduledLesson[]):{groups:Group[];columns:number} {
  const buckets=new Map<string,ScheduledLesson[]>();
  for(const lesson of lessons){
    const key=JSON.stringify([lesson.day,lesson.sector,lesson.subject,lesson.primaryTeacher,lesson.facilitator,lesson.color]);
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

