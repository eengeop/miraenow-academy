import {useState,type FormEvent} from 'react';
export type ContactFields={studentPhone:string;parentPhone:string;notes:string;school?:string};
export function ContactInputs({values}:{values?:ContactFields}){
  return <><div className="two"><label>학생 연락처<input name="studentPhone" type="tel" maxLength={25} defaultValue={values?.studentPhone??''} placeholder="선택 입력"/></label><label>학부모 연락처<input name="parentPhone" type="tel" maxLength={25} defaultValue={values?.parentPhone??''} placeholder="선택 입력"/></label></div><label>비고<textarea name="notes" maxLength={1000} defaultValue={values?.notes??''} placeholder="형제·자매 관계, 전달 사항 등"/></label></>;
}
export function StudentContactDialog({student,onClose,onSave}:{student:ContactFields&{name:string};onClose:()=>void;onSave:(input:ContactFields)=>Promise<void>}){
  const [busy,setBusy]=useState(false),[error,setError]=useState('');
  async function save(e:FormEvent<HTMLFormElement>){e.preventDefault();setBusy(true);setError('');const f=new FormData(e.currentTarget);try{await onSave({studentPhone:String(f.get('studentPhone')).trim(),parentPhone:String(f.get('parentPhone')).trim(),notes:String(f.get('notes')).trim(),school:String(f.get('school')).trim()});onClose();}catch(e){setError((e as Error).message);}finally{setBusy(false);}}
  return <div className="overlay"><form className="dialog" role="dialog" aria-modal="true" aria-label="학생 연락처·비고 수정" onSubmit={save}><h2>{student.name} 정보 수정</h2><label>학교명<input name="school" maxLength={30} defaultValue={student.school??''} placeholder="진학 학교 미정이면 비워두세요"/></label><ContactInputs values={student}/>{error&&<p role="alert" className="error">{error}</p>}<footer><button type="button" disabled={busy} onClick={onClose}>취소</button><button className="primary" disabled={busy}>정보 저장</button></footer></form></div>;
}
