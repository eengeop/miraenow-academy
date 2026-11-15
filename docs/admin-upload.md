# 학생별 웹 업로드

운영자 화면은 공개 뷰어와 분리된 `miraenow-admin` Worker다. 운영자가 학생 이름과 PNG·JPG·PDF(최대 10 MB)를 하나씩 등록하면, 각 파일은 비공개 R2에 저장되고 학생마다 무작위 URL이 생성된다. D1의 학생 이름은 관리 목록에만 표시하고 학부모 URL·파일명에는 넣지 않는다. 활성 URL은 운영자 목록에서 다시 확인·복사할 수 있다.

URL 원문은 D1에 저장하지 않는다. D1에는 링크 해시와 안내장별 난수만 저장하고, 운영자 Worker의 Cloudflare Secret `LINK_DERIVATION_KEY`로 활성 URL을 다시 계산한다. Access로 인증한 운영자에게만 목록 API가 URL을 제공한다. 링크를 폐기하거나 30일이 지나면 해당 안내장 항목 전체가 목록에서 사라진다. 폐기된 안내장의 서버 복사본과 기록은 등록 후 30일에 정리된다. 기존 방식으로 발급한 활성 링크는 복구할 난수가 없으므로 새 URL을 발급해야 목록에 표시된다. 비밀키를 바꾸면 기존 활성 URL의 목록 표시도 불가능해져 재발급이 필요하다.

운영자는 URL을 복사하기 전에 파일 내용과 학부모 수신자를 대조하고 직접 전달한다. 오발송 후 기존 파일의 새 URL이 필요하면 올바른 수신자를 확인한 뒤 해당 항목의 `새 URL 발급`을 누른다. 이 동작은 이전 링크를 즉시 폐기하고 새 링크를 만든다. 링크만 폐기하면 해당 항목이 목록에서 사라져 화면에서 다시 발급할 수 없다. 서버 복사본과 링크는 등록일부터 30일 후 열람 차단되고 기존 예약 작업에서 삭제된다. PC 원본은 운영자가 필요한 시점에 직접 삭제한다.

큰 PNG·JPG를 등록할 때 관리 화면이 가로 최대 2000px, 최대 1600만 화소의 JPG 열람본을 만들 수 있다. 원본보다 충분히 작게 만들어진 경우에만 원본과 함께 비공개 R2에 저장한다. 학부모 화면은 열람본을 사용하고 `이미지 저장`은 원본을 제공한다. 변환이 불가능하거나 기존에 등록한 안내장은 원본을 그대로 표시한다. 열람본도 같은 링크 검증과 30일 만료·예약 삭제를 적용한다. 기존 안내장에 이 기능을 적용하려면 파일을 새로 등록하고 이전 링크를 폐기해야 한다.

등록 완료 메시지는 이미지 준비와 전송·등록에 걸린 시간을 각각 표시한다. 1 MB 이상 사진은 오래 열어 둔 관리 탭으로 등록하지 않도록 이전 화면 요청을 거부하고 새로고침을 안내한다. 서버는 원본·열람본을 함께 저장하고 안내장·링크를 한 번의 D1 배치로 등록한다. 원본 파일을 그대로 다운로드할 수 있게 보관하는 동안 원본 바이트의 업로드 시간은 필요하다.

등록 지연을 확인할 때 관리 화면은 요청 수신, 파일 확인, R2 저장, URL 발급, 기타 전송 시간을 초 단위로 보여 준다. 이 값은 브라우저와 Worker에서 계산하며 학생 이름·URL·파일 내용을 로그에 기록하지 않는다. `기타 전송`에는 브라우저와 Worker 사이의 연결·응답 시간이 포함되므로 순수 업로드 대역폭과 동일한 값은 아니다.

## R2 직접 업로드 실험

같은 PC에서 5 MB 원본 등록의 `기타 전송`이 38.3초였지만 Cloudflare 업로드 속도 측정은 94.4 Mbps였다. 브라우저→Access 보호 Worker 경로를 우회해 R2에 직접 PUT하는 경로를 준비했다. 실제 환경에서 빠를지는 가상 파일로 재측정해야 한다. 설정 전에는 기존 Worker 업로드 경로가 유지된다.

1. `cloudflare/migrations/004_upload_sessions.sql`을 **운영 후보 D1과 가상 데모 D1에 각각 한 번만** 적용한다. 새 D1은 `schema.sql`을 사용한다. 두 뷰어 Worker의 예약 작업이 이 테이블을 사용하므로 마이그레이션 후 배포한다.
2. R2 버킷 `miraenow-notices`에 `cloudflare/cors-production.json` 정책을 설정한다. 버킷 공개 접근은 켜지 않는다.

   ```json
   [{"AllowedOrigins":["https://miraenow-admin.leeeus99.workers.dev"],"AllowedMethods":["PUT"],"AllowedHeaders":["Content-Type","If-None-Match"],"MaxAgeSeconds":3600}]
   ```

3. 계정 소유자가 이 버킷에 한정된 **Object Read and Write** R2 API 토큰을 만들고 Access Key ID와 Secret Access Key를 안전한 곳에 보관한다. 값을 채팅·Git·PR에 붙여 넣지 않는다. `R2_ACCOUNT_ID`, `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY`를 관리 Worker Secret으로 설정한다. Access Key가 유출되면 즉시 회수한다. [R2 API 토큰](https://developers.cloudflare.com/r2/api/tokens/)
4. 관리 Worker와 뷰어 Worker를 이 코드로 배포한다. 뷰어 Worker의 예약 작업이 완료되지 않은 업로드 파일을 만료 후 1시간의 여유를 두고 정리한다. 관리 페이지의 `GET /api/upload-config`가 `direct: true`인지 확인한다.
5. 가상 PNG로 원본·열람본 업로드, URL 열람, 원본 다운로드 일치, 링크 폐기, 미완료 업로드 정리를 확인한다. 기존 경로와 동일한 파일 크기로 시간을 비교한다. 실제 자료는 이 검증 후 사용한다.

2026-11-16 가상 데모·운영 후보 D1에 004 마이그레이션을 적용했다. 운영 후보 R2의 기존 CORS 정책은 없었고, `cloudflare/cors-production.json`을 적용한 뒤 관리 화면 출처와 PUT·두 요청 헤더만 허용하는 것을 확인했다. 가상 객체 경로의 브라우저 사전 요청은 204와 해당 CORS 허용 헤더를 반환했다. 관리 Worker와 두 뷰어 Worker를 배포했고, 미인증 관리 API는 Access 로그인(302), 운영 후보 뷰어 루트는 404로 응답했다. 세 R2 Secret을 관리 Worker에 설정한 후 관리 API의 `direct: true`를 확인했다. 가상 PNG 등록·열람·원본 저장과 시험 자료 정리 결과는 [성능 개선 사례](performance-case-study.md)에 기록했다.

관리 Worker는 Access와 같은 출처 검증 후 5분짜리 무작위 객체용 PUT URL을 발급한다. 두 URL은 `Content-Type`과 `If-None-Match: *` 헤더를 서명해 새 객체만 만들 수 있다. 원본·열람본의 R2 크기, 형식, 파일 시작 부분을 확인하고 D1에 안내장과 링크를 한 번의 트랜잭션으로 등록한다. 발급된 학부모 URL은 서버가 저장을 확인하기 전에는 존재하지 않는다. 이 경로도 다운로드에는 업로드한 원본을 그대로 제공하고, 서버 복사본·링크는 등록 후 30일에 만료된다. [R2 presigned URL](https://developers.cloudflare.com/r2/api/s3/presigned-urls/), [R2 CORS](https://developers.cloudflare.com/r2/buckets/cors/)

## 배포 순서

1. `cloudflare/migrations/001_student_name.sql`, `002_admin_nonce.sql`, `003_preview_key.sql`을 **운영 후보 D1에 순서대로 한 번만** 적용한다. 새 D1은 `cloudflare/schema.sql`로 생성한다. 기존 D1에 `schema.sql`을 재적용해도 새 열은 생기지 않는다.
2. Cloudflare Access에서 `miraenow-admin` Worker 전체를 보호하는 self-hosted 앱과 계정 소유자만 허용하는 정책을 설정한다. 학부모 뷰어 Worker에는 이 정책을 적용하지 않는다.
3. 32바이트 비밀값을 생성해 `wrangler secret put LINK_DERIVATION_KEY --config wrangler.admin.jsonc`로 Worker Secret에 보관한 뒤 `wrangler deploy --config wrangler.admin.jsonc`로 배포한다. 비밀값을 Git·문서·로그에 넣지 않는다. 이 Worker에는 Static Assets 바인딩을 추가하지 않는다. 바인딩이 있으면 `context.access`가 Worker로 전달되지 않는다. [Cloudflare Secret 문서](https://developers.cloudflare.com/workers/configuration/secrets/)
4. 인증 없는 접속이 거부되는지 확인한 다음, 가상 자료로 업로드→URL 발급→열람→폐기·재발급을 검증한다. 실제 학생 자료는 운영 절차를 최종 확인하기 전까지 업로드하지 않는다.

Access 애플리케이션이 아직 없으면 모든 경로가 403을 반환한다. 2026-11-15 운영자 Worker에 Access를 적용한 뒤 가상 PNG를 웹에서 등록하고 부모 링크의 이미지 표시와 모바일 폭을 확인했다. 첫 링크 폐기 후 열람은 차단됐고, 재발급 링크는 다시 열렸다. 시험용 링크와 R2 파일·D1 기록은 검증 후 정리했다. 로컬 테스트에서는 가상 학생 3명의 링크 분리와 30일 만료를 확인했다. 공개 부모 링크는 별도 `miraenow-notices` Worker에서 동작한다. [Cloudflare Workers Access 문서](https://developers.cloudflare.com/workers/configuration/cloudflare-access/)

2026-11-15 데모와 운영 후보 D1에 `003_preview_key.sql`을 적용했다. 가상 데모에서 열람용 JPG와 다운로드용 PNG의 응답 형식·바이트를 각각 확인하고 시험 링크와 두 R2 객체를 삭제했다. 운영 후보의 관리 Worker는 미인증 요청을 Access 로그인으로 전환했다. 새 등록 화면의 실제 브라우저 이미지 변환과 모바일 글자 선명도는 가상 PNG로 추가 확인해야 한다.
