type Lesson={studentId:string;start:string;end:string};
type Student={id:string;name:string;grade:string};
export type RosterTime={start:string;end:string;grades:{grade:string;students:{id:string;name:string}[]}[]};
const gradeOrder=(grade:string)=>{const level=['초','중','고'].indexOf(grade.slice(0,1));return level<0?100:level*10+Number(grade.slice(1));};

// Separate exact attendance intervals within an overlapping visual block.
export function lessonRoster(lessons:Lesson[],students:Student[]):RosterTime[]{
 const lookup=new Map(students.map(student=>[student.id,student]));
 const times=new Map<string,RosterTime>();
 for(const lesson of lessons){
  const key=lesson.start+'-'+lesson.end;
  let time=times.get(key);if(!time){time={start:lesson.start,end:lesson.end,grades:[]};times.set(key,time);}
  const student=lookup.get(lesson.studentId),grade=student?.grade||'학년 미등록';
  let group=time.grades.find(group=>group.grade===grade);if(!group){group={grade,students:[]};time.grades.push(group);}
  if(!group.students.some(member=>member.id===lesson.studentId))group.students.push({id:lesson.studentId,name:student?.name||'학생'});
 }
 return [...times.values()].sort((a,b)=>a.start.localeCompare(b.start)||a.end.localeCompare(b.end)).map(time=>({...time,grades:time.grades.sort((a,b)=>gradeOrder(a.grade)-gradeOrder(b.grade)||a.grade.localeCompare(b.grade,'ko'))}));
}
