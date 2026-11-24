export const studentLabel=(s:{school:string;grade:string})=>s.school?`${s.school}${s.grade.slice(1)}`:s.grade;
export const searchKey=(text:string)=>text.replace(/[\s#]/g,'').toLowerCase();
