// 가상 PDF를 코드로 생성한다. 외부 파일이나 학생 자료를 사용하지 않는다.
export function sampleMaterial(): Uint8Array {
  const content='BT /F1 24 Tf 60 730 Td (MIRAE ACADEMY - SAMPLE WORKSHEET) Tj ET\nBT /F1 14 Tf 60 680 Td (Demo material. No student information.) Tj ET\nBT /F1 18 Tf 60 610 Td (1. Explain your answer.) Tj ET\nBT /F1 18 Tf 60 460 Td (2. Review the lesson.) Tj ET\n';
  const objects=[
    '<< /Type /Catalog /Pages 2 0 R >>',
    '<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 5 0 R >> >> /Contents 4 0 R >>',
    `<< /Length ${content.length} >>\nstream\n${content}endstream`,
    '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>'
  ];
  let pdf='%PDF-1.4\n';const offsets=[0];
  objects.forEach((o,i)=>{offsets.push(pdf.length);pdf+=`${i+1} 0 obj\n${o}\nendobj\n`;});
  const xref=pdf.length;pdf+=`xref\n0 ${objects.length+1}\n0000000000 65535 f \n`;
  offsets.slice(1).forEach(o=>{pdf+=`${String(o).padStart(10,'0')} 00000 n \n`;});
  pdf+=`trailer\n<< /Size ${objects.length+1} /Root 1 0 R >>\nstartxref\n${xref}\n%%EOF\n`;
  return new TextEncoder().encode(pdf);
}
