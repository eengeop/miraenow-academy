# 무료 데모 PostgreSQL 저장

## 이번 변경의 범위

학생·수강·현재 수업·시간표 사본·미래 계획, 원비표, 교사 개인 명단·메모, 자료실 폴더·태그, 문자 시험 내역, Slack 명령어 소식을 PostgreSQL에 보관한다. DB 연결이 준비되기 전 기본값은 기존 로컬 파일 저장이다. 파일을 클라우드에 자동 업로드하지 않는다.

빠른 데모를 위해 기존 도메인 구조를 PostgreSQL JSONB 문서로 보관하는 연결 계층을 먼저 도입했다. 학생·수강·수업이 각각 정규화된 테이블로 완전히 전환됐다는 의미는 아니다. 이 절충으로 현재 기능을 유지하며 무료 서버의 임시 디스크에 의존하지 않게 한다. 향후 업무 규칙을 다듬으면서 학생·수강·수업·교사·원비를 개별 테이블과 외래 키로 전환한다.

실제 로그인과 서버 직원 권한은 [직원 인증 안내](staff-auth.md)에 추가했다. Render 배포는 다음 단계다. 로컬 계정 선택 방식은 공개 배포할 수 없다.

## 저장 구조

Flyway가 비공개 `miraenow_private` 스키마를 준비하고 변경 버전을 관리한다. `app_documents`의 기본 키는 `(namespace, document_key)`이며 `revision`, `payload jsonb`, `updated_at`을 보관한다.

| 문서 키 | 내용 |
|---|---|
| timetable | 학생·수강·현재 수업·시간표 사본·미래 계획 |
| tuition-rates | 학원별 원비표 |
| teacher-rosters | 교사별 수동 포함·제외 및 개인 기록 |
| library | 학습자료·운영서류의 폴더와 파일 메타데이터 |
| messages | 실제 발송하지 않은 문자 시험 기록 |
| slack-command-news | 명령어로 제출한 소식 |

`namespace`는 로컬 시험과 배포 데모를 분리하는 공간 이름이며 학원 권한을 뜻하지 않는다. 학원·교사 격리는 기존 API에서 검사한다. Supabase의 `anon`·`authenticated` 역할은 이 스키마와 테이블에 접근하지 못한다. RLS를 켜고 공개 정책을 만들지 않는다. 브라우저가 DB 비밀번호로 접근하는 구조가 아니다.

## Supabase 연결 설정

1. Free 조직에서 데모 전용 프로젝트를 만든다. 프로젝트 DB 비밀번호를 보관한다.
2. 프로젝트 상단 **Connect → Session pooler**에서 Host·Database·Port·User를 확인한다. 장시간 실행하는 Java 서버는 Session pooler로 연결한다.
3. 로컬 API의 `private/postgres.properties`에 아래 값을 저장한다. 이 파일은 Git에서 제외된다. 비밀번호와 전체 연결 문자열은 채팅·PR·화면 캡처에 넣지 않는다.

```properties
# 연결 검사 전에는 file을 유지한다.
miraenow.persistence=file
miraenow.postgres.url=jdbc:postgresql://POOLER_HOST:5432/postgres?sslmode=verify-full
miraenow.postgres.username=postgres.PROJECT_REFERENCE
miraenow.postgres.password=DB_PASSWORD
miraenow.postgres.namespace=demo
miraenow.postgres.ssl-root-cert=private/supabase-ca.crt
```

DB 사용자/비밀번호는 URL과 분리한다. JDBC URL은 비밀번호를 포함하면 거부한다. 외부 DB는 서버 인증서를 검사하는 `sslmode=verify-full`을 요구한다. Supabase는 프로젝트의 Database Settings → SSL Configuration에서 받은 CA 인증서를 `private/supabase-ca.crt`에 저장하고 `ssl-root-cert`로 지정한다. Java 기본 신뢰 저장소만으로는 Supabase pooler 인증서를 검증하지 못할 수 있다. 이 설정에서는 URL의 `sslfactory` 항목을 제거해 PostgreSQL 드라이버가 지정한 CA 파일로 검증하게 한다. OS·Java 전체의 신뢰 설정은 변경하지 않는다. 비밀번호에 역슬래시가 있다면 properties 파일에서는 `\\`로 이스케이프한다. 배포 시에는 환경 변수나 호스팅 서비스의 비밀 설정을 사용하고 인증서 파일 경로도 배포 환경에 맞게 지정한다.

연결 검증용 서버는 별도 포트·별도 namespace에서 시작하고 Slack 명령 수신을 끈다. 빈 DB는 기존 로컬 자료를 가져오지 않고 가상 초기 자료로 시작한다. 검증 후 사용할 저장 방식을 명시적으로 `postgres`로 바꾼다. 현재 PC 자료를 클라우드로 옮기는 작업은 범위와 내용을 따로 확인한 뒤 진행한다.

초기 스키마 준비에는 생성 권한이 필요하다. 데모에서는 Supabase의 서버용 DB 사용자로 연결한다. 상용 전에는 마이그레이션 사용자와 권한이 제한된 실행 사용자를 분리한다. 파일 원본 저장은 이번 변경에 포함하지 않으며 PDF·이미지를 JSONB에 넣지 않는다.

## 장애·동시 실행 기준

- 각 문서 저장은 PostgreSQL의 단일 문장으로 원자적으로 반영하며 변경 전 revision을 검사한다. 다른 서버가 먼저 변경했으면 덮어쓰지 않고 중단한다.
- 변경되지 않은 문서는 DB에 다시 쓰지 않는다. 단순 학생 목록 조회가 전체 시간표 문서를 매번 갱신하지 않는다.
- 현재는 서버 메모리가 조회용 상태를 보관하는 **단일 서버 데모 구조**다. 같은 namespace의 여러 서버를 동시에 운영하거나 DB를 외부에서 직접 수정하는 사용은 지원하지 않는다. 배포 전 기존 서버를 종료하고 새 서버를 실행해야 한다.
- DB 저장 실패·revision 충돌 후에는 요청 처리를 503으로 막는다. 실패한 변경이 메모리에만 남아 후속 요청에서 저장되는 일을 막기 위한 조치다. 연결을 복구하고 서버를 재시작하면 DB의 마지막 확정 상태로 다시 시작한다.
- DB 연결·마이그레이션 실패 시 서버 시작을 실패 처리한다. 빈 파일 저장으로 돌아가지 않는다. SQL 오류 원문과 비밀번호는 API 오류에 포함하지 않는다.
- 실제 DB 장애는 서비스 화면을 사용할 수 없게 할 수 있다. 데모용 가상 자료로 검증하고 운영 전 복구 절차·백업 정책·행 단위 트랜잭션을 확정한다.

## 로컬 검증

기존 파일·메모리 테스트는 DB 없이 실행할 수 있다. 실제 PostgreSQL 통합 테스트는 명시한 로컬 시험 DB에서만 실행한다.

```powershell
$env:MIRAENOW_TEST_DB_URL='jdbc:postgresql://127.0.0.1:55432/miraenow_test'
cd apps/management-api
.\mvnw.cmd test
```

시험 DB는 `codex_test` 소유의 별도 클러스터로 준비한다. 통합 테스트는 주소가 127.0.0.1이고 DB 이름이 `miraenow_test`인 경우만 허용하며, 테스트마다 다른 namespace를 쓴다. 실제 Supabase·사용자 자료·Slack에는 연결하지 않는다.

검증 결과: PostgreSQL 16의 실제 DB 통합 테스트 5건을 포함한 백엔드 76건 통과. Node 63건과 프런트엔드 타입 검사·빌드는 저장 전환 단계에서 통과했으며 이후에는 서버의 CA 설정만 변경했다. 여섯 저장 영역의 재구성 후 복원, 교사 개인 기록·학원 분리, Slack 제출 중복 방지, revision 충돌, 비공개 스키마 접근 차단, DB 연결 실패 시 로컬 미전환, 잘못된 인증서 거부를 확인했다. 별도 가상 서버의 브라우저에서 원비를 수정하고 서버 프로세스를 다시 시작한 뒤에도 금액·비고가 유지됐다. HTTP 저장 충돌 뒤에는 해당 요청과 후속 조회 모두 503으로 차단되는 것을 확인했다.

실제 Supabase Session pooler도 전용 CA와 `verify-full`로 연결하고 비공개 스키마를 준비했다. 별도 시험 namespace에서 가상 학생·교사 메모·원비표·폴더·미발송 기록을 저장한 뒤 서버 프로세스를 재시작해 모두 복원됨을 확인했다. 다른 교사의 개인 기록은 노출되지 않았고 다른 학원 직원의 조회는 403으로 차단됐다. 기존 PC 학생 자료나 Slack 내용을 클라우드로 옮기지 않았고 로컬 파일 모드와 Slack 수신도 유지했다. 후속 인증 단계에서 실제 Supabase 한글 아이디 로그인까지 확인했다. 클라우드 웹 서버 배포는 아직 완료하지 않았다.

공식 참고: [Supabase DB 연결](https://supabase.com/docs/guides/database/connecting-to-postgres), [PSQL·인증서 검사](https://supabase.com/docs/guides/database/psql).
