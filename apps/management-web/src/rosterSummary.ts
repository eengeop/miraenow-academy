type Student={id:string;school:string;grade:string};
export type RosterGrouping='grade'|'school'|'schoolGrade';
export function rosterGroup(student:Student,by:RosterGrouping){
 const school=student.school.trim()||'학교 미정';
 return {key:JSON.stringify(by==='grade'?[student.grade]:by==='school'?[school]:[school,student.grade]),label:by==='grade'?student.grade:by==='school'?school:school+' · '+student.grade};
}
export function rosterSummary(students:Student[],by:RosterGrouping){
 const groups=new Map<string,{key:string;label:string;count:number}>(),seen=new Set<string>();
 for(const student of students){if(seen.has(student.id))continue;seen.add(student.id);const group=rosterGroup(student,by);groups.set(group.key,{...group,count:(groups.get(group.key)?.count||0)+1});}
 const gradeOrder=(label:string)=>{const level=['초','중','고'].indexOf(label.slice(0,1));return level<0?999:level*10+Number(label.slice(1));};
 return [...groups.values()].sort((a,b)=>(by==='grade'?gradeOrder(a.label)-gradeOrder(b.label):0)||a.label.localeCompare(b.label,'ko',{numeric:true}));
}
