import {useState} from 'react';
import {rateLabel,resolveRateId,type TuitionRate} from './tuition';

export type ExistingCourse={monthlyFee?:number;rateId?:string|null;courseLabel?:string|null;weeklyLessons?:number|null};
export function CourseFeeFields({subject,grade,rates,initial}:{subject:string;grade:string;rates:TuitionRate[];initial?:ExistingCourse}) {
  const options=rates.filter(r=>r.subject===subject&&r.grades.includes(grade)&&r.basis==='월 원비')
    .sort((a,b)=>(a.course==='정규'?0:1)-(b.course==='정규'?0:1)||(a.weeklyLessons??0)-(b.weeklyLessons??0));
  if(initial?.rateId&&!options.some(rate=>rate.id===initial.rateId))options.unshift({id:initial.rateId,subject,level:grade,course:initial.courseLabel||'기존 수강',amount:initial.monthlyFee??0,basis:'월 원비',note:'',grades:[grade],weeklyLessons:initial.weeklyLessons??null});
  const [rateId,setRateId]=useState(initial?(initial.rateId||''):(options[0]?.id??''));
  const selectedId=resolveRateId(rateId,options);
  const rate=options.find(r=>r.id===selectedId);
  const [amount,setAmount]=useState(String(initial?.monthlyFee??rate?.amount??''));
  return <section className="course-fee"><h3>{subject}</h3>
    <label>{subject} 수강 구분·횟수<select name={'rate-'+subject} value={selectedId} onChange={e=>{
      setRateId(e.target.value);setAmount(String(options.find(r=>r.id===e.target.value)?.amount??''));
    }}>
      {options.map(r=><option key={r.id} value={r.id}>{rateLabel(r)} · {r.amount.toLocaleString()}원</option>)}
      <option value="">직접 입력</option>
    </select></label>
    <label>{subject} 월 원비 (원)<input name={'fee-'+subject} type="number" min="0" max="1000000" step="1" required value={amount} onChange={e=>setAmount(e.target.value)} placeholder="월 원비 입력"/></label>
    <p className="fee-help">{rate?`기준 원비 ${rate.amount.toLocaleString()}원 · 중간 입원 시 금액을 수정하세요.`:'학년·과목에 맞는 월 원비표가 없거나 직접 입력을 선택했습니다.'}</p>
    {rate&&amount!==String(rate.amount)&&<button type="button" onClick={()=>setAmount(String(rate.amount))}>기준 원비로 되돌리기</button>}
  </section>;
}
