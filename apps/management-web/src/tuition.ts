export type TuitionRate={id:string;subject:string;level:string;course:string;amount:number;basis:string;note:string;grades:string[];weeklyLessons:number|null};
export type RateInput=Omit<TuitionRate,'id'>;
export const schoolGrades=['초1','초2','초3','초4','초5','초6','중1','중2','중3','고1','고2','고3'];
export const tuitionSubjects=['국어','영어','수학','과학'];
export const rateLabel=(r:TuitionRate)=>`${r.course}${r.weeklyLessons&&!r.course.includes(`주 ${r.weeklyLessons}회`)?` · 주 ${r.weeklyLessons}회`:''}`;

// Keep manual amounts while recovering a selection whose server ID changed.
export function resolveRateId(selected:string,options:Pick<TuitionRate,'id'>[]):string{
  return selected===''||options.some(rate=>rate.id===selected)?selected:options[0]?.id??'';
}
