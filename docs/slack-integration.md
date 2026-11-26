# Slack 이번 주 소식 연결

## 이번 단계

Spring Boot 서버가 학원별로 지정된 한 채널의 이번 주 본문 글을 `conversations.history`로 읽는다. 로컬 서버에서 시작할 수 있고, 공개 주소·Events API·Socket Mode는 필요 없다. Slack으로 메시지를 전송하거나 학생·시간표를 변경하지 않는다. ChatGPT의 Slack 연결과 프로그램의 Slack 앱은 별개다. 개인용 연결 토큰을 프로그램으로 복사하지 않는다.

계정 선택은 데모 권한이므로 실제 인증이 아니다. 서버는 127.0.0.1에만 바인딩한다. 실제 채널을 연결한 상태로 공개 배포·외부 터널을 열지 않는다. 운영 전 로그인·학원별 권한과 접근 기록을 구현해야 한다.

## 앱 설정

1. [Slack 앱 관리](https://api.slack.com/apps) → Create New App → From a manifest에서 아래 JSON을 사용하고, 연결할 워크스페이스를 선택한다. 이름은 바꿔도 된다.
2. 비공개 채널 읽기만 필요한 최초 설정은 `groups:history`만 사용한다. 공개 채널을 연결할 때만 `channels:history`를 추가한다. DM·전체 사용자 정보·메시지 쓰기 권한은 요청하지 않는다.
3. OAuth & Permissions → Install to Workspace. 권한 변경 후에는 다시 설치한다. Bot User OAuth Token(`xoxb-…`)을 복사해 **로컬 설정 파일에만** 저장한다. 채팅·GitHub·브라우저 코드에 넣지 않는다.
4. 대상 채널 → 채널 세부정보 → Integrations → Add apps로 앱을 추가한다. 비공개 채널은 초대가 필요하다. 관리자가 앱 설치 승인을 요구하면 승인을 받아야 한다.
5. 채널 세부정보 하단에서 Channel ID를 복사한다. 한 채널을 두 학원에 연결하지 않는다.

```json
{
  "display_information": {"name": "MiraeNow Weekly News"},
  "features": {"bot_user": {"display_name": "MiraeNow News", "always_online": false}},
  "oauth_config": {"scopes": {"bot": ["groups:history"]}},
  "settings": {"org_deploy_enabled": false, "socket_mode_enabled": false, "token_rotation_enabled": false}
}
```

## 로컬 설정

`apps/management-api/private/slack.properties`를 만든다. `private/`는 Git 추적 대상이 아니다. API는 해당 폴더에서 실행해야 이 설정을 읽는다. 파일 권한은 해당 PC 사용자만 읽을 수 있도록 관리한다.

```properties
miraenow.slack.a.token=여기에_봇_토큰
miraenow.slack.a.channel=여기에_채널_ID
# 다른 학원은 연결 준비가 됐을 때만 추가
# miraenow.slack.b.token=다른_학원_봇_토큰
# miraenow.slack.b.channel=다른_채널_ID
```

두 학원은 같은 워크스페이스를 사용할 수 있다. 같은 봇을 양쪽 채널에 추가할 수도 있으나, 서버의 학원별 채널 ID는 달라야 한다. 더 엄격한 분리가 필요하면 학원별 앱·봇 토큰을 나눈다. 토큰을 분실·노출하면 Slack에서 폐기한 뒤 교체한다.

설정 저장 후 백엔드를 재시작하고 ‘이번 주 소식’을 연다. 가상 게시글로 연결을 시험하고, 공개 PR에는 실제 내용·학생명·채널 주소를 올리지 않는다.

## 표시·운영 기준

- 한국 시간 월요일 00:00부터 현재까지, 최신 100개를 가져온다. 더 많은 글이 있으면 일부만 표시됨을 경고한다.
- 최소 30초 캐시, 429 응답은 Retry-After를 따른다(최소 30초, 최대 1시간). 자동 반복 요청은 없고 탭 진입·새로고침 때 조회한다. 새 주가 되면 이전 주 캐시는 사용하지 않는다.
- `[공지]`, `[보강]`, `[결석]`, `[신규 문의]`로 시작하는 글만 해당 분류로 표시한다. 나머지는 기타다. AI 요약·의미 추론은 하지 않는다.
- 댓글 개수와 첨부 유무만 표시한다. 댓글 본문·첨부파일·수정 이력을 수집하지 않는다. 원문 보기에서 확인한다. Slack 사용자 ID·링크 등 서식은 일반 텍스트로 보일 수 있다.
- 시스템 입장·퇴장 글은 제외한다. 최신 API 조회에서 수정·삭제 결과를 반영한다. 실패하면 이전 글을 현재 정보처럼 보여주지 않고 연결 오류를 표시한다.
- 학원별 최근 응답 하나를 서버 메모리에 캐시하며 다음 조회 시 교체하고 서버 종료 시 사라진다. 디스크·로그에는 저장하지 않는다. 응답은 `Cache-Control: no-store`다. API 오류 원문과 토큰은 사용자에게 반환하지 않는다.
- `auth.test` 결과의 워크스페이스 주소로 원문 링크를 만든다. 접속한 사용자는 Slack에서도 해당 채널 접근 권한이 있어야 한다.

공식 근거: [메시지 조회와 봇의 채널 멤버십](https://docs.slack.dev/reference/methods/conversations.history/), [비공개 채널 권한](https://docs.slack.dev/reference/scopes/groups.history/), [요청 제한](https://docs.slack.dev/apis/web-api/rate-limits/).
