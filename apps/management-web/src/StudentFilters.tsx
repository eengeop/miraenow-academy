const grades=['초1','초2','초3','초4','초5','초6','중1','중2','중3','고1','고2','고3'];
export function StudentFilters({selectedGrades,selectedSubjects,onGrades,onSubjects}:{selectedGrades:string[];selectedSubjects:string[];onGrades:(values:string[])=>void;onSubjects:(values:string[])=>void}){
  const group=(label:string,values:string[],selected:string[],change:(values:string[])=>void)=><fieldset><legend>{label} · 복수 선택</legend>{values.map(value=><label key={value}><input type="checkbox" checked={selected.includes(value)} onChange={event=>change(event.target.checked?[...selected,value]:selected.filter(item=>item!==value))}/>{value}</label>)}</fieldset>;
  return <div className="student-filters">{group('학년',grades,selectedGrades,onGrades)}{group('과목',['국어','영어','수학','과학'],selectedSubjects,onSubjects)}<button onClick={()=>{onGrades([]);onSubjects([]);}}>필터 초기화</button><small>같은 필터는 하나라도 일치하면 표시하고, 학년과 과목은 함께 적용합니다.</small></div>;
}
