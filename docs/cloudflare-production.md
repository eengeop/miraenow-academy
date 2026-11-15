# Cloudflare 운영 후보 환경

주소: https://miraenow-notices.leeeus99.workers.dev

2026-11-15 운영 후보 Worker `miraenow-notices`, D1 `miraenow-notices`, R2 Standard 버킷 `miraenow-notices`를 가상 데모 자원과 분리했다. 설정은 `wrangler.production.jsonc`에 있다. 학생별 웹 업로드는 별도 [운영자 Worker](admin-upload.md)로 구현하고 Worker 전체에 Access를 적용했다. 가상 자료로 원격 업로드·링크 열람·폐기·재발급을 확인했다. 실제 학생 자료는 아직 등록하거나 발송하지 않았다.

## 배포와 공개 범위

Node.js 24 이상과 Wrangler 로그인이 필요하다. `npm run build:cloudflare`로 뷰어 자산을 만든 뒤 `wrangler deploy --config wrangler.production.jsonc`로 이 Worker만 배포한다. Windows PowerShell에서는 `npm` 대신 `npm.cmd`를 쓴다. `wrangler.jsonc`는 가상 데모 설정이므로 두 설정을 혼동하지 않는다.

운영 후보 Worker는 `/n/<토큰>`으로 승인된 안내장과 그 파일·다운로드만 제공한다. PDF 표시용 CSS·JavaScript 자산 네 경로 외에 `/`, 샘플 이미지, 원본 HTML·앱 스크립트는 404로 응답한다. R2 버킷의 `r2.dev` 공개 주소는 비활성이고 연결된 사용자 도메인은 없다. Worker Observability 로그도 비활성이다. 이는 토큰이 들어간 URL을 로그에 남기지 않기 위한 설정이며, 제공자 내부 기록 범위 전체의 확인을 뜻하지는 않는다.

## 가상 자료 원격 확인

2026-11-15 가상 PNG 한 건과 무작위 시험 링크를 운영 후보 D1·R2에 임시 등록했다. 링크의 화면·파일·다운로드는 200, 파일과 다운로드의 SHA-256은 가상 원본과 일치, 존재하지 않는 링크는 404였다. 링크를 폐기한 뒤 세 경로가 모두 404가 됐다. 시험용 R2 객체와 D1 행을 삭제하고 안내장·링크 0건과 R2 키 부재를 확인했다. 토큰과 내려받은 시험 파일은 Git 제외 로컬 경로에서만 사용했고 검증 후 제거했다. 실제 학생 자료는 사용하지 않았다.

운영 후보 배포 후 기존 가상 데모 링크 세 개의 화면·파일·다운로드와 뷰어 자산도 다시 확인했다.

예약 작업은 매시 정각 UTC에 설정했다. 2026-11-15 가상 만료 PNG 1개(링크 미발급)를 등록 시각 31일 전, 만료 시각 1일 전으로 넣고 예약 실행 전 D1 기록 1건과 R2 원본 바이트 일치를 확인했다. 한국시간 2026-11-15 01:00(UTC 2026-11-14 16:00) 예약 실행 후 D1 기록은 0건이 되었고 R2 키도 존재하지 않았다. 별도 수동 삭제 없이 운영 후보 자원의 예약 정리를 확인했다.

계정 설정의 세부 점검 결과는 공개 저장소 밖에서 관리한다. 실제 자료 등록 전에 계정 소유자가 2단계 인증과 복구 코드 보관을 완료하고, 로그인 세션·Wrangler 권한·API 키·Worker 및 R2 로그 설정을 확인한다. D1 Time Travel은 Workers Free에서 최대 7일의 복구 이력을 제공하며, 제공자 내부의 R2 최종 제거 시점은 별도 확인이 필요하다. [Cloudflare 2단계 인증](https://developers.cloudflare.com/fundamentals/user-profiles/2fa/), [D1 Time Travel](https://developers.cloudflare.com/d1/reference/time-travel/)

## 실제 자료 등록 전 조건

- 계정 소유자가 2단계 인증을 설정하고 활성 상태를 확인한다. 로그인 세션·Wrangler 권한·API 키를 검토한다.
- D1 복구 이력, R2·로그·분석 데이터의 제공자 보존 범위와 운영자의 삭제 방법을 확인한다.
- 기존 로컬 [실제 안내장 준비 절차](real-notice-runbook.md)에 사전 검사 명령을 마련했다. 웹 등록 때는 운영자가 파일 내용과 수신자를 직접 대조한다. 파일명·학생 이름·원본 링크 토큰을 공개 PR, 로그, 화면 캡처에 넣지 않는다.
- 원격 등록·발송 전 가상 자료로 등록 실패 복구와 링크 재발급을 확인한다. 이 환경의 예약 정리와 가상 링크 폐기는 검증했다.
- 사용량을 점검한다. Workers Free의 요청·Cron 수, D1 데이터베이스 수와 용량, R2 Standard 무료 사용량에는 한도가 있으며 계정 전체 사용량을 공유한다. [Workers 한도](https://developers.cloudflare.com/workers/platform/limits/), [D1 한도](https://developers.cloudflare.com/d1/platform/limits/), [R2 요금](https://developers.cloudflare.com/r2/pricing/)

위 조건을 완료하기 전에는 이 Worker에 실제 자료를 올리거나 학부모에게 링크를 전달하지 않는다.
