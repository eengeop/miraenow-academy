# 학생별 웹 업로드

운영자 화면은 공개 뷰어와 분리된 `miraenow-admin` Worker다. 운영자가 학생 이름과 PNG·JPG·PDF(최대 10 MB)를 하나씩 등록하면, 각 파일은 비공개 R2에 저장되고 학생마다 무작위 URL이 생성된다. D1의 학생 이름은 관리 목록에만 표시하고 학부모 URL·파일명에는 넣지 않는다. URL 원문은 생성 직후에만 표시하며 D1에는 해시만 보관한다.

운영자는 URL을 복사하기 전에 파일 내용과 학부모 수신자를 대조하고 직접 전달한다. 오발송 시 관리 화면에서 링크를 폐기한 뒤, 올바른 수신자를 확인하고 새 URL을 발급한다. 서버 복사본과 링크는 등록일부터 30일 후 열람 차단되고 기존 예약 작업에서 삭제된다. PC 원본은 운영자가 필요한 시점에 직접 삭제한다.

## 배포 순서

1. `cloudflare/migrations/001_student_name.sql`을 **운영 후보 D1에 한 번만** 적용한다. 새 D1은 `cloudflare/schema.sql`로 생성한다. 기존 D1에 `schema.sql`을 재적용해도 새 열은 생기지 않는다.
2. Cloudflare Access에서 `miraenow-admin` Worker 전체를 보호하는 self-hosted 앱과 계정 소유자만 허용하는 정책을 설정한다. 학부모 뷰어 Worker에는 이 정책을 적용하지 않는다.
3. `wrangler deploy --config wrangler.admin.jsonc`로 배포한다. 이 Worker에는 Static Assets 바인딩을 추가하지 않는다. 바인딩이 있으면 `context.access`가 Worker로 전달되지 않는다.
4. 인증 없는 접속이 거부되는지 확인한 다음, 가상 학생 3건으로 업로드→서로 다른 URL→폐기·재발급→30일 만료를 검증한다. 실제 학생 자료는 이 검증이 끝나기 전까지 업로드하지 않는다.

Access 애플리케이션이 아직 없으면 모든 경로가 403을 반환한다. 공개 부모 링크는 별도 `miraenow-notices` Worker에서 동작한다. [Cloudflare Workers Access 문서](https://developers.cloudflare.com/workers/configuration/cloudflare-access/)
