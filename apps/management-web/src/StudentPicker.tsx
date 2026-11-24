import {studentLabel} from './studentLabel';
import {useEffect, useRef, useState} from 'react';

type StudentOption = {id:string; name:string; school:string; grade:string};

export function StudentPicker({students, value, onChange}: {
  students:StudentOption[]; value:string; onChange:(id:string)=>void;
}) {
  const [open,setOpen]=useState(false);
  const [query,setQuery]=useState('');
  const container=useRef<HTMLDivElement>(null);
  const trigger=useRef<HTMLButtonElement>(null);
  const selected=students.find(s=>s.id===value);
  const results=students.filter(s=>`${s.name} ${studentLabel(s)} ${s.grade}`.replace(/\s/g,'').includes(query.replace(/\s/g,'')));
  useEffect(()=>{
    if(!open)return;
    function close(event:PointerEvent) {
      if(!container.current?.contains(event.target as Node))setOpen(false);
    }
    document.addEventListener('pointerdown',close);
    return()=>document.removeEventListener('pointerdown',close);
  },[open]);
  function choose(id:string){onChange(id);setOpen(false);setQuery('');trigger.current?.focus();}
  return <div className="student-picker" ref={container} onKeyDown={e=>{
    if(e.key==='Escape'){setOpen(false);trigger.current?.focus();}
  }}>
    <span id="student-picker-label">학생별 보기</span>
    <button ref={trigger} aria-labelledby="student-picker-label student-picker-value" aria-expanded={open}
      aria-controls="student-picker-menu" onClick={()=>{setOpen(!open);setQuery('');}}>
      <span id="student-picker-value">{selected?.name||'전체 학생'}</span> ▾
    </button>
    {open&&<div className="student-picker-menu" id="student-picker-menu">
      <input autoFocus aria-label="시간표 학생 검색" placeholder="학생 이름 또는 학교 검색" value={query} onChange={e=>setQuery(e.target.value)}/>
      <div className="picker-results">
        <button className={!value?'picked':''} onClick={()=>choose('')}>전체 학생</button>
        {results.map(s=><button className={value===s.id?'picked':''} key={s.id} onClick={()=>choose(s.id)}>
          <strong>{s.name}</strong><small>{studentLabel(s)}</small>
        </button>)}
        {!results.length&&<p>검색 결과가 없습니다.</p>}
      </div>
      <span className="picker-count" role="status">검색 결과 {results.length}명</span>
    </div>}
  </div>;
}
