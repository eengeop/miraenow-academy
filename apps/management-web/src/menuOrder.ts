// Saved order never grants access: only the caller's allowed menu items survive.
export function normalizeMenuOrder(saved:unknown,allowed:string[]):string[]{
 const items=Array.isArray(saved)?saved:[];
 return [...new Set([...items.filter((item):item is string=>typeof item==='string'&&allowed.includes(item)),...allowed])];
}
export function moveMenuItem(order:string[],source:string,target:string,after=false):string[]{
 if(source===target||!order.includes(source)||!order.includes(target))return order;
 const remaining=order.filter(item=>item!==source);
 remaining.splice(remaining.indexOf(target)+(after?1:0),0,source);return remaining;
}
export const menuOrderKey=(account:string)=>'miraenow:menu-order:v1:'+encodeURIComponent(account);
