# MiraeNow Academy | 미래학원 관리 서비스

**분산된 학생·수강·시간표 업무를 연결하고, 학부모에게 학생별 안내장을 전달하는 웹 프로젝트입니다.**

실제 학원 업무에서 발견한 문제를 출발점으로, 모바일 안내장 서비스부터 Spring Boot 기반 학원 관리 프로그램까지 단계적으로 확장했습니다. 현재 관리 앱은 가상 데이터로 기능을 검증하는 인증 기반 데모입니다. 문자 발송·결제·자료실 원본 업로드는 아직 연동하지 않았습니다.

| 바로 보기 | 설명 |
|---|---|
| [안내장 공개 데모](https://miraenow-academy.vercel.app/) | 로그인 없이 볼 수 있는 가상 안내장 화면 |
| [학원 관리 데모](https://miraenow-management-demo.onrender.com/) | 등록된 직원만 접근. 공개 시험 계정은 제공하지 않음 |
| [성능 개선 사례](docs/performance-case-study.md) | 등록 지연 계측 → R2 직접 업로드 → 개선 결과 |
| [설계안](https://github.com/eengeop/miraenow-academy/blob/7991e6eb943434f3b5324317a70ebf20b984e597/docs/academy-management-design.md) | 학원 업무 규칙과 단계별 개발 방향 |

관리 데모는 Render Free에서 실행하므로 절전 후 첫 접속이 지연될 수 있습니다. 저장소·공개 데모·PR에는 실제 학생 자료와 접근 가능한 학생별 링크를 포함하지 않습니다.

> **소스 위치:** 관리 앱 구현은 현재 [feat/slack-user-posting 브랜치](https://github.com/eengeop/miraenow-academy/tree/feat/slack-user-posting)에 있습니다. 기본 브랜치에는 프로젝트 소개를 먼저 반영했으며, 아직 없는 상세 문서·화면 링크는 검증 기록이 있는 커밋으로 연결합니다.

## 해결하려는 문제

학원에서는 학생 명단·원비·시간표·자료·내부 소식을 여러 도구에 나누어 관리했습니다. 이 과정에서 같은 정보를 반복 입력하거나, 변경 사항을 사람이 전달해야 했습니다.

| 현장의 문제 | 프로젝트에서 구현한 접근 |
|---|---|
| 학생 등록·퇴원·수강 변경을 여러 목록에 반영해야 함 | 학생·수강 정보를 기준으로 시간표 배정·내 학생 명단·청구 초안을 연결 |
| 같은 반에서도 학생마다 등하원 시간이 달라 병합 셀만으로 구분하기 어려움 | 학생별 수업 시간을 독립적으로 저장하고, 화면에서는 시간·학년별로 묶어 표시 |
| 학부모에게 줄 개인 시간표를 별도 엑셀로 작성 | 배정된 수업에서 개인 시간표와 저장용 이미지를 생성 |
| 보강·결석·신규 문의가 Slack 대화 속에 흩어짐 | 명령어로 제출한 소식만 학원별 웹 화면에 정리하고 스레드 댓글 조회 |
| 큰 PNG 안내장 등록과 열람에 긴 대기 발생 | 구간별 지연 계측, 원본·열람용 이미지 분리, R2 직접 업로드 |

원비 관리와 문자 기능의 대체 가능성은 검토 중입니다. 현재 외부 서비스 비용 절감이나 실제 업무 시간 절감이 입증됐다고 주장하지 않습니다.

## 주요 기능과 현재 상태

| 영역 | 구현 내용 | 상태·제한 |
|---|---|---|
| 학생 관리 | 학교·학년, 복수 과목, 학생·부·모 연락처, 비고, 검색·복수 필터, 퇴원·수강 변경 | 가상 데이터 데모 |
| 시간표 | 주간·일간·개인 보기, 다요일·다학생 배정, 요일별 시간, 색상·수업 수정, 월별 계획·보관 사본 | 학생별 시간 중복 검증 포함 |
| 내 학생 관리 | 학년·과목에 따른 자동 배정, 수동 포함·제외, 진도·상담 메모·후속 확인 | 개인 메모는 작성자만 열람 |
| 원비 | 학원별 원비표 편집, 조건에 맞는 기본 금액, 학생별 금액 수정·청구 초안 | 실제 청구·결제·환불 미연동 |
| 메시지 | 수신 명단, 내용·사진 미리보기, 일별·월별·예약 시험 내역 | 실제 발송·예약 없음. 사진 파일 미보관 |
| 이번 주 소식 | Slack 한글 명령어 입력창, 학원별 소식, 작성자 표시, 스레드 댓글 조회 | 명령어 → 배포 웹 저장은 사용자 확인 완료 |
| Slack 개인 연결 | 직원별 OAuth와 본인 명의 게시, Slack 원글 삭제 → 웹 반영, 웹 삭제는 웹에만 적용 | 배포·승인 화면 진입 확인. 개인 승인 후 실제 게시·삭제 동기화 최종 확인은 남음 |
| 학습자료·운영서류 | 폴더·태그·검색, 샘플 PDF 미리보기·인쇄·다운로드 | 원본 업로드 미구현. 운영서류는 원장·실장만 접근 |
| 직원 인증·설정 | 로그인, 서버 권한 검증, 비밀번호 변경, 테마·메뉴 순서 설정 | 테마·메뉴 순서는 해당 브라우저에 저장 |
| 안내장 | PNG·JPG·PDF 등록, 학생별 링크·폐기·다운로드, 최적화 이미지, 30일 만료·서버 복사본 정리 | 별도 Cloudflare 환경. PC 원본은 운영자가 직접 삭제 |

## 성능 개선: 안내장 전송·등록 39.7초 → 3.1초

약 5 MB PNG를 등록할 때 지연이 발생했지만, 원본 그대로의 다운로드도 유지해야 했습니다. 화면과 Worker에 구간별 시간을 표시해 지연 위치를 먼저 확인했습니다.

| 측정 구간 | 변경 전 |
|---|---:|
| 요청 수신 | 0.1초 |
| 파일 확인 | 0.0초 |
| R2 저장 | 1.1초 |
| D1 등록·URL 발급 | 0.2초 |
| 기타 브라우저↔Worker 전송·응답 | 38.3초 |
| **전송·등록 전체** | **39.7초** |

Worker 내부 처리보다 전송 경로에 지연이 집중된 것을 확인하고 업로드 흐름을 변경했습니다.

1. 인증된 관리 Worker가 **5분짜리 R2 PUT 서명 URL**을 발급합니다.
2. 브라우저가 원본과 작은 열람용 이미지를 R2로 직접 전송합니다.
3. Worker가 크기·형식·파일 시작 부분을 검사한 뒤 안내장과 링크를 D1 트랜잭션으로 등록합니다.
4. 열람에는 최적화 이미지를, 다운로드에는 원본을 제공합니다. 미완료 업로드는 정리합니다.

가상 PNG의 **전송·등록 시간이 39.7초에서 3.1초로 약 92% 감소**했습니다. 원본 다운로드는 SHA-256 일치로 검증했습니다.

> 변경 전 약 5 MB와 변경 후 5,723,735바이트의 서로 다른 PNG를 한 건씩 측정한 결과입니다. 평균·백분위 지연이나 보장 속도가 아니며, 전송 경로 내부의 정확한 지연 원인까지 특정하지는 않았습니다. 모바일 열람도 이후 약 4~6초 → 2초 이하라는 사용자 관찰이 있었으나 캐시·네트워크 조건을 통제한 벤치마크는 아닙니다.

계측·서명 조건·검증 범위는 [성능 개선 사례](docs/performance-case-study.md)에 정리했습니다.

## 아키텍처와 기술 선택

학원 관리 앱과 기존 안내장 서비스는 같은 저장소에서 관리하되, 실행 환경과 데이터 저장소를 구분합니다.

```mermaid
flowchart LR
    Staff[직원 브라우저] --> Web[Render: React 정적 화면]
    Web --> Security[Spring Security: JWT 검증]
    Security --> API[Render: Spring Boot API]
    Staff --> Auth[Supabase Auth]
    Auth -. 인증 토큰 .-> Staff
    API --> DB[(Supabase PostgreSQL)]
    API <--> Slack[Slack: Socket Mode · Web API]
    Admin[안내장 운영자] --> Access[Cloudflare Access]
    Access --> Worker[관리 Worker]
    Worker -. 서명 URL .-> Admin
    Admin -->|직접 업로드| R2[(R2: 원본 · 열람 이미지)]
    Worker --> D1[(D1: 안내장 · 링크 정보)]
    Parent[학부모: 학생별 링크] --> Viewer[열람 Worker]
    Viewer --> D1
    Viewer --> R2
```

| 영역 | 기술 | 선택 이유 |
|---|---|---|
| 프론트엔드 | React 19 · TypeScript · Vite 7 · PDF.js | 검색·필터·시간표 편집 화면과 브라우저 PDF 렌더링 |
| 백엔드 | Java 21 · Spring Boot 4.2 · Spring Security · Maven Wrapper | 업무 규칙·입력 검증·권한을 서버에서 처리하고 테스트 |
| DB | PostgreSQL · JDBC · Flyway | 임시 서버 디스크와 분리해 데이터·스키마 변경을 관리 |
| 인증 | Supabase Auth + Spring Security Resource Server | 로그인·토큰 발급과 API 토큰 검증을 분리 |
| Slack | Slack Java SDK · Socket Mode · OAuth | 명령어 수신용 공개 HTTP 엔드포인트 없이 연결하고 직원별 게시 권한 관리 |
| 안내장 | Cloudflare Workers · D1 · R2 | 링크 검증, 메타데이터, 비공개 원본 파일 저장을 분리 |
| 배포·검증 | Docker · Render · GitHub Actions | React를 Spring Boot 정적 리소스로 묶어 단일 서비스에 배포하고 CI에서 이미지 빌드 |

### 데이터 모델의 현재 절충

빠른 프로토타입을 위해 학생·수강·시간표 등은 `app_documents` 테이블의 **기능별 JSONB 문서**로 저장합니다. 직원 권한은 별도 `staff_accounts` 테이블로 관리하며, 스키마는 Flyway로 버전 관리합니다. 브라우저가 업무 DB를 직접 조회하지 않고 Spring Boot API를 거칩니다.

문서의 `revision`을 비교해 오래된 서버가 최신 저장 내용을 덮어쓰는 것을 차단합니다. 충돌·저장 실패 시에는 변경을 중단하고 로컬 파일 저장으로 자동 전환하지 않습니다. 현재 구조는 단일 인스턴스 데모를 전제로 하며, 다중 서버·대규모 동시 편집을 해결한 구조는 아닙니다. 다음 단계는 학생·수강·수업·메시지를 개별 테이블과 외래 키로 분리하는 것입니다. [저장 설계](https://github.com/eengeop/miraenow-academy/blob/7991e6eb943434f3b5324317a70ebf20b984e597/docs/postgres-demo.md)

### 인증·권한·외부 연동

- Supabase JWT의 서명·발급처·만료·대상 등을 Spring Security가 검증합니다. 직원 등록·활성 여부와 소속 학원은 서버에서 별도로 확인합니다.
- 원장은 두 학원, 직원은 소속 학원만 접근합니다. 원비는 원장·실장만 조회하며, 교사 응답에서는 금액 필드도 제외합니다.
- Slack 개인 토큰은 AES-256-GCM으로 암호화해 저장합니다. OAuth는 직원·브라우저에 연결된 일회성 state로 검증하며, 개인 연결이 없으면 봇 명의로 대신 게시하지 않습니다.
- Slack 일반 글은 소식으로 가져오지 않습니다. 댓글은 조회 시 가져와 단기 캐시하고 DB에 복사하지 않습니다. 게시 결과가 불확실할 때는 자동 재전송하지 않아 중복 게시 위험을 줄입니다.
- 안내장 링크는 무작위 토큰의 해시로 관리합니다. 서버 복사본은 등록일부터 30일 보관하며, 재발급으로 보관기간을 늘리지 않습니다. 이미 다운로드한 파일은 링크 폐기로 회수할 수 없습니다.

## 화면

직원 로그인 화면입니다. 업무 화면과 PR 캡처에는 가상 자료만 사용합니다.

![미래학원 직원 로그인 화면](https://raw.githubusercontent.com/eengeop/miraenow-academy/7991e6eb943434f3b5324317a70ebf20b984e597/docs/images/staff-login-desktop.jpg)

[모바일 로그인 화면](https://github.com/eengeop/miraenow-academy/blob/7991e6eb943434f3b5324317a70ebf20b984e597/docs/images/staff-login-mobile.jpg) · [개인 메모 삭제 확인 화면](https://github.com/eengeop/miraenow-academy/blob/7991e6eb943434f3b5324317a70ebf20b984e597/docs/images/note-delete-confirm-mobile.jpg)

## 로컬 실행

Java 21과 Node.js 24 이상을 사용합니다. 아래 두 터미널은 **각각 저장소 루트에서** 시작합니다. 기존 `private/` 설정이 있으면 먼저 확인하고, 배포용 DB·Slack 수신기와 로컬 시험을 분리하세요.

관리 앱 소스를 받으려면 저장소 루트에서 먼저 `git switch feat/slack-user-posting`을 실행합니다.

**터미널 1 — Spring Boot API**

```powershell
cd apps/management-api
.\mvnw.cmd spring-boot:run
```

**터미널 2 — React**

```powershell
cd apps/management-web
npm.cmd ci
npm.cmd run dev
```

기본 주소는 `http://127.0.0.1:5173`이며 Vite가 `/api`를 Spring Boot의 `8080` 포트로 전달합니다. 각 터미널에서 `Ctrl+C`로 종료합니다. 기본 로컬 데모는 계정 선택 방식·비공개 파일 저장이며, 인증 없는 데모를 공개 배포하지 않습니다. PostgreSQL·실제 직원 로그인은 별도 설정이 필요합니다.

- [PostgreSQL 설정](https://github.com/eengeop/miraenow-academy/blob/7991e6eb943434f3b5324317a70ebf20b984e597/docs/postgres-demo.md) · [직원 인증 설정](https://github.com/eengeop/miraenow-academy/blob/7991e6eb943434f3b5324317a70ebf20b984e597/docs/staff-auth.md)
- [Render 배포](https://github.com/eengeop/miraenow-academy/blob/7991e6eb943434f3b5324317a70ebf20b984e597/docs/render-management-demo.md) · [Slack 설정과 제한](https://github.com/eengeop/miraenow-academy/blob/7991e6eb943434f3b5324317a70ebf20b984e597/docs/slack-integration.md)
- [기존 안내장 로컬 서버·링크 CLI](docs/notice-local-development.md) · [Cloudflare 웹 업로드](docs/cloudflare-production.md)

## 테스트와 개발 과정

기능 브랜치와 작은 PR 단위로 요구사항·변경·검증·남은 작업을 기록합니다. `AGENTS.md`와 `docs/`를 통해 데이터 취급, 접근 권한, 테스트 기준, 실행 절차를 유지합니다. AI 개발 도구와 협업한 과정에서도 실제 동작과 사용자 확인 여부를 나누어 기록합니다.

| 검증 영역 | 확인하는 내용 |
|---|---|
| 업무 규칙 | 복수 수강, 시간 중복·잘못된 배정 거부, 퇴원·수강 변경, 진급·담당자 예외, 시간표 보관 |
| 접근 권한 | 비로그인 거부, 학원 격리, 원비 필드 제외, 교사 개인 메모 접근 |
| 저장 | PostgreSQL 재시작 후 데이터 유지, revision 충돌·저장 실패 처리 |
| Slack | OAuth state·사용자 검증, 토큰 암호화, 중복 제출·게시 실패, 웹 전용 삭제·원글 삭제 반영 |
| 안내장 | 링크별 파일 격리, 만료·폐기 후 열람·다운로드 차단, 원본 보존·업로드 검증 |
| 배포 | TypeScript 검사·Vite 빌드, PostgreSQL 통합 테스트, Docker 이미지 빌드 |

2026-11-28 개인 Slack 연결 버전의 검증 기록은 **백엔드 124건 통과**, 프론트 빌드·GitHub 검사·Render 배포 성공입니다. 실제 사용자 명의 게시·삭제 동기화의 최종 확인은 위 기능 표에 표시한 대로 남아 있습니다. 테스트 개수는 해당 시점 기록이며 매 실행의 최신 결과를 뜻하지 않습니다.

```powershell
# 저장소 루트에서 API 테스트
cd apps/management-api
.\mvnw.cmd test
```

```powershell
# 별도 터미널, 저장소 루트에서 프론트 검사·빌드
cd apps/management-web
npm.cmd ci
npm.cmd run build
```

DB 통합 테스트에는 별도 PostgreSQL과 `MIRAENOW_TEST_DB_URL` 설정이 필요합니다. 로컬 설정은 [DB 테스트 안내](https://github.com/eengeop/miraenow-academy/blob/7991e6eb943434f3b5324317a70ebf20b984e597/docs/postgres-demo.md)를 따릅니다. GitHub Actions는 시험용 PostgreSQL을 구성하며, [관리 앱 CI](https://github.com/eengeop/miraenow-academy/blob/7991e6eb943434f3b5324317a70ebf20b984e597/.github/workflows/management-check.yml)에서 테스트·웹 빌드·Docker 빌드를 수행합니다. 기존 안내장 검증은 루트에서 `npm ci` 후 `npm run check`로 실행합니다.

## 다음 개발 과제

- JSONB로 묶인 학생·수강·수업·메시지를 관계형 테이블로 분리하고 동시 편집 정책 구체화
- 문자 업체·결제 업체의 비용과 API 제공 범위 확인 후 실제 발송·청구 구현
- 학습자료·운영서류의 비공개 파일 업로드, 보관기간·권한 정책 구현
- 로그인·업무 변경 이력과 운영 관측 지표 추가
- Slack 개인 승인 후 실제 게시·삭제 동기화, 여러 직원·모바일 환경 검증 마무리

기능별 상세 변경 이력은 [관리 프로토타입 기록](https://github.com/eengeop/miraenow-academy/blob/7991e6eb943434f3b5324317a70ebf20b984e597/docs/management-prototype.md), 안내장 운영 기준은 [데이터 정책](docs/data-policy.md), 기존 품질 확인은 [품질 기록](docs/quality.md)에 정리했습니다. 날짜가 붙은 기록에는 당시의 구현 상태와 후속 작업이 포함됩니다.
