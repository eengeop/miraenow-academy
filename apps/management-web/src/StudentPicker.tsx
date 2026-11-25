import {studentLabel} from './studentLabel';
import {useEffect, useRef, useState,useId} from 'react';

type StudentOption = {id:string; name:string; school:string; grade:string};

export function StudentPicker({students, value, onChange,label='학생별 보기',searchLabel='시간표 학생 검색',allowAll=true}: {
  students:StudentOption[]; value:string; onChange:(id:string)=>void;label?:string;searchLabel?:string;allowAll?:boolean;
}) {
  const uid=useId();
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
    if(e.key==='Escape'){e.stopPropagation();setOpen(false);trigger.current?.focus();}
  }}>
    <span id={uid+'-label'}>{label}</span>
    <button ref={trigger} aria-labelledby={uid+'-label '+uid+'-value'} aria-expanded={open}
      aria-controls={uid+'-menu'} onClick={()=>{setOpen(!open);setQuery('');}}>
      <span id={uid+'-value'}>{selected?.name||(allowAll?'전체 학생':'학생 선택')}</span> ▾
    </button>
    {open&&<div className="student-picker-menu" id={uid+'-menu'}>
      <input autoFocus aria-label={searchLabel} placeholder="학생 이름 또는 학교 검색" value={query} onChange={e=>setQuery(e.target.value)}/>
      <div className="picker-results">
        {allowAll&&<button className={!value?'picked':''} onClick={()=>choose('')}>전체 학생</button>}
        {results.map(s=><button className={value===s.id?'picked':''} key={s.id} onClick={()=>choose(s.id)}>
          <strong>{s.name}</strong><small>{studentLabel(s)}</small>
        </button>)}
        {!results.length&&<p>검색 결과가 없습니다.</p>}
      </div>
      <span className="picker-count" role="status">검색 결과 {results.length}명</span>
    </div>}
  </div>;
}
