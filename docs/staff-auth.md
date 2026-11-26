# 직원 로그인과 권한

학원 관리 데모의 공개 배포 전 인증 단계다. Supabase Auth가 비밀번호를 확인하고 Spring Boot가 서명된 접근 토큰을 검증한다. 직원 역할과 학원은 서버의 비공개 `miraenow_private.staff_accounts` 테이블에서 읽는다. 브라우저가 보낸 역할·사용자 메타데이터·`X-Demo-Account`는 실제 인증 환경의 권한 근거가 아니다.

## 로그인 방식

- 한글 아이디와 비밀번호로 로그인한다. 아이디는 NFKC 정규화·양끝 공백 제거·영문 소문자화를 거친 2~30자 한글/영문/숫자/`.`/`_`/`-`다. 이름이 같은 직원은 숫자 등을 덧붙여 서로 다른 아이디를 사용한다.
- Supabase는 내부적으로 이메일 식별자를 요구하므로 정규화한 아이디에서 SHA-256 기반의 고정 내부 주소를 만든다. 이것은 비밀번호 암호화가 아니며 사용자 이름을 숨기는 인증 수단도 아니다. 실제 메일 주소나 메일 발송은 사용하지 않는다.
- `node scripts/staff-login-address.mjs "가상교사"`로 계정 생성에 필요한 내부 주소를 확인한다. 실제 직원 아이디·생성 주소·UID는 공개 문서나 PR에 적지 않는다.
- 비밀번호는 최소 6자이며 별도의 특수문자·조합 규칙은 없다. Supabase 프로젝트에도 동일한 최소 길이를 적용한다. 저장·검증은 Supabase에 맡기고 앱 서버 DB에는 비밀번호를 보관하지 않는다.
- 회원가입과 이메일 기반 비밀번호 찾기는 제공하지 않는다. 등록된 직원만 이용한다. 내부 주소는 수신 가능한 이메일이 아니므로 분실 시 운영자가 Supabase에서 재설정한다. 설정의 비밀번호 변경은 현재 비밀번호를 다시 확인한 뒤 처리한다.

## 최초 설정

`apps/management-api/private/auth.properties`에 다음 값을 넣는다. `private/`는 Git과 배포 이미지에서 제외한다.

```properties
miraenow.auth.mode=demo
miraenow.auth.project-url=https://YOUR_PROJECT.supabase.co
miraenow.auth.publishable-key=sb_publishable_YOUR_PUBLIC_KEY
miraenow.auth.initial-owner-user-id=YOUR_AUTH_USER_UUID
```

1. Supabase Authentication → Users → Add user에서 생성한 내부 주소와 직접 정한 비밀번호로 계정을 만든다. Auto Confirm User를 켠다. 공개 회원가입 허용은 필요하지 않으며 프로젝트의 새 사용자 가입은 꺼두는 것을 권장한다.
2. Publishable key와 계정 UID를 비공개 파일에 저장한다. `sb_secret_` 키, service role 키, JWT 서명 비밀키는 필요하지 않다.
3. PostgreSQL 연결과 CA 인증서는 [DB 안내](postgres-demo.md)를 따른다. 별도 가상 데이터 namespace로 실행한다.
4. 실제 로그인 환경은 `miraenow.auth.mode=supabase`와 `miraenow.persistence=postgres`를 함께 설정한다. 기본 로컬 `demo` 방식은 `127.0.0.1` 또는 `::1`에만 바인딩할 수 있다.

직원 테이블이 비어 있는 namespace에서만 `initial-owner-user-id`를 원장으로 최초 등록한다. 기존 직원이 있으면 이 설정을 바꿔도 새 원장으로 승격하거나 기존 권한을 덮어쓰지 않는다. 설정은 최초 연결 뒤 비워도 된다. 재설정은 별도의 명시적 DB 관리 작업이다.

추가 직원은 Supabase 계정 생성과 서버 직원 등록이 모두 필요하다. 아직 직원 초대/관리 화면은 없다. 다음 매개변수 SQL을 서버 관리자용으로 사용한다. 실제 값이 든 SQL은 커밋하거나 PR에 첨부하지 않는다.

```sql
INSERT INTO miraenow_private.staff_accounts
 (namespace,auth_user_id,account_id,display_name,role,academy_id,teaching_assignment)
VALUES (:namespace,:auth_user_uuid,:unique_account_id,:display_name,:role,:academy_id,:teaching_assignment);
```

`role`은 OWNER/MANAGER/TEACHER, 원장은 academy_id NULL, 나머지는 a 또는 b다. account_id는 직원마다 고유하며 개인 기록 소유자 ID로 사용한다. teaching_assignment는 자동 명단 기준인 원장님/민성T/도형T/선아T 또는 빈 문자열이다. 표시 이름이나 로그인 아이디만 바꾼다고 개인 메모 소유자가 바뀌지 않는다.

## 접근 보호

- JWKS 공개키로 ES256/RS256 서명, issuer, authenticated audience/role, 만료, 사용자 UUID를 검증한다. 익명 로그인 토큰은 거부한다. 서명키 회전을 지원하고 공유 HS256 비밀키 방식은 받지 않는다.
- `/api/auth/config`와 최소 상태 `/api/health`를 제외한 API는 로그인과 활성 직원 등록을 모두 검사한다. 공개 설정에는 프로젝트 주소와 publishable key만 포함한다.
- 원장은 두 학원, 실장·선생님은 자기 학원만 접근한다. 원비·청구·운영 서류는 원장/실장만 접근한다. 개인 기록은 작성 계정별로 분리한다.
- 직원의 enabled=false는 기존 접근 토큰이 유효해도 다음 API 요청부터 차단한다. 프런트는 주기/초점 복귀/권한 오류 때 프로필을 확인하고 역할이 바뀌면 화면 상태를 비운다.
- SDK가 브라우저 로그인 세션을 보관·갱신한다. 로그아웃 시 화면 자료를 비우고 해당 브라우저 세션을 종료한다. 이미 발급된 접근 토큰 자체는 만료까지 유효할 수 있으므로 계정의 긴급 차단은 서버 직원 비활성화로 처리한다.
- 직원 테이블은 비공개 스키마·RLS·anon/authenticated 권한 회수로 브라우저 DB 조회를 막는다. 서버만 DB 연결 정보를 가진다.
- 비밀번호·토큰·DB 연결 문자열은 로그/공개 문서/PR에 남기지 않는다. 데모는 가상 자료만 사용하며 PC의 기존 자료를 클라우드로 자동 이전하지 않는다.

## 확인

실제 Supabase 계정으로 사용자가 로컬 5174 포트에서 한글 아이디 로그인과 정상 작동을 확인했다(2026-11-27). 모바일 390px에서 로그인 후 설정/계정 보안 버튼 표시도 확인했다. 비밀번호 실제 변경은 사용자의 현재 비밀번호를 요구하므로 자동 브라우저 시험에서 수행하지 않았다.

자동 검증은 기존 기능과 별도로 정상/잘못된 서명/만료/잘못된 issuer·audience·role/익명 토큰, 비등록·비활성 계정, 메타데이터·데모 헤더 권한 위조, 학원 격리, 원비/운영 서류 제한, 개인 메모 격리, 초기 원장 중복 생성 차단, DB 브라우저 역할 차단을 검사한다. 실제 서명 토큰과 로컬 PostgreSQL을 사용하는 통합 테스트는 `MIRAENOW_TEST_DB_URL`이 별도의 localhost `miraenow_test` DB를 가리킬 때만 실행한다.

공식 참고: [Supabase 서명키](https://supabase.com/docs/guides/auth/signing-keys), [API 키 종류](https://supabase.com/docs/guides/getting-started/api-keys).

최종 자동 검증: 백엔드 87건(실제 로컬 PostgreSQL 통합 검사 포함), Node 65건, React 타입 검사와 배포 빌드 통과. 실제 휴대폰 확인과 PR 모바일 캡처 첨부는 별도 확인 대상이다.


## 2026-11-27 로그인 화면 디자인

안내장에 사용하던 전구 벡터 로고를 관리 앱에 재사용한다. 별도 흰 로고 배경 없이 남색(#253862)·노란색(#febd17) 브랜드 영역과 밝은 입력 영역을 나누고, 대각선 로고 패턴은 낮은 대비와 넓은 간격으로 둔다. 모바일은 브랜드 영역을 위에 배치하고 장식·설명 문구를 줄인다. 외부 폰트나 이미지 서비스는 사용하지 않는다.

아이디·비밀번호 레이블과 자동완성을 유지하고 비밀번호 보기/숨기기 버튼을 추가했다. 비밀번호는 제출 후 비우고 숨김으로 돌아가며 로그아웃 때도 숨김 상태로 초기화한다. 로그인·직원 권한 검사·계정 정보는 기존 방식을 유지한다.

검증: TypeScript 검사·웹 빌드, 1280px 데스크톱과 390px/320px 모바일, 가로 넘침 없음, 비밀번호 보기/숨기기, 브라우저 오류 없음. 캡처에는 빈 로그인 입력란만 포함한다. 실제 기기 확인은 별도다.

![데스크톱 로그인](images/staff-login-desktop.jpg)

![모바일 로그인](images/staff-login-mobile.jpg)
