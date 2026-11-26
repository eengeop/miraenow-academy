// Supabase uses email identifiers internally. No email delivery or email signup is used.
export async function staffLoginAddress(username){
 const name=username.normalize('NFKC').trim().toLowerCase();
 if(!/^[가-힣a-z0-9._-]{2,30}$/.test(name))throw new Error('아이디는 한글·영문·숫자와 . _ -를 사용해 2~30자로 입력하세요.');
 const digest=await globalThis.crypto.subtle.digest('SHA-256',new TextEncoder().encode('miraenow-staff-v1:'+name));
 return Array.from(new Uint8Array(digest),byte=>byte.toString(16).padStart(2,'0')).join('')+'@staff.miraenow.invalid';
}
