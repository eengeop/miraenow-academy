import {lessonRoster} from './lessonRoster';
import type {ScheduledLesson,ScheduleStudent} from './Timetable';
export function LessonBlockContent({lessons,students}:{lessons:ScheduledLesson[];students:ScheduleStudent[]}){
 return <span className="lesson-roster">{lessonRoster(lessons,students).map(time=><span className="roster-time-group" key={time.start+'-'+time.end}>
  <strong className="roster-time">{time.start}–{time.end}</strong>
  {time.grades.map(group=><span className="roster-grade-group" key={group.grade}><span className="roster-grade">{group.grade}</span><span className="roster-names">{group.students.map(student=><span key={student.id}>{student.name}</span>)}</span></span>)}
 </span>)}</span>;
}
