import {useEffect,useRef,useState} from 'react';
import {menuOrderKey,moveMenuItem,normalizeMenuOrder} from './menuOrder';
export function PersonalNavigation({account,items,active,onSelect}:{account:string;items:string[];active:string;onSelect:(item:string)=>void}){
 const key=menuOrderKey(account);
 const [order,setOrder]=useState(()=>{try{return normalizeMenuOrder(JSON.parse(localStorage.getItem(key)||'null'),items);}catch{return [...items];}});
 const [editing,setEditing]=useState(false),[dragging,setDragging]=useState(''),[over,setOver]=useState<{item:string;after:boolean}|null>(null),[status,setStatus]=useState('');
 const source=useRef('');const handles=useRef(new Map<string,HTMLButtonElement>());
 const visible=normalizeMenuOrder(order,items);
 useEffect(()=>{const changed=(event:StorageEvent)=>{if(event.key===key||event.key===null){try{setOrder(normalizeMenuOrder(JSON.parse(event.newValue||'null'),items));}catch{setOrder([...items]);}}};window.addEventListener('storage',changed);return()=>window.removeEventListener('storage',changed);},[key,items.join('|')]);
 function save(next:string[],message:string){setOrder(next);try{localStorage.setItem(key,JSON.stringify(next));setStatus(message+' · 이 브라우저에 저장했습니다.');}catch{setStatus(message+' · 브라우저 저장이 차단돼 이번 화면에서만 유지됩니다.');}}
 function step(item:string,direction:number){const index=visible.indexOf(item),target=visible[index+direction];if(!target)return;save(moveMenuItem(visible,item,target,direction>0),item+' 메뉴를 '+(direction<0?'앞':'뒤')+'으로 옮겼습니다.');}
 function finish(){source.current='';setDragging('');setOver(null);}
 return <div className="personal-navigation"><div className="nav-order-toolbar"><span>학원 운영</span><button type="button" aria-label="메뉴 순서 편집" aria-pressed={editing} onClick={()=>setEditing(!editing)}>{editing?'완료':'순서 편집'}</button></div>{editing&&<div className="nav-order-help"><p>손잡이를 끌거나 화살표로 이동하세요. 손잡이에 초점을 둔 뒤 방향키로도 바꿀 수 있습니다.</p><button type="button" onClick={()=>save([...items],'기본 메뉴 순서로 되돌렸습니다.')}>기본 순서</button></div>}<nav className="personal-nav" aria-label="학원 운영 메뉴">{visible.map((item,index)=><div className={'personal-nav-item'+(dragging===item?' nav-dragging':'')+(over?.item===item?(over.after?' nav-drop-after':' nav-drop-before'):'')} key={item}
 onDragOver={event=>{if(!source.current||source.current===item)return;event.preventDefault();event.dataTransfer.dropEffect='move';const rect=event.currentTarget.getBoundingClientRect();const horizontal=window.matchMedia('(max-width:640px)').matches;setOver({item,after:horizontal?event.clientX>rect.left+rect.width/2:event.clientY>rect.top+rect.height/2});}}
 onDrop={event=>{event.preventDefault();if(source.current&&over?.item===item)save(moveMenuItem(visible,source.current,item,over.after),source.current+' 메뉴 순서를 바꿨습니다.');finish();}}>
 <button type="button" className={'nav-drag-handle'+(active===item?' active-handle':'')} draggable aria-label={item+' 순서 이동'} title="끌어서 이동 · 방향키로도 이동 가능" ref={element=>{if(element)handles.current.set(item,element);else handles.current.delete(item);}}
 onDragStart={event=>{source.current=item;setDragging(item);event.dataTransfer.effectAllowed='move';event.dataTransfer.setData('text/plain',item);}} onDragEnd={finish}
 onKeyDown={event=>{if(['ArrowUp','ArrowLeft','ArrowDown','ArrowRight'].includes(event.key)){event.preventDefault();step(item,event.key==='ArrowUp'||event.key==='ArrowLeft'?-1:1);requestAnimationFrame(()=>handles.current.get(item)?.focus());}}}>⠿</button>
 <button type="button" className={'nav-page'+(active===item?' active':'')} aria-current={active===item?'page':undefined} onClick={()=>onSelect(item)}>{item}</button>
 {editing&&<span className="nav-order-arrows"><button type="button" aria-label={item+' 앞으로 이동'} disabled={index===0} onClick={()=>step(item,-1)}>↑</button><button type="button" aria-label={item+' 뒤로 이동'} disabled={index===visible.length-1} onClick={()=>step(item,1)}>↓</button></span>}
 </div>)}</nav><span className="nav-order-status" role="status">{status}</span></div>;
}
