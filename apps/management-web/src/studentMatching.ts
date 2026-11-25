type FilterStudent={name:string;grade:string;courses:{subject:string}[]};
export function matchesStudent(student:FilterStudent,query:string,grades:string[]|null,subjects:string[]|null){
  return student.name.replace(/\s/g,'').includes(query.replace(/\s/g,''))
    &&(!grades||grades.includes(student.grade))
    &&(!subjects||student.courses.some(course=>subjects.includes(course.subject)));
}
