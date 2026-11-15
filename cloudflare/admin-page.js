export const adminPage = `<!doctype html>
<html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>안내장 관리</title>
<style>
:root{font-family:system-ui,sans-serif;color:#172339;background:#f5f7fb}*{box-sizing:border-box}body{margin:0}main{max-width:900px;margin:auto;padding:24px 16px 64px}h1{font-size:1.7rem;margin:0 0 8px}h2{font-size:1.2rem;margin:0 0 16px}p{line-height:1.5}section{background:white;border:1px solid #dce3ee;border-radius:16px;padding:20px;margin-top:20px;box-shadow:0 3px 12px #1723390a}label{display:block;font-weight:700;margin:16px 0 6px}input{width:100%;font:inherit;padding:12px;border:1px solid #a8b6cb;border-radius:9px}input[type=file]{background:#f7f9fd}button{font:inherit;font-weight:700;border:0;border-radius:9px;padding:11px 15px;background:#174cc6;color:white;cursor:pointer}button:disabled{opacity:.55;cursor:wait}.secondary{background:#e8eefb;color:#173b89}.danger{background:#fff0f0;color:#a32020}.actions{display:flex;gap:8px;flex-wrap:wrap;margin-top:14px}.muted{color:#526178;font-size:.92rem}.result{overflow-wrap:anywhere;background:#eff6ff;padding:14px;border-radius:10px;margin-top:16px}.result a{color:#174cc6}.notice{border-top:1px solid #e2e8f1;padding:16px 0}.notice:first-child{border:0}.notice strong{font-size:1.1rem}.notice-link{display:block;margin-top:10px;overflow-wrap:anywhere;color:#174cc6}.status{margin-top:12px;min-height:1.5em}.error{color:#a32020}@media(max-width:550px){main{padding:16px 12px 48px}section{padding:16px}.actions button{flex:1}}
</style></head><body><main>
<h1>안내장 관리</h1><p class="muted">학생마다 파일을 하나씩 올리면 학부모에게 보낼 전용 URL이 생성됩니다. URL을 전달하기 전에 안내장 내용과 수신자를 직접 확인하세요.</p>
<section><h2>새 안내장 등록</h2><form id="upload-form">
<label for="student-name">학생 이름</label><input id="student-name" name="studentName" maxlength="80" autocomplete="off" required>
<label for="notice-file">안내장 사진 또는 PDF</label><input id="notice-file" name="file" type="file" accept="image/png,image/jpeg,application/pdf" required>
<p class="muted">PNG · JPG · PDF, 최대 10 MB. PC 원본은 원하는 시점에 직접 삭제하세요. 서버 복사본과 링크는 등록 후 30일에 만료됩니다.</p>
<p class="muted">큰 사진은 화면 열람용 JPG를 자동 생성합니다. 저장 버튼은 업로드한 원본 파일을 제공합니다.</p>
<button id="upload-button" type="submit">등록하고 URL 만들기</button></form><div id="upload-status" class="status" role="status"></div><div id="result"></div></section>
<section><h2>등록된 안내장</h2><p class="muted">학생 이름과 활성 URL은 이 관리 화면에만 표시됩니다. 링크를 폐기하면 해당 안내장이 목록에서 사라집니다. 기존 파일로 새 URL을 만들려면 폐기 전에 ‘새 URL 발급’을 누르세요.</p><div id="notices" aria-live="polite">불러오는 중…</div></section>
</main><script>
const form=document.querySelector('#upload-form'),status=document.querySelector('#upload-status'),result=document.querySelector('#result'),list=document.querySelector('#notices');
function message(target,value,isError=false){target.textContent=value;target.classList.toggle('error',isError)}
async function api(path,options){const response=await fetch(path,{cache:'no-store',...options});const body=await response.json();if(!response.ok)throw Error(body.error||'요청에 실패했습니다.');return {...body,serverTiming:response.headers.get('Server-Timing')}}
let directUploadEnabled=false;
api('/api/upload-config').then(config=>{directUploadEnabled=config.direct}).catch(()=>{});
async function directUpload(file,preview,studentName){
  const session=await api('/api/uploads',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({studentName,mimeType:file.type,size:file.size,previewSize:preview?.size||null})});
  async function put(target,blob){
    const response=await fetch(target.url,{method:'PUT',headers:target.headers,body:blob,credentials:'omit',referrerPolicy:'no-referrer'});
    if(!response.ok)throw Error('R2 파일 전송에 실패했습니다 ('+response.status+'). 잠시 후 다시 시도하세요.');
  }
  message(status,'원본과 열람용 이미지 전송 중…');
  await Promise.all([put(session.original,file),preview?put(session.preview,preview):null]);
  message(status,'파일 확인 및 URL 발급 중…');
  return api('/api/uploads/'+session.id+'/complete',{method:'POST'});
}
function timingDetail(header,totalMs){
  if(!header)return '';
  const phases=Object.fromEntries(header.split(',').map(part=>{const match=part.trim().match(/^(receive|validate|storage|database);dur=([0-9.]+)$/);return match?[match[1],Number(match[2])]:[]} ).filter(pair=>pair.length));
  if(!Number.isFinite(phases.storage)||!Number.isFinite(phases.database))return '';
  const seconds=value=>(value/1000).toFixed(1)+'초';
  const known=Object.values(phases).reduce((sum,value)=>sum+value,0);
  return ' (요청 수신 '+seconds(phases.receive||0)+' · 파일 확인 '+seconds(phases.validate||0)+
    ' · R2 저장 '+seconds(phases.storage)+' · URL 발급 '+seconds(phases.database)+
    ' · 기타 전송 '+seconds(Math.max(0,totalMs-known))+')';
}
async function makePreview(file){
  if(!file||!file.type.startsWith('image/')||file.size<1024*1024||typeof createImageBitmap!=='function')return null;
  let bitmap;
  try{
    bitmap=await createImageBitmap(file);
    const scale=Math.min(1,2000/bitmap.width,Math.sqrt(16000000/(bitmap.width*bitmap.height)));
    if(!Number.isFinite(scale)||scale<=0)return null;
    const canvas=document.createElement('canvas');
    canvas.width=Math.max(1,Math.round(bitmap.width*scale));
    canvas.height=Math.max(1,Math.round(bitmap.height*scale));
    const context=canvas.getContext('2d');
    if(!context)return null;
    context.fillStyle='#fff';
    context.fillRect(0,0,canvas.width,canvas.height);
    context.drawImage(bitmap,0,0,canvas.width,canvas.height);
    const blob=await new Promise(resolve=>canvas.toBlob(resolve,'image/jpeg',.85));
    return blob?.type==='image/jpeg'&&blob.size<file.size*.85&&blob.size<=3*1024*1024?blob:null;
  }catch{return null}finally{bitmap?.close()}
}
function showUrl(url,name){result.replaceChildren();const box=document.createElement('div');box.className='result';const title=document.createElement('strong');title.textContent=name+' 안내장 URL';const link=document.createElement('a');link.href=url;link.textContent=url;link.target='_blank';link.rel='noreferrer';const copy=document.createElement('button');copy.type='button';copy.className='secondary';copy.textContent='URL 복사';copy.onclick=async()=>{try{await navigator.clipboard.writeText(url);message(status,'URL을 복사했습니다.')}catch{message(status,'복사할 수 없습니다. URL을 직접 선택하세요.',true)}};box.append(title,document.createElement('br'),link,document.createElement('br'),copy);result.append(box)}
async function refresh(){try{const data=await api('/api/notices');list.replaceChildren();if(!data.notices.length){message(list,'등록된 안내장이 없습니다.');return}for(const notice of data.notices){const row=document.createElement('div');row.className='notice';const title=document.createElement('strong');title.textContent=notice.studentName||'이름 미등록';const meta=document.createElement('div');meta.className='muted';meta.textContent=new Date(notice.registeredAt).toLocaleString('ko-KR')+' 등록 · '+new Date(notice.expiresAt).toLocaleString('ko-KR')+' 만료 · '+(notice.active?'링크 활성':'링크 폐기');const actions=document.createElement('div');actions.className='actions';const revoke=document.createElement('button');revoke.className='danger';revoke.textContent='링크 폐기';revoke.disabled=!notice.active;revoke.onclick=async()=>{if(!confirm('이 안내장 링크를 즉시 폐기할까요?'))return;revoke.disabled=true;try{await api('/api/notices/'+notice.id+'/revoke',{method:'POST'});result.replaceChildren();message(status,'링크를 폐기했습니다.');await refresh()}catch(error){message(status,error.message,true);revoke.disabled=false}};const reissue=document.createElement('button');reissue.className='secondary';reissue.textContent='새 URL 발급';reissue.onclick=async()=>{if(!confirm('기존 링크가 있다면 즉시 폐기하고 새 URL을 발급할까요?'))return;reissue.disabled=true;try{const data=await api('/api/notices/'+notice.id+'/reissue',{method:'POST'});showUrl(data.url,notice.studentName||'안내장');message(status,'새 URL을 발급했습니다. 발송 전에 내용과 수신자를 확인하세요.');await refresh()}catch(error){message(status,error.message,true)}finally{reissue.disabled=false}};actions.append(revoke,reissue);row.append(title,meta);if(notice.url){const link=document.createElement('a');link.className='notice-link';link.href=notice.url;link.textContent=notice.url;link.target='_blank';link.rel='noreferrer';row.append(link);const copy=document.createElement('button');copy.className='secondary';copy.textContent='URL 복사';copy.onclick=async()=>{try{await navigator.clipboard.writeText(notice.url);message(status,'URL을 복사했습니다.')}catch{message(status,'복사할 수 없습니다. URL을 직접 선택하세요.',true)}};actions.prepend(copy)}else if(notice.active){const hint=document.createElement('p');hint.className='muted';hint.textContent='이전에 발급한 URL은 표시할 수 없습니다. 새 URL을 발급하세요.';row.append(hint)}row.append(actions);list.append(row)}}catch(error){message(list,error.message,true)}}
form.addEventListener('submit',async event=>{
  event.preventDefault();
  const button=document.querySelector('#upload-button');
  button.disabled=true;
  result.replaceChildren();
  message(status,'열람용 이미지 준비 중…');
  try{
    const dataToSend=new FormData(form);
    dataToSend.set('uploadVersion','preview-v1');
    const prepareStart=performance.now();
    const preview=await makePreview(dataToSend.get('file'));
    const prepareSeconds=((performance.now()-prepareStart)/1000).toFixed(1);
    if(preview)dataToSend.set('preview',preview,'preview.jpg');
    message(status,'등록 중…');
    const uploadStart=performance.now();
    const data=directUploadEnabled
      ?await directUpload(dataToSend.get('file'),preview,dataToSend.get('studentName'))
      :await api('/api/notices',{method:'POST',body:dataToSend});
    const uploadMs=performance.now()-uploadStart;
    const uploadSeconds=(uploadMs/1000).toFixed(1);
    showUrl(data.url,data.studentName);
    message(status,(preview?'열람용 이미지를 최적화해 등록했습니다. ':'원본으로 등록했습니다. ')+
      '이미지 준비 '+prepareSeconds+'초 · 전송·등록 '+uploadSeconds+'초'+(directUploadEnabled?' (R2 직접 업로드)':timingDetail(data.serverTiming,uploadMs))+
      '. URL을 보내기 전에 파일과 수신자를 확인하세요.');
    form.reset();
    await refresh();
  }catch(error){message(status,error.message,true)}finally{button.disabled=false}
});
refresh();
</script></body></html>`;
