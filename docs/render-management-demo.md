# 학원 관리 데모 무료 배포

로그인·권한은 [직원 인증](staff-auth.md), DB 저장 방식은 [PostgreSQL 안내](postgres-demo.md)를 먼저 따른다. 가상 자료만 배포한다. 기존 Cloudflare 안내장 서비스·Vercel 포트폴리오 데모와 별개의 Spring Boot 학원 관리 앱이다.

## 구성

React를 빌드해 Spring Boot 안에 넣고 Render Free 웹 서버 하나에서 같은 주소로 제공한다. DB와 직원 인증은 기존 Supabase Free 프로젝트를 사용한다. Render DB는 만들지 않는다. Java 21/Node 24의 다단계 Docker 빌드이며, 실행 이미지는 일반 사용자 권한의 JRE만 포함한다. 비밀 설정은 빌드에 전달하지 않는다.

`render.yaml`은 무료 요금제·싱가포르·Docker 경로·상태 확인·자동 배포 끄기를 명시한다. 검토 중인 `feat/render-demo-deployment` 브랜치를 명시했으며 PR을 병합하지 않고 가상 데모를 시험할 수 있다. 나중에 병합해 운영 브랜치를 바꾸면 Render 연결 브랜치와 이 파일을 함께 수정한다.

## 로컬 검증

```sh
docker build -f deploy/management/Dockerfile -t miraenow-management:demo .
```

컨텍스트에서 private/tmp/uploads/.env/node_modules/target/dist/.git 등을 제외한다. 이미지에는 웹 정적 빌드, API 코드와 마이그레이션만 들어간다. PC 원본·DB 비밀번호·Slack 토큰은 복사하지 않는다. CI도 별도 PostgreSQL에서 저장/직원 권한 통합 테스트와 웹 빌드, Docker 빌드를 수행한다.

## Render 설정 준비

프로젝트 루트에서 다음 명령은 이미 입력한 로컬 설정을 읽어 `apps/management-api/private/render.env`만 만든다. 값은 터미널에 출력하지 않는다. 비밀번호의 properties 이스케이프는 Java로 해석하고 dotenv 형식으로 내보낸다.

```sh
java scripts/PrepareRenderEnvironment.java
```

이 파일에는 DB 연결 정보와 인증 설정이 포함되므로 채팅·Git·PR에 붙이지 않는다. Render Environment의 Import from .env에만 사용한다. `private/supabase-ca.crt`도 준비한다. CA 인증서는 공개 인증서이며 DB 비밀번호나 비밀키가 아니다.

현재 배포 namespace는 가상 로그인 검증용 `cloud-auth-demo`다. 기존 로컬 파일 데이터와 다른 가상 시험 namespace는 이전하지 않는다. 같은 namespace의 로컬 서버(8081)는 실제 배포 서버 시작 전에 종료해 두 서버가 동시에 쓰지 않게 한다. 이후 로컬 개발은 별도 namespace를 쓴다.

## 서비스 생성

Render에 GitHub로 로그인한 후 New → Web Service에서 저장소를 선택한다.

| 항목 | 값 |
|---|---|
| 저장소 | eengeop/miraenow-academy |
| 브랜치 | feat/render-demo-deployment |
| 이름 | miraenow-management-demo 또는 사용 가능한 이름 |
| Region | Singapore |
| Language/Runtime | Docker |
| Root Directory | 비움: 저장소 루트 |
| Dockerfile Path | deploy/management/Dockerfile |
| Docker Build Context | . |
| Instance Type | Free |
| Auto Deploy | Off |
| Health Check Path | /api/health |

환경 변수는 생성 화면 또는 Environment의 Import from .env로 비공개 `render.env`를 가져온다. Advanced/Environment → Secret Files에 이름 `supabase-ca.crt`, 내용은 로컬 CA 인증서 텍스트를 넣는다. 런타임 경로는 `/etc/secrets/supabase-ca.crt`다. 환경 변수와 인증서를 모두 넣은 뒤 배포한다. Blueprint로 먼저 생성한 경우 인증서 추가 전에는 시작 검사가 실패할 수 있으므로 인증서를 설정하고 수동으로 다시 배포한다.

초기 원장 UID는 새 namespace가 비어 있을 때만 등록에 사용한다. 현재 가상 namespace에는 이미 등록된 원장이 있으므로 추가 승격이 발생하지 않는다. 데이터 API와 공개 회원가입은 필요하지 않다.

## 배포 확인

1. `/api/health`가 최소 상태만 반환하는지 확인한다. `/api/academies`에 로그인 없이 접근하면 401이어야 한다.
2. HTTPS 주소에서 한글 아이디로 직접 로그인하고 가상 학생·시간표·원비표를 확인한다. 로그인 정보는 채팅에 보내지 않는다.
3. 가상 원비/폴더 등의 변경 뒤 수동 재배포하여 DB 저장 유지와 재로그인을 확인한다. 다른 namespace의 PC 자료는 나타나면 안 된다.
4. 실제 휴대폰에서 로그인·설정·시간표를 확인하고 가상 자료 화면만 PR 캡처에 사용한다.

직원 테이블을 비활성화하면 다음 API 요청부터 차단된다. 런타임 인증은 `supabase`, 저장은 `postgres`를 강제 기본값으로 쓴다. 외부 주소에 인증 없는 demo 방식으로 실행하면 시작 오류로 차단한다. Render에서 프로필을 제거하거나 인증 방식을 demo로 바꿔 우회하지 않는다.

## Slack과 무료 제약

처음 배포에서는 Slack 수신을 끈다. 기존 로컬 Slack 수신은 유지한다. 서버를 옮길 때는 로컬 수신을 먼저 끄고 필요한 토큰/팀/학원별 채널을 Render 비밀 설정으로 옮긴 후 하나의 수신기만 켠다. 기존 PC Slack 내역은 업로드하지 않는다.

Render Free는 15분 동안 요청이 없으면 절전될 수 있고 다시 열 때 약 1분이 걸릴 수 있다. 외부로 연결한 Slack Socket Mode만으로 상시 동작을 보장하지 않는다. 학원 시연 직전에 웹을 먼저 열고, 24시간 Slack 수신이 필요한 실제 운영은 별도 검토한다. 절전/재시작 때 파일은 사라지므로 가변 데이터는 PostgreSQL에 저장한다. PDF 미리보기는 기존 가상 샘플이며 실제 자료 저장소 업로드는 아직 구현 범위가 아니다.

무료 사용량을 넘으면 제한될 수 있다. 결제 수단을 추가하지 않은 경우 Render의 초과 사용량은 서비스/새 빌드 중단으로 처리된다. 유료 서버나 결제 수단은 이 데모 준비에 필요하지 않으며, 과금 조건이 표시되면 진행을 멈추고 무료 선택을 확인한다.

공식 참고: [Render 무료 제한](https://render.com/docs/free), [Docker 배포](https://render.com/docs/docker), [환경 변수·Secret Files](https://render.com/docs/configure-environment-variables), [Blueprint 설정](https://render.com/docs/blueprint-spec).

## 배포 전 검증 기록(2026-11-27)

실제 Docker 다단계 빌드를 완료했다. Supabase CA를 런타임 파일로 연결하고 가상 시험 namespace의 512MB/1CPU 컨테이너를 실행했다. 상태 확인 200, 인증 설정 supabase, 비로그인 API 401, 묶인 React 첫 화면 200과 robots 차단을 확인했다. 초기 상태 메모리는 약 194MiB이며 무부하 측정으로 실제 다중 사용자 부하 결과는 아니다. JAR에 정적 화면·서버 권한·마이그레이션이 있고 private 설정/키가 없는 것도 검사했다. 실제 Render 서버 생성·외부 HTTPS 로그인·휴대폰 검증은 다음 확인 대상이다.

## 최초 Render 생성(2026-11-27)

계정 소유자의 승인 후 Supabase 연결 설정과 CA 인증서를 Render에 등록하고 `miraenow-management-demo` Web Service를 생성했다. Free(512MB/0.1CPU), Singapore, Docker, `feat/render-demo-deployment`, Auto-Deploy Off, `/api/health`를 사용한다. 주소는 https://miraenow-management-demo.onrender.com 이다. 최초 배포의 실행·로그인 검증 결과는 아래에 이어 기록한다.

같은 가상 namespace를 사용하던 로컬 8081 서버는 배포 시작 전에 종료했다. 기존 PC 자료를 쓰는 8080/5173과 로컬 Slack 수신기는 유지한다. 5174는 종료한 8081에 연결된 로그인 검증 화면이므로 이후 시연에는 Render 주소를 사용한다.

### 외부 실행 확인

최초 배포가 Live로 완료됐다. 외부 HTTPS에서 `/api/health`는 status=ok, `/api/auth/config`는 supabase 모드, 비로그인 `/api/academies`는 401, `/`은 200과 noindex 메타를 반환했다. Render 로그의 Java 시작은 약 62초였다. 이는 최초 시작 측정이며 무료 절전 후 시작 지연도 있을 수 있다. 실제 주소의 사용자 로그인·휴대폰 확인과 재배포 후 가상 변경 유지 확인은 이어서 검증한다. Slack 수신은 기존 로컬 연결만 유지하며 Render에서는 아직 켜지 않았다.

### 학원명·직원 표시 이름

학원 a/b의 표시 이름은 공릉/포천으로 변경했다. 내부 학원 ID와 학생·시간표·원비 저장 키는 유지한다. 직원의 로그인 아이디·표시 이름·접근 역할·자동 담당 기준은 각각 독립적이다. 로그아웃 옆 이름은 서버 직원 테이블의 display_name을 사용하므로 이름을 바꾸어도 기존 권한과 개인 기록의 소유자 ID는 바뀌지 않는다. 실제 직원 명단과 내부 로그인 주소는 비공개 로컬 파일에서 준비하며 공개 코드·PR에는 넣지 않는다. Supabase Auth 계정 생성 후 서버 직원 등록까지 마쳐야 사용할 수 있다.

학원명 변경 커밋의 GitHub 검사와 Render 재배포가 성공했다. 실제 HTTPS 관리 화면을 새로고침한 뒤 공릉/포천 선택지, 로그인 세션 복원, DB에 바꿔둔 직원 표시 이름의 유지까지 확인했다. 로컬 서버도 동일 학원명으로 재시작했다. 실제 신규 직원은 계정 소유자가 Supabase Auth에서 직접 생성한 뒤 비공개 직원 권한 연결을 완료한다.

### 로그인 디자인 검토 배포

로고·반응형 로그인 화면은 `feat/branded-staff-login`(PR #60)에서 따로 검토한다. Render의 **Manual Deploy → Deploy a specific commit**으로 이 브랜치의 검증한 커밋을 배포한다. 자동 배포는 계속 Off다. 서버에 연결된 기본 브랜치의 Deploy latest commit은 디자인 이전 코드로 돌아갈 수 있으므로, 검토 기간에는 배포할 SHA와 PR을 확인한다. 기본 브랜치를 바꾸거나 PR을 자동 병합하지 않는다.

PC·모바일 캡처와 디자인 검증 기준은 [직원 인증 안내](staff-auth.md#2026-11-27-로그인-화면-디자인)에 있다. 기존 로고의 SVG를 재사용하고 빌드에 포함하므로 외부 이미지·폰트 요청은 추가하지 않는다.

로그인 디자인 커밋 `f974792`의 GitHub 검사 두 개가 통과했고 Render에 배포했다. 실제 HTTPS에서 새 로그인 JS/CSS 선택자 제공, health=ok, 비로그인 데이터 API=401을 확인했다. 기존 로그인 사용자는 로그아웃 후 새로고침하면 새 화면을 볼 수 있다.

### 개인 메모 삭제 검토 배포

개인 진도·메모 삭제는 `feat/private-note-deletion`(PR #61)의 검증 커밋을 같은 서비스에 특정 SHA로 배포한다. 로그인 디자인을 포함한 이전 기능을 유지하고 기존 DB 메모를 자동으로 지우거나 스키마를 바꾸지 않는다. 삭제는 작성자가 명시적으로 확인할 때만 요청한다. 구현·검증은 [프로토타입 기록](management-prototype.md#2026-11-27-진도개인-메모-삭제)에 정리했다.

개인 메모 삭제 커밋 `71ed046`은 GitHub 검사 두 개와 Render 배포가 성공했다. 외부 HTTPS에서 삭제 확인 UI가 포함된 JS 제공, health=ok, 비로그인 DELETE=401을 확인했다. 실제 직원 메모는 배포 검증에서 삭제하지 않았다. 로컬 기존 자료와 Slack 연결도 유지했다.

### Slack 수신기 Render 이전(2026-11-28)

사용자 승인 후 기존 Slack 앱 설정을 Render 환경변수로 등록했다. 로컬 비공개 설정의 명령어 수신을 false로 바꾸고 로컬 8080/8081 서버가 실행 중이지 않음을 확인했다. 기존 PC 소식은 이전하지 않았다. 기존 배포 커밋 `71ed046`을 새 설정으로 재배포했고 Render가 Live로 완료됐다. 요금제는 Free, 자동 배포는 Off를 유지한다.

로그인된 실제 HTTPS 웹에서 공릉의 ‘Slack 명령어 연결됨’과 포천의 ‘Slack 미연결’을 확인했다. 외부 health 응답은 200, 비로그인 공릉 소식 조회는 401이다. Slack 서비스 테스트 10개도 통과했다. 사용자가 실제 명령어 등록 후 배포 웹 표시 성공을 확인했다. 등록 이후 재배포에 따른 데이터 유지 확인은 별도 후속 확인 대상이다. 이전의 로컬 명령어 성공 기록과 구분한다. 무료 절전 중에는 명령어 수신을 보장하지 않는다.

비공개 환경변수 내보내기와 롤백 절차는 [Slack 연동 안내](slack-integration.md#render로-수신기-이전)에 정리했다. 이 단계에서는 앱 코드를 바꾸지 않았으며 새 HTTP 수신 엔드포인트나 일반 채널 글 읽기 권한을 추가하지 않았다.

### Slack 채널 게시·댓글 검토 배포(2026-11-28)

사용자가 권한 추가·재설치 완료를 알린 뒤 PR #62의 커밋 `5f5152e`를 특정 SHA로 배포했다. GitHub 검사 두 개(전체 백엔드·웹 빌드·Docker 이미지 포함)가 통과한 버전이며 Render Live 완료를 확인했다. Free·Singapore·자동 배포 Off와 기존 환경변수는 유지한다.

실제 로그인 웹에서 Slack 연결 유지, 이전 소식 1건 보존, 작성자 이름 조회 성공과 ‘이전 웹 전용 기록’ 표시를 확인했다. 이전 소식을 소급 게시하지 않았다. 외부 health=200, 비로그인 소식/댓글 API=401을 확인했다. 채널 게시·스레드 댓글의 실제 종단 간 검증은 사용자가 새 가상 명령어와 댓글을 등록한 뒤 확인할 예정이며 아직 완료로 기록하지 않는다. Slack 설정 화면에서 chat:write·users:read·groups:history·channels:history가 추가된 것을 읽기로 확인했고 권한 변경은 사용자가 수행했다.

### Slack 소식 삭제 검토 배포(2026-11-28)

PR #63의 `ca65647`을 특정 커밋으로 배포했고 Render Live와 GitHub 검사 두 개의 성공을 확인했다. 로컬 전체 백엔드 109건·웹 빌드와 GitHub의 Docker 이미지 검사도 통과했다. 기존 Slack 권한·Render Free·자동 배포 Off를 유지한다.

로그인된 배포 웹에서 기존 소식 2건과 원장 권한의 삭제 버튼 2개를 확인했다. 게시 완료 글에서 삭제 확인창을 열어 기본 초점이 취소인 것을 확인한 뒤 취소했고 두 기록 모두 보존됐다. 실제 Slack 게시글을 이 검증에서 삭제하지 않았다. 실제 봇 글 삭제·웹 목록 정리의 최종 확인은 사용자가 선택한 테스트 글로 진행한다. 교사는 웹/Slack 계정 연결 전까지 삭제 권한이 없으며, 원장·소속 실장만 삭제한다. 다른 사용자의 스레드 댓글을 개별 삭제하는 기능은 포함하지 않는다.


### 2026-11-28 Slack 개인 계정 연결 변경 준비

`feat/slack-user-posting`에서 설정 → Slack 계정 연결과 사용자 OAuth 게시를 구현했다. 미연결 사용자는 봇으로 대신 게시하지 않는다. 웹 삭제는 웹에만 적용하고 Slack 원글 삭제는 이벤트·등록 원글 확인으로 웹에 반영한다. 백엔드 124건·웹 빌드 및 가상 설정 UI 검증을 통과했다. 실제 앱 권한·비밀 설정과 배포·개인 승인 검증은 남아 있으므로 현재 운영 반영 완료로 보지 않는다. 설정 절차와 제한은 [Slack 연동 안내](slack-integration.md#개인-slack-계정-연결)를 따른다. 앞선 봇 게시·양방향 삭제 배포 기록은 과거 버전 기록이다.


### 2026-11-28 개인 계정 연결 버전 배포 확인

사용자 승인 후 OAuth 네 항목을 기존 Render 서비스의 비공개 환경변수에 저장하고 검증 커밋 `2291c9e`(PR #64)를 특정 SHA로 배포했다. GitHub 검사 두 개와 Render Live를 확인했다. 외부 health·홈은 200, 비로그인 `/api/slack/account`는 401이며 새 프론트 자산 제공을 확인했다. 로그인된 실제 설정 화면에서 Slack 연결 메뉴와 활성화된 연결 버튼, 미연결 상태를 확인했다. 버튼으로 Slack의 사용자 승인 화면까지 정상 이동했다. 개인 사용자 승인·실제 본인 명의 게시·Slack 원글 삭제 반영은 아직 사용자 확인 전이다. 기존 봇 명의 게시글은 자동 변환하지 않는다.
