export function weekdayRange(start:number|null,end:number|null):number[]{
  if(start===null)return [1,2,3,4,5,6,7];
  if(end===null)return [start];
  return Array.from({length:(end-start+7)%7+1},(_,index)=>(start-1+index)%7+1);
}
