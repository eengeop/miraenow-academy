import {useState,type FormEvent} from 'react';
import {rateLabel,schoolGrades,tuitionSubjects,type TuitionRate,type RateInput} from './tuition';

export function TuitionPanel({rates,loading,academyName,onSave}:{rates:TuitionRate[];loading:boolean;academyName:string;onSave:(input:RateInput,id?:string)=>Promise<void>}) {
  const [editing,setEditing]=useState<TuitionRate|null|undefined>();
  const [subject,setSubject]=useState('국어');
  const [grades,setGrades]=useState<string[]>([]);
  const [error,setError]=useState(''),[busy,setBusy]=useState(false);
  function open(rate:TuitionRate|null,subjectName='국어'){
    setEditing(rate);setSubject(rate?.subject??subjectName);setGrades(rate?.grades??[]);setError('');
  }
  async function save(e:FormEvent<HTMLFormElement>){
    e.preventDefault();const f=new FormData(e.currentTarget);setError('');
    if(!grades.length){setError('적용 학년을 한 개 이상 선택하세요.');return;}
    setBusy(true);
    try{await onSave({subject,level:grades.join(' · '),grades,course:String(f.get('course')).trim(),amount:Number(f.get('amount')),basis:String(f.get('basis')),note:String(f.get('note')).trim(),weeklyLessons:f.get('weeklyLessons')?Number(f.get('weeklyLessons')):null},editing?.id);setEditing(undefined);}
    catch(e){setError((e as Error).message);}finally{setBusy(false);}
  }
  return <div className="tuition-content">
    <div className="tuition-notice"><strong>{academyName} 기준 원비표</strong><p>월 원비는 새 학생 등록 시 기본 금액으로 채워집니다. 수정해도 기존 학생의 저장 금액은 바뀌지 않습니다.</p><button disabled={loading} onClick={()=>open(null)}>＋ 원비 추가</button></div>
    {loading?<p className="empty">불러오는 중입니다.</p>:tuitionSubjects.map(subject=><section className="tuition-subject" key={subject}>
      <h3>{subject}<button onClick={()=>open(null,subject)} aria-label={`${subject} 원비 추가`}>＋ 추가</button></h3>
      {rates.some(r=>r.subject===subject)?<div className="table-scroll"><table><thead><tr><th>학년</th><th>수업 구분·횟수</th><th>교습비</th><th>비고</th><th>관리</th></tr></thead><tbody>
        {rates.filter(r=>r.subject===subject).map(r=><tr key={r.id}><td>{r.level}</td><td>{rateLabel(r)}</td><td><b>{r.amount.toLocaleString()}원</b><small className="rate-basis">{r.basis}</small></td><td>{r.note||'—'}</td><td><button aria-label={`${r.subject} ${r.level} ${rateLabel(r)} 수정`} onClick={()=>open(r)}>수정</button></td></tr>)}
      </tbody></table></div>:<p className="empty">등록된 원비가 없습니다.</p>}
    </section>)}
    {editing!==undefined&&<div className="overlay"><form className="dialog" role="dialog" aria-modal="true" aria-label={editing?'원비 수정':'원비 추가'} onSubmit={save}>
      <h2>{editing?'원비 수정':'원비 추가'}</h2><p>선택한 학원에만 적용됩니다. 변경 내용은 저장되며 기존 학생의 원비는 유지됩니다.</p>
      <label>과목<select value={subject} onChange={e=>setSubject(e.target.value)}>{tuitionSubjects.map(s=><option key={s}>{s}</option>)}</select></label>
      <fieldset className="grade-checks"><legend>적용 학년 · 복수 선택</legend>{schoolGrades.map(g=><label className="check" key={g}><input type="checkbox" checked={grades.includes(g)} onChange={e=>setGrades(all=>e.target.checked?[...all,g]:all.filter(x=>x!==g))}/>{g}</label>)}</fieldset>
      <label>수업 구분<input name="course" required maxLength={30} defaultValue={editing?.course??'정규'}/></label>
      <label>주간 수강 횟수<select name="weeklyLessons" defaultValue={editing?.weeklyLessons??''}><option value="">횟수 구분 없음</option>{[1,2,3,4,5,6,7].map(n=><option value={n} key={n}>주 {n}회</option>)}</select></label>
      <label>금액 구분<select name="basis" defaultValue={editing?.basis??'월 원비'}><option>월 원비</option><option>교습비</option></select></label>
      <label>원비 (원)<input name="amount" type="number" min="0" max="1000000" step="1" required defaultValue={editing?.amount??''}/></label>
      <label>비고<input name="note" maxLength={200} defaultValue={editing?.note??''}/></label>
      <p className="fee-help">‘월 원비’만 학생 등록의 기본값 후보에 포함됩니다. 횟수를 바꾸면 해당 기준 금액이 다시 채워집니다.</p>
      {error&&<p role="alert" className="error">{error}</p>}
      <footer><button type="button" disabled={busy} onClick={()=>setEditing(undefined)}>취소</button><button className="primary" disabled={busy}>{busy?'저장 중…':'원비 저장'}</button></footer>
    </form></div>}
  </div>;
}
