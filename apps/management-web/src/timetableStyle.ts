export const timetableColors=[
  {value:'#f9cb9c',label:'연한 주황'}, {value:'#f6b26b',label:'주황'},
  {value:'#fff2cc',label:'연한 노랑'}, {value:'#ffe599',label:'노랑'}, {value:'#ffd966',label:'진한 노랑'},
  {value:'#cfe2f3',label:'연한 하늘'}, {value:'#c9daf8',label:'연한 파랑'}, {value:'#6fa8dc',label:'파랑'}, {value:'#4a86e8',label:'진한 파랑'},
  {value:'#d9d2e9',label:'연한 보라'}, {value:'#b4a7d6',label:'보라'},
  {value:'#ead1dc',label:'연한 분홍'}, {value:'#d5a6bd',label:'분홍'}, {value:'#c27ba0',label:'진한 분홍'}, {value:'#fff0f5',label:'옅은 분홍'},
  {value:'#d9ead3',label:'연한 초록'}, {value:'#b6d7a8',label:'초록'}, {value:'#93c47d',label:'진한 초록'},
  {value:'#a2c4c9',label:'청록'}, {value:'#d0e0e3',label:'연한 청록'},
  {value:'#dd7e6b',label:'진한 살구'}, {value:'#ea9999',label:'살구'}, {value:'#d9e2f3',label:'연한 남색'},
];
export function defaultLessonColor(subject:string,sector:string){
  if(subject==='수학')return sector==='민성T'?'#ffe599':'#cfe2f3';
  return subject==='국어'?(sector==='국어클'?'#ead1dc':'#d9d2e9'):subject==='영어'?'#d9ead3':'#ea9999';
}
export type WeeklyColumn={label:string;sector:string|null};
export type WeeklyDay={day:number;columns:WeeklyColumn[]};
