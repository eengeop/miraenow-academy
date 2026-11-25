type FilterStudent={name:string;grade:string;courses:{subject:string}[]};
export function matchesStudent(student:FilterStudent,query:string,grades:string[],subjects:string[]){
  return student.name.replace(/\s/g,'').includes(query.replace(/\s/g,''))
    &&(!grades.length||grades.includes(student.grade))
    &&(!subjects.length||student.courses.some(course=>subjects.includes(course.subject)));
}
