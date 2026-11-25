import {useEffect,useRef,useState} from 'react';
import type {ScheduledLesson,ScheduleStudent} from './Timetable';
import {StudentPicker} from './StudentPicker';
import {personalTimetableLayout} from './personalTimetableLayout';
const days=['월','화','수','목','금','토','일'];
const clock=(minute:number)=>`${String(Math.floor(minute/60)).padStart(2,'0')}:${String(minute%60).padStart(2,'0')}`;
export function PersonalTimetable({students,lessons,title,initialStudent,onClose}:{students:ScheduleStudent[];lessons:ScheduledLesson[];title:string;initialStudent:string;onClose:()=>void}){
  const [studentId,setStudentId]=useState(initialStudent||students[0]?.id||'');
  const canvas=useRef<HTMLCanvasElement>(null);
  const [imageUrl,setImageUrl]=useState('');
  const close=useRef<HTMLButtonElement>(null);
  useEffect(()=>{
    const previous=document.body.style.overflow,focus=document.activeElement as HTMLElement|null;
    document.body.style.overflow='hidden';close.current?.focus();
    const escape=(event:KeyboardEvent)=>{if(event.key==='Escape'&&!(event.target as HTMLElement).closest('.student-picker-menu')){event.stopPropagation();onClose();}};
    document.addEventListener('keydown',escape,true);
    return()=>{document.body.style.overflow=previous;document.removeEventListener('keydown',escape,true);focus?.focus();};
  },[]);
  const student=students.find(item=>item.id===studentId);
  const layout=personalTimetableLayout(lessons,studentId);
  useEffect(()=>{
    setImageUrl('');
    if(!canvas.current||!student||!layout.lessons.length)return;
    const width=Math.max(480,150+layout.days.length*145),rowHeight=48,top=135,left=112;
    const height=top+(layout.end-layout.start)/30*rowHeight+55;
    const surface=canvas.current;surface.width=width*2;surface.height=height*2;
    const ctx=surface.getContext('2d');if(!ctx)return;ctx.scale(2,2);
    ctx.fillStyle='#fff';ctx.fillRect(0,0,width,height);
    ctx.fillStyle='#ff9dcc';ctx.fillRect(16,16,width-32,76);
    ctx.textAlign='center';ctx.fillStyle='#222';ctx.font='bold 20px "Malgun Gothic",sans-serif';ctx.fillText(title,width/2,45,width-50);
    ctx.font='bold 19px "Malgun Gothic",sans-serif';ctx.fillText(student.name+' · 미래학원 시간표',width/2,76,width-50);
    const colWidth=(width-left-20)/layout.days.length;
    ctx.font='bold 15px "Malgun Gothic",sans-serif';layout.days.forEach((day,index)=>ctx.fillText(days[day-1]+'요일',left+(index+.5)*colWidth,119));
    for(let minute=layout.start;minute<layout.end;minute+=30){
      const y=top+(minute-layout.start)/30*rowHeight;
      ctx.fillStyle='#606777';ctx.font='12px "Malgun Gothic",sans-serif';ctx.textAlign='left';ctx.fillText(clock(minute)+'–'+clock(minute+30),16,y+26);
      ctx.strokeStyle='#eef0f5';ctx.beginPath();ctx.moveTo(left,y);ctx.lineTo(width-20,y);ctx.stroke();
    }
    layout.lessons.forEach(lesson=>{
      const x=left+layout.days.indexOf(lesson.day)*colWidth+3,y=top+lesson.offset/30*rowHeight,h=lesson.duration/30*rowHeight;
      ctx.fillStyle=lesson.sector==='국어클'?'#94cf4e':lesson.subject==='수학'?'#f5f0a4':lesson.subject==='국어'?'#f8c8ae':lesson.subject==='영어'?'#cfe2f3':'#d9d2e9';
      ctx.fillRect(x,y,colWidth-6,h-2);ctx.fillStyle='#171717';ctx.textAlign='center';
      const label=lesson.sector==='국어클'?'국어 클리닉':lesson.sector==='국어정'?'국어 정규':lesson.sector==='영어듣기'?'영어 듣기':lesson.subject;
      ctx.save();ctx.beginPath();ctx.rect(x,y,colWidth-6,h-2);ctx.clip();
      ctx.font='bold 15px "Malgun Gothic",sans-serif';ctx.fillText(label,x+(colWidth-6)/2,y+h/2-2,Math.max(10,colWidth-15));
      ctx.font='11px "Malgun Gothic",sans-serif';ctx.fillText(lesson.start+'–'+lesson.end,x+(colWidth-6)/2,y+h/2+19,Math.max(10,colWidth-15));ctx.restore();
    });
    ctx.textAlign='center';ctx.fillStyle='#727b8e';ctx.font='11px "Malgun Gothic",sans-serif';ctx.fillText('배정된 정규 일정 기준 · 변경된 일정은 학원에 확인해 주세요.',width/2,height-18);
    let active=true,url='';
    surface.toBlob(blob=>{if(!blob||!active)return;url=URL.createObjectURL(blob);setImageUrl(url);},'image/png');
    return()=>{active=false;if(url)URL.revokeObjectURL(url);};
  },[studentId,students,lessons,title]);

  return <div className="overlay personal-overlay"><section className="personal-timetable-dialog" role="dialog" aria-modal="true" aria-label="학부모 전달용 개인 시간표" onKeyDown={event=>{
    if(event.key!=='Tab')return;
    const controls=event.currentTarget.querySelectorAll<HTMLElement>('button:not(:disabled),select,input,a[href]');
    const first=controls[0],last=controls[controls.length-1];
    if(event.shiftKey&&document.activeElement===first){event.preventDefault();last?.focus();}
    else if(!event.shiftKey&&document.activeElement===last){event.preventDefault();first?.focus();}
  }}><div className="personal-controls"><div><h2>학부모 전달용 개인 시간표</h2><p>선택한 학생의 수업만 자동으로 담습니다.</p></div><button ref={close} onClick={onClose}>닫기</button><StudentPicker students={students} value={studentId} label="학생 찾기" searchLabel="개인 시간표 학생 검색" allowAll={false} onChange={value=>{setImageUrl('');setStudentId(value);}}/><a className="download-button" href={imageUrl||undefined} download={`${title}-${student?.name||'학생'}.png`} aria-disabled={!imageUrl} onClick={event=>{if(!imageUrl)event.preventDefault();}}>이미지 저장</a><button disabled={!imageUrl} onClick={()=>window.print()}>인쇄·PDF 저장</button></div><div className="personal-sheet">{layout.lessons.length?<canvas ref={canvas} style={{maxWidth:Math.max(480,150+layout.days.length*145)}} aria-label={`${student?.name} ${title} 개인 시간표`}/>:<p className="empty">이 학생에게 배정된 수업이 없습니다.</p>}</div></section></div>;
}
