import React, {useEffect, useState} from 'react';
import {createRoot} from 'react-dom/client';
import './styles.css';
type Student={id:string;academyId:string;name:string;grade:string;subject:string;day:number;start:string;end:string;monthlyFee:number};
type Account={id:string;name:string;role:string;academyId:string|null};
type Academy={id:string;name:string};
const days=['월','화','수','목','금'];
const slots=Array.from({length:14},(_,i)=>`${String(14+Math.floor(i/2)).padStart(2,'0')}:${i%2?'30':'00'}`);
const money=(n:number)=>n.toLocaleString('ko-KR')+'원';
function App(){
 const [account,setAccount]=useState('owner'),[accounts,setAccounts]=useState<Account[]>([]);
 const [academy,setAcademy]=useState('a'),[academies,setAcademies]=useState<Academy[]>([]);
 const [students,setStudents]=useState<Student[]>([]),[tab,setTab]=useState('시간표');
 const [selected,setSelected]=useState(''),[query,setQuery]=useState(''),[form,setForm]=useState(false);
 const [error,setError]=useState(''),[busy,setBusy]=useState(false),[loading,setLoading]=useState(true),[notice,setNotice]=useState('');
 async function api(path:string,init:RequestInit={},identity=account){
   const r=await fetch('/api'+path,{...init,headers:{'Content-Type':'application/json','X-Demo-Account':identity}});
   if(!r.ok) throw new Error(r.status===403?'이 작업을 수행할 권한이 없습니다.':'요청을 완료하지 못했습니다. 서버와 입력값을 확인해 주세요.');
   return r.json();
 }
 useEffect(()=>{let active=true;setLoading(true);setError('');setStudents([]);setSelected('');
   (async()=>{const [acc,acs]=await Promise.all([api('/demo-accounts'),api('/academies')]);
     if(!active)return;setAccounts(acc);setAcademies(acs);
     const target=acs.some((a:Academy)=>a.id===academy)?academy:acs[0].id;
     if(target!==academy){setAcademy(target);return;}
     const data=await api(`/academies/${target}/students`);if(active)setStudents(data);
   })().catch(e=>{if(active)setError(e.message)}).finally(()=>{if(active)setLoading(false)});
   return()=>{active=false};
 },[account,academy]);
 const current=accounts.find(a=>a.id===account),visible=students.filter(s=>(!selected||s.id===selected));
 async function register(e:React.FormEvent<HTMLFormElement>){e.preventDefault();const f=new FormData(e.currentTarget);setBusy(true);setError('');
   try{const data=await api(`/academies/${academy}/students`,{method:'POST',body:JSON.stringify({name:f.get('name'),grade:f.get('grade'),subject:f.get('subject'),day:Number(f.get('day')),start:f.get('start'),end:f.get('end'),monthlyFee:Number(f.get('fee'))})});
     setStudents(s=>[...s,data]);setForm(false);setNotice('학생과 수강 시간을 등록했습니다. 시간표에 바로 반영됐어요.');
   }catch(e){setError((e as Error).message)}finally{setBusy(false)}
 }
 return <div className="shell"><aside><div className="brand"><b>m<span>·</span></b><div>미래학원<small>ACADEMY WORKSPACE</small></div></div><p className="nav-label">학원 운영</p><nav>{['시간표','학생 관리','청구 초안'].map(t=><button className={tab===t?'active':''} onClick={()=>setTab(t)} key={t}>{t==='시간표'?'▦':t==='학생 관리'?'◉':'▤'}　{t}</button>)}</nav><div className="aside-bottom"><strong>작게 시작하는 변화</strong><p>학생 정보와 수업 일정을<br/>하나의 공간에서.</p><span>가상 자료 데모</span></div></aside>
 <main><header><span>워크스페이스 / {tab}</span><label>가상 계정 <select value={account} onChange={e=>{setForm(false);setAccount(e.target.value);setNotice('')}}>{accounts.map(a=><option key={a.id} value={a.id}>{a.name}</option>)}</select></label></header>
 <section className="content"><div className="intro"><div><p className="eyebrow">MIRAE ACADEMY</p><h1>{tab}</h1><p>한눈에 확인하고, 간편하게 관리하세요.</p></div><select aria-label="학원 선택" value={academy} disabled={loading} onChange={e=>{setForm(false);setNotice('');setAcademy(e.target.value)}}>{academies.map(a=><option key={a.id} value={a.id}>{a.name}</option>)}</select></div>
 <div className="demo-note">가상 데이터로 동작을 확인하는 로컬 데모입니다. 계정 선택은 실제 로그인이 아니며, 서버 재시작 시 등록 내용이 초기화됩니다.</div>
 {error&&<div role="alert" className="error">{error}</div>}{notice&&<div role="status" className="success">{notice}</div>}
 <div className="stats"><article><span>등록 학생</span><strong>{loading?'—':students.length}<small>명</small></strong></article><article><span>운영 과목</span><strong>{loading?'—':new Set(students.map(s=>s.subject)).size}<small>개</small></strong></article><article><span>월 원비 합계 · 가상 요금</span><strong className="fee">{loading?'—':money(students.reduce((n,s)=>n+s.monthlyFee,0))}</strong></article></div>
 <section className="panel"><div className="panel-head"><div><h2>{tab==='시간표'?'정규 수업 시간표':tab}</h2><p>{tab==='시간표'?'30분 단위 · 학생별 시작과 종료 시간 반영':tab==='학생 관리'?'학생 등록 한 번으로 시간표까지 연결됩니다.':'정기 월 원비만 표시한 검토용 초안입니다. 실제 청구는 발송되지 않습니다.'}</p></div>{current?.role!=='TEACHER'&&<button className="primary" disabled={loading} onClick={()=>{setForm(true);setError('')}}>＋ 학생 등록</button>}</div>
 {tab==='시간표'?<><div className="toolbar"><span className="pill">주간 반복 일정</span><label>학생별 보기 <select value={selected} onChange={e=>setSelected(e.target.value)}><option value="">전체 학생</option>{students.map(s=><option value={s.id} key={s.id}>{s.name}</option>)}</select></label></div><div className="grid-scroll"><div className="schedule"><div className="corner">시간</div>{days.map(d=><div className="day" key={d}>{d}요일</div>)}{slots.map(time=><React.Fragment key={time}><div className="time">{time}</div>{days.map((_,i)=>{const list=visible.filter(s=>s.day===i+1&&s.start<=time&&s.end>time);return <div className={'cell '+(list.length?'filled':'')} key={i}>{list.length>0&&<><strong>{[...new Set(list.map(s=>s.subject))].join(' · ')} <em>{list.length}명</em></strong><div>{list.map(s=><span title={`${s.name} ${s.start}–${s.end}`} key={s.id}>{s.name} <small>{s.start}–{s.end}</small></span>)}</div></>}</div>})}</React.Fragment>)}</div></div><p className="footnote">같은 반이라도 참여하는 시간에만 표시됩니다. 가상 A학원 화요일: 14:30에는 5명, 15:00에는 6명, 18:00에는 1명.</p></>:<><div className="toolbar"><input placeholder="학생 이름 검색" aria-label="학생 이름 검색" value={query} onChange={e=>setQuery(e.target.value)}/><span className="muted">{current?.role==='TEACHER'?'가상 선생님은 조회 전용입니다.':'등록한 수강 일정이 모든 화면에 반영됩니다.'}</span></div><div className="table-scroll"><table><thead><tr><th>학생</th><th>학년</th><th>과목</th><th>수업 일정</th>{tab==='청구 초안'&&<th>정기 월 원비</th>}</tr></thead><tbody>{students.filter(s=>s.name.includes(query)).map(s=><tr key={s.id}><td><b>{s.name}</b></td><td>{s.grade}</td><td><span className="pill">{s.subject}</span></td><td>{days[s.day-1]} {s.start}–{s.end}</td>{tab==='청구 초안'&&<td>{money(s.monthlyFee)}</td>}</tr>)}</tbody></table>{!loading&&!students.filter(s=>s.name.includes(query)).length&&<p className="empty">표시할 학생이 없습니다.</p>}</div></>}
 </section><p className="footnote">학원명·학생·금액은 모두 데모용입니다. 원장만 두 학원을 선택할 수 있습니다.</p></section></main>
 {form&&<div className="overlay"><form className="dialog" onSubmit={register}><h2>학생과 수강 등록</h2><p>가상 자료만 입력해 주세요. 한 개의 주간 수업을 등록합니다.</p><label>학생 이름<input name="name" required maxLength={30} placeholder="가상학생 9"/></label><div className="two"><label>학년<input name="grade" required maxLength={30} placeholder="고1"/></label><label>과목<select name="subject"><option>국어</option><option>수학</option><option>영어</option></select></label></div><label>요일<select name="day">{days.map((d,i)=><option key={d} value={i+1}>{d}요일</option>)}</select></label><div className="two"><label>시작<select name="start" defaultValue="14:30">{slots.map(s=><option key={s}>{s}</option>)}</select></label><label>종료<select name="end" defaultValue="18:00">{[...slots.slice(1),'21:00'].map(s=><option key={s}>{s}</option>)}</select></label></div><label>가상 월 원비 (원)<input name="fee" type="number" min="0" max="1000000" defaultValue="360000" required/></label>{error&&<p role="alert" className="error">{error}</p>}<footer><button type="button" disabled={busy} onClick={()=>setForm(false)}>취소</button><button className="primary" disabled={busy}>{busy?'등록 중…':'등록하고 시간표 반영'}</button></footer></form></div>}</div>
}
createRoot(document.getElementById('root')!).render(<App/>);
