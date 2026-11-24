import {useEffect,useRef,useState} from 'react';
import {getDocument,GlobalWorkerOptions} from 'pdfjs-dist';
import workerUrl from 'pdfjs-dist/build/pdf.worker.min.mjs?url';
import {sampleMaterial} from './sampleMaterial';
GlobalWorkerOptions.workerSrc=workerUrl;

export default function PdfPreview({onClose}:{onClose:()=>void}) {
  const container=useRef<HTMLDivElement>(null),closeButton=useRef<HTMLButtonElement>(null);
  const [status,setStatus]=useState('PDF를 불러오는 중입니다.'),[ready,setReady]=useState(false),[downloadUrl,setDownloadUrl]=useState('');
  useEffect(()=>{const url=URL.createObjectURL(new Blob([new Uint8Array(sampleMaterial()).buffer],{type:'application/pdf'}));setDownloadUrl(url);return()=>URL.revokeObjectURL(url);},[]);
  useEffect(()=>{
    let disposed=false;
    closeButton.current?.focus();
    const task=getDocument({data:sampleMaterial(),useSystemFonts:true});
    (async()=>{
      const pdf=await task.promise;
      for(let n=1;n<=pdf.numPages;n++){
        const page=await pdf.getPage(n);if(disposed||!container.current)return;
        const natural=page.getViewport({scale:1});
        const width=Math.max(240,Math.min(container.current.clientWidth-24,900));
        const viewport=page.getViewport({scale:width/natural.width*Math.min(devicePixelRatio||1,2)});
        const canvas=document.createElement('canvas');canvas.width=Math.ceil(viewport.width);canvas.height=Math.ceil(viewport.height);
        canvas.setAttribute('aria-label',`PDF ${n}페이지`);canvas.setAttribute('role','img');
        container.current.append(canvas);
        await page.render({canvas,canvasContext:canvas.getContext('2d')!,viewport}).promise;
      }
      if(!disposed){setStatus(`${pdf.numPages}페이지 · 가상 학습지`);setReady(true);}
    })().catch(()=>{if(!disposed)setStatus('PDF를 표시하지 못했습니다. 닫은 뒤 다시 열어 주세요.');});
    return()=>{disposed=true;void task.destroy();container.current?.replaceChildren();};
  },[]);
  return <div className="overlay pdf-overlay" onKeyDown={e=>{if(e.key==='Escape')onClose();}}>
    <section className="pdf-dialog" role="dialog" aria-modal="true" aria-label="학습 자료 PDF 미리보기">
      <header><div><strong>샘플 학습지.pdf</strong><p role="status">{status}</p></div><div className="pdf-actions"><button disabled={!ready} onClick={()=>window.print()}>인쇄</button><a className="download-button" href={downloadUrl||undefined} download="sample-worksheet.pdf" aria-disabled={!downloadUrl}>다운로드</a><button ref={closeButton} onClick={onClose}>닫기</button></div></header>
      <div className="pdf-pages" ref={container}/>
    </section>
  </div>;
}
