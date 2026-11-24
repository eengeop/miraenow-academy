export type MessageStudent={id:string;name:string;studentPhone:string;parentPhone:string};
export type QueuedRecipient={key:string;name:string;phone:string;target:string};
export function addMessageRecipients(current:QueuedRecipient[],students:MessageStudent[],targets:string[]){
  const entries=new Map(current.map(entry=>[entry.key,entry]));let missing=0;
  for(const student of students)for(const target of targets){
    const phone=(target==='학부모'?student.parentPhone:student.studentPhone).trim();
    if(!phone){missing++;continue;}
    const key=student.id+':'+target;
    entries.set(key,{key,name:student.name,phone,target});
  }
  return {recipients:[...entries.values()],missing};
}
export function recipientLabel(recipient:QueuedRecipient){return `${recipient.name}${recipient.target==='학부모'?'(보)':''}(${recipient.phone})`;}
