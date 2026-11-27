# Slack 명령어로 등록한 이번 주 소식

## 수집 범위

프로그램은 `conversations.history`를 호출하지 않으며, `[보강]` 같은 문구가 있어도 일반 글은 가져오지 않는다. 명령어로 열린 입력창에서 등록한 내용만 학원별로 저장하고 Slack에도 게시한다. 댓글은 서버에 저장된 게시글의 채널·타임스탬프로 `conversations.replies`를 호출해 조회한다. 삭제 반영을 위해 메시지 이벤트를 구독하되, 이미 등록된 원글의 삭제 이벤트만 처리한다. 일반 채널 글을 소식으로 저장하지 않는다.

명령어는 `/공지`, `/보강`, `/결석`, `/신규`다. 사용자가 네 명령어의 실제 Slack 실행 확인 완료를 알려줬다. 실제 `/보강` 실행의 입력창 제출→프로그램 저장·표시는 서버 조회로도 확인했으며 해당 학원에 보강 1건이 저장되고 다른 학원에는 표시되지 않았다. 봇의 `commands` 권한과 Socket Mode 연결도 확인했다. `/공지`·`/결석`·`/신규`의 실제 실행 결과는 사용자 확인에 근거하며, 별도로 실제 내용을 읽거나 캡처하지 않았다.

연결 과정에서 `invalid_url`이 보고됐다. 앱 토큰이 대상 앱과 일치함을 확인하고 Request URL을 사용하지 않는 manifest를 안내한 뒤, 사용자가 ‘학원 프로그램에 보강 등록’ 설명의 명령으로 저장 성공을 확인했다. 오류의 단일 원인이 URL 값인지 명령 선택인지까지는 확정하지 않는다. 명령 이름이 겹치는 경우에는 실행할 앱과 설명도 확인한다.

입력창 내용을 먼저 웹에 저장한 후 별도 작업이 Slack 채널에 게시한다. 설정에서 연결한 본인의 사용자 토큰으로 게시한다. 연결이 없거나 사용할 수 없으면 등록을 막으며 봇 명의로 대체하지 않는다. 기존 봇 명의 게시글은 자동으로 명의를 바꾸지 않는다. 웹에도 같은 이름을 보여준다. 이름 조회 실패 시 임의의 사람 이름을 만들지 않고 ‘Slack 사용자’ 또는 확인 전 상태를 보여준다. 명령어 뒤의 내용은 입력창 초안으로 채워지며, 등록 전에 수정·취소할 수 있다. 입력창에서 웹·채널 게시와 댓글 조회를 안내한다. 기존 웹 전용 기록은 Slack에 소급 게시하지 않으며, 작성자 이름만 확인할 수 있다.

## 연결 방식

Slack 공식 Java SDK 1.54.0 + Java-WebSocket 1.6.0의 Socket Mode로 수신한다. 명령어 수신에는 공개 HTTP 주소나 외부 터널이 필요 없다. 직원 계정 연결에는 아래 HTTPS OAuth 콜백 주소가 필요하다. 서버가 켜져 있을 때만 입력창을 열 수 있다. 별도의 HTTP 저장 API는 노출하지 않는다. ChatGPT의 Slack 연결과 프로그램 앱은 별개다.

Socket Mode는 인증된 연결에서 받은 요청만 처리하고 서버에 지정된 워크스페이스와 학원 채널을 확인한다. 입력창은 서버에서 생성한 무작위 ID에 연결되며, 생성한 사용자·학원·채널·분류를 제출 시 다시 검사한다. 다른 사용자의 입력창 제출을 거부하고 동일 제출이 재전송되면 기존 기록을 반환한다.

## Slack 앱 설정

1. [앱 관리](https://api.slack.com/apps)에서 기존 앱을 연다. 직접 만든 앱 설정과 워크스페이스 전체 관리자 권한은 별개이며, 권한 변경 후 재설치에는 워크스페이스 정책에 따라 관리자 승인이 필요할 수 있다.
2. Slash Commands → Create New Command에서 **한글 이름의 유효성을 먼저 확인**한다. 아래 manifest는 한글 등록이 가능한 경우 적용할 설정이다. 기존 앱의 App Manifest를 바꿀 때는 기존 설정과 비교하고 관련 항목만 반영한다.
3. Bot Token Scopes에는 `commands`, `chat:write`(명령어 글 게시), `users:read`(작성자 표시 이름), 해당 채널의 댓글 조회 권한이 필요하다. 비공개 채널은 `groups:history`, 공개 채널은 `channels:history`를 선택한다. manifest 예시는 공개·비공개 삭제 이벤트를 포함한다. 실제 연결 채널 종류에 맞게 필요한 권한을 확인한다. `chat:write.public`, 이메일 조회, 전체 사용자 목록 조회 권한은 요청하지 않는다. 본인 명의 게시를 위해 User Token Scopes에는 별도로 `chat:write`를 추가한다. 권한 변경은 계정 소유자가 직접 수행한 뒤 재설치하고 봇 토큰이 바뀌었으면 비공개 설정과 Render도 갱신한다.
4. Interactivity & Shortcuts를 활성화하고 Socket Mode를 켠다. Request URL은 필요 없다.
5. Basic Information → App-Level Tokens → Generate Token and Scopes에서 `connections:write`만 가진 앱 토큰(`xapp-…`)을 생성한다. 기존 봇 토큰(`xoxb-…`)과 별개다. App Configuration Token은 사용하지 않는다.
6. 앱은 지정 채널에 추가돼 있어야 한다. 두 학원이 같은 워크스페이스를 사용하되 각각 다른 채널을 지정한다. 현재 하나의 앱·봇으로 연결하는 단일 워크스페이스용 구현이며, 봇 토큰은 `a.token` 설정을 공통으로 사용한다.

## 로컬 설정

`apps/management-api/private/slack.properties`는 Git에서 제외된다. API 폴더에서 서버를 실행한다. 토큰은 채팅·GitHub·화면 캡처에 넣지 않는다.

```properties
miraenow.slack.a.token=봇_토큰_xoxb
miraenow.slack.a.channel=학원A_채널ID
miraenow.slack.team-id=워크스페이스ID
miraenow.slack.app-token=앱_토큰_xapp
miraenow.slack.commands-enabled=true
# miraenow.slack.b.channel=학원B_채널ID
```

앱 토큰과 한글 명령어 검증 전까지 `commands-enabled` 기본값은 false다. 설정 저장 후 서버를 재시작한다. 연결 상태는 ‘이번 주 소식’에 표시되며 실패하면 30초 간격으로 재연결한다. SDK가 소켓의 일상적인 재연결을 관리한다. 연결이 끊겨도 저장된 내역은 확인할 수 있다.

## 저장·표시

- 입력창은 한 시간 후 만료된다. 서버를 재시작하면 미제출 입력창은 명령어부터 다시 실행해야 한다.
- 본문 1~2,000자, 분류는 실행한 명령으로 자동 결정한다. 사용자가 숨김 값으로 학원이나 분류를 바꿀 수 없다.
- 제출한 내용과 작성자·채널·워크스페이스 ID는 `private/management/slack-command-news.json`에 로컬 보관한다. 계정 선택만 제공하는 로컬 데모는 실제 인증이 아니므로 공개 배포하지 않는다. 배포 환경은 Supabase 인증과 PostgreSQL을 사용한다.
- 저장이 성공한 뒤 입력창에 웹 저장 완료·Slack 게시 진행을 반환한다. 저장 실패는 입력창에 표시하며 성공으로 처리하지 않는다. 동일 제출 ID는 서버 재시작 후에도 중복 저장하지 않는다. PostgreSQL 모드에서는 게시 상태·Slack 타임스탬프·작성자 이름도 같은 가상 namespace에 저장한다.
- 게시 상태는 PENDING→SENDING→PUBLISHED다. 전송 직전 SENDING 저장이 실패하면 Slack API를 호출하지 않는다. 명시적인 API 거절은 FAILED, 통신 실패나 전송 중 프로세스 종료는 UNKNOWN으로 남기고 자동 재전송하지 않는다. 따라서 정확히 한 번 전달을 보장한다고 주장하지 않는다. 실패/불확실 상태의 재전송·연결 복구 UI는 후속 범위이며 운영자가 채널 확인 후 처리해야 한다. 게시에 성공했지만 DB에 결과를 기록하기 전 중단될 수 있으므로 UNKNOWN 글은 채널 확인 없이 다시 등록하지 않는다.
- 댓글은 ‘댓글 보기’에서 조회하며 50건 단위 ‘댓글 더 보기’를 지원한다. 부모 글·다른 스레드의 항목은 제외한다. 본문·작성자·시간만 반환하고 파일은 Slack에서 확인하도록 안내한다. 댓글을 자체 DB에 복사하지 않고 페이지별 30초 메모리 캐시만 유지한다. 수정·삭제는 캐시 만료 뒤 다시 조회할 때 반영된다. 실패 시 기존 표시를 유지하고 오류를 함께 보여준다. 댓글 새로고침은 첫 페이지부터 다시 조회한다.
- 한국 시간 월~일의 해당 학원 소식만 화면에 표시한다. 주가 바뀌어도 이전 기록을 삭제하지 않는다. 삭제는 아래 기준을 따르며, 이전 주 조회·수정과 장기 보관기간 정책은 후속 범위다.
- 일반 글은 저장하지 않으며 기존 일반 글을 새 저장소로 가져오지 않는다. 클라이언트는 임의 채널이나 Slack 타임스탬프를 지정할 수 없다. 댓글 API는 로그인·학원 접근 권한과 해당 학원에 실제 등록된 게시글을 확인한 뒤 서버에 저장된 연결 값만 사용한다. 본문은 HTML·Slack 명령 문법을 실행하지 않는 일반 텍스트로 게시·표시한다.
- SDK 로그에 요청 본문이나 비밀키가 섞이지 않도록 관련 로그를 끄고 화면에는 정제된 연결 상태만 표시한다. 글은 일반 텍스트로 렌더링한다. API 응답은 `Cache-Control: no-store`다.
- 타인의 실제 Slack 자료를 PR·캡처에 넣지 않고, 가상 내용으로 확인한다. 관리자 승인·실제 앱 등록과 입력창 동작 검증 전에는 배포·연동 완료로 보고하지 않는다.

공식 문서: [Socket Mode](https://docs.slack.dev/apis/events-api/using-socket-mode/), [Java SDK 연결](https://docs.slack.dev/tools/java-slack-sdk/guides/socket-mode/), [명령어 manifest](https://docs.slack.dev/reference/app-manifest/), [앱 승인](https://slack.com/help/articles/360024269514-Manage-app-requests-for-your-workspace).

## Render로 수신기 이전

로컬 서버와 Render 서버를 같은 Slack 앱으로 동시에 연결하지 않는다. Socket Mode의 요청은 여러 연결 중 하나에 전달될 수 있고, 입력창 초안은 서버 메모리에 있으므로 다른 서버에 제출이 전달되면 저장하지 못할 수 있다.

1. 프로젝트 루트에서 `java scripts/PrepareRenderSlackEnvironment.java`를 실행한다. 기존 비공개 설정의 토큰·팀·학원별 채널을 검증해 `apps/management-api/private/render-slack.env`만 만든다. DB·직원 인증 설정이나 PC에 저장된 소식은 포함하지 않는다. 이 파일은 Git에서 제외된다.
2. 로컬 `private/slack.properties`의 `miraenow.slack.commands-enabled`를 `false`로 바꾸고 실행 중인 로컬 수신기를 종료하거나 재시작해 연결을 끊는다. 파일 설정만 바꾸어도 실행 중인 연결은 종료되지 않는다. 사용 중이던 미제출 입력창은 닫는다.
3. Render의 기존 서비스 Environment → Edit → More options → Import from .env에서 생성한 파일만 가져온다. 기존 DB·인증 환경변수와 CA 인증서는 유지한다. `MIRAENOW_SLACK_COMMANDS_ENABLED=true` 환경변수는 deploy 프로필의 기본 비활성화 값을 덮어쓴다.
4. 설정 저장 후 **기존에 검증한 배포 커밋으로 재배포**한다. 검토 브랜치가 여러 개이므로 연결 브랜치의 최신 커밋을 무조건 배포하지 않는다. 이 설정 이전 자체에는 앱 코드 변경이 필요 없다.
5. HTTPS 웹을 열어 서버가 깨어난 뒤 ‘이번 주 소식’에서 연결 상태를 확인한다. 지정 채널에서 `/보강`으로 가상 문구를 등록하고 웹에 한 번만 나타나는지 확인한다. 포천은 채널을 별도로 연결하기 전까지 미연결이어야 한다. 재배포 뒤에도 등록 내용이 PostgreSQL에 남는지 확인한다.

Render Free의 절전 중에는 Socket Mode 명령어 수신을 보장하지 않는다. 웹을 먼저 열어 연결이 복구된 후 시연한다. 상시 수신은 잠들지 않는 유료 서비스 또는 별도 수신 구조가 필요하며, 절전을 피하기 위한 인위적인 요청을 추가하지 않는다. 한 개 인스턴스로 운영하며 수평 확장·이전 서버와 겹치는 배포는 공유 초안 저장 및 중복 방지 설계를 먼저 검토한다.

롤백은 Render에서 수신을 끄고 서버 종료/재배포를 확인한 후 로컬 수신을 다시 켜는 순서다. 배포 PostgreSQL에 등록한 소식은 PC 파일 저장소에 자동 복사되지 않는다. 토큰은 빌드 인자·공개 저장소·PR에 넣지 않는다.

## 개인 Slack 계정 연결

화면 경로는 **좌측 하단 설정 → Slack 계정 연결**이다. 실제 직원 로그인 세션에서만 표시하며, 계정 선택 로컬 데모에는 연결 기능을 제공하지 않는다. 연결은 직원마다 한 번씩 직접 승인한다. 동일 Slack 사용자를 서로 다른 직원 계정에 중복 연결하지 않는다. 소속 학원과 활성 직원 상태를 게시 시에도 확인한다.

1. Slack 앱 OAuth & Permissions → Redirect URLs에 `https://miraenow-management-demo.onrender.com/api/slack/oauth/callback`을 등록한다.
2. **User Token Scopes**에 `chat:write`를 추가한다. Bot Token Scopes의 같은 이름 권한과 별개다. 기존 봇의 명령어·작성자 조회·댓글 조회 권한은 유지한다.
3. Event Subscriptions를 활성화하고 Subscribe to bot events에 `message.channels`, `message.groups`를 추가한다. Socket Mode는 유지한다. 권한 변경 후 재설치가 필요하면 앱 소유자가 직접 진행한다.
4. `java scripts/PrepareSlackOAuthEnvironment.java --init <Client-ID> <HTTPS-콜백>`으로 비공개 설정을 준비하고 Basic Information의 Client Secret을 `apps/management-api/private/slack-oauth.properties`의 `miraenow.slack.oauth.client-secret=`에 직접 입력한다. 기존 파일이 있으면 초기화하지 않는다.
5. `java scripts/PrepareSlackOAuthEnvironment.java`를 실행해 비공개 `render-slack-oauth.env`를 만든다. 기존 Render 환경변수를 유지하면서 이 파일의 OAuth 네 항목만 추가한다. 키 값은 채팅·Git·로그·캡처로 공유하지 않는다.
6. 검증한 커밋을 배포한 뒤 각 직원이 웹 설정에서 자신의 Slack 계정을 승인한다. 기존 봇/앱 토큰은 사용자 토큰으로 바꾸지 않는다. 사용자 토큰은 OAuth 완료 후 서버가 따로 관리한다.

OAuth state는 로그인 직원·브라우저의 Secure/HttpOnly 쿠키에 연결하고 10분 후 만료한다. DB에는 state 해시만 보관하며 한 번만 사용한다. 사용자 토큰은 AES-256-GCM으로 암호화해 `slack-accounts` 문서에 저장하고 웹 응답으로 반환하지 않는다. 암호화 키를 잃거나 변경하면 기존 연결은 다시 승인해야 한다. 자동 토큰 회전은 구현하지 않았으며, 유효기간이 있는 토큰은 만료 후 다시 연결한다. 연결 해제는 웹의 암호화된 연결 정보만 제거하고 Slack 자체 앱 승인은 취소하지 않는다.

## 소식 삭제

원장·소속 학원 실장만 웹 소식 삭제 버튼을 사용한다. 개인 계정 연결이 생겨도 교사의 웹 삭제 권한은 이번 범위에서 확대하지 않는다. DELETE API는 활성 직원·역할·학원·저장된 소식을 검증한다.

**웹에서 삭제하면 웹에서만 숨기며 Slack 원글·댓글은 남긴다.** Slack `chat.delete`를 호출하지 않는다. 확인창에서 이 범위를 안내하며 취소에 기본 초점을 둔다. 본문·작성자를 제거하되 중복 게시 방지를 위한 최소 ID·라우팅·삭제 상태는 보존한다. 게시 진행 중에는 삭제를 거부한다. UNKNOWN 상태는 웹에서 숨길 수 있지만 Slack에 이미 게시됐을 수 있으므로 재등록 전 채널을 확인한다.

**Slack에서 등록된 원글을 삭제하면 웹에서도 제거한다.** 지정 워크스페이스·학원 채널·저장된 원글 타임스탬프가 일치하는 삭제 이벤트만 처리한다. 댓글 삭제로 원글을 삭제하지 않는다. 일반 글과 다른 채널 이벤트는 저장하지 않는다. 이벤트를 놓친 경우를 위해 5초마다 등록된 게시글 하나를 확인하며 각 원글은 최소 60초 간격을 둔다. API 권한 오류·통신 실패는 삭제로 판단하지 않는다. Render 무료 절전·재시작 또는 게시글 수에 따라 반영이 늦을 수 있다. 댓글 수정·삭제는 댓글 캐시가 만료된 뒤 다시 조회할 때 반영된다.

## 2026-11-28 사용자 명의 게시 변경 검증

이전 배포는 봇 게시·웹 삭제 시 Slack 삭제 방식이었다. 이번 브랜치는 사용자 OAuth 게시와 단방향 삭제로 변경한다. 백엔드 전체 124건(로컬 PostgreSQL 포함)과 프론트 빌드가 통과했다. 가상 설정 화면에서 연결 이름·연결 해제 확인·해제 후 상태·잘못된 인증 URL 차단을 확인했다. 실제 Slack 앱의 사용자 권한·Client Secret 설정과 새 버전 배포, 직원별 실제 승인·본인 명의 게시·Slack 원글 삭제 반영은 아직 완료되지 않았다. 이 기록은 운영 반영 완료를 뜻하지 않는다.


### 2026-11-28 개인 계정 연결 버전 배포 확인

사용자 승인 후 OAuth 네 항목을 기존 Render 서비스의 비공개 환경변수에 저장하고 검증 커밋 `2291c9e`(PR #64)를 특정 SHA로 배포했다. GitHub 검사 두 개와 Render Live를 확인했다. 외부 health·홈은 200, 비로그인 `/api/slack/account`는 401이며 새 프론트 자산 제공을 확인했다. 로그인된 실제 설정 화면에서 Slack 연결 메뉴와 활성화된 연결 버튼, 미연결 상태를 확인했다. 버튼으로 Slack의 사용자 승인 화면까지 정상 이동했다. 개인 사용자 승인·실제 본인 명의 게시·Slack 원글 삭제 반영은 아직 사용자 확인 전이다. 기존 봇 명의 게시글은 자동 변환하지 않는다.
