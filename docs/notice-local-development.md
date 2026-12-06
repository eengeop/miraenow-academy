# 안내장 로컬 개발·시험 절차

이 문서는 저장소 루트의 Node.js 안내장 서버와 CLI를 사용하는 기존 로컬 시험 절차입니다. 명령은 저장소 루트에서 실행합니다. Spring Boot 관리 앱 실행은 [README](../README.md#로컬-실행)를, Cloudflare 웹 업로드는 [운영 후보 환경](cloudflare-production.md)을 참고하세요. 아래 로컬 서버의 기능 제한을 현재 Cloudflare 서비스 전체의 제한으로 해석하지 않습니다.

## 로컬 실행

Node.js 24 이상이 필요합니다. 처음 한 번 의존성을 설치합니다.

```sh
npm ci
```

```sh
npm run dev
```

`http://127.0.0.1:3000`에서 샘플을 볼 수 있습니다. 서버는 기본적으로 이 컴퓨터에서만 접속할 수 있습니다. Windows PowerShell에서 `npm` 실행이 차단되면 `npm.cmd run dev`를 사용합니다.

```sh
npm run check
```

`check`는 공개 데모를 `dist/`에 빌드하고 HTTP 동작 테스트를 실행합니다. `dist/`는 공개 데모 전용입니다. 링크로 제공하는 샘플 이미지는 `samples/`에서 서버가 읽으며 `dist/`에 복사하지 않습니다.

## 샘플 링크 발급과 폐기

서버를 실행한 상태에서 별도 터미널로 다음 명령을 실행합니다.

```sh
npm run links -- issue sample-a
npm run links -- issue sample-b
npm run links -- issue sample-pdf
npm run links -- revoke sample-a
```

`issue`는 새 URL을 한 번 출력합니다. 링크는 발급 후 30일에 만료합니다. 같은 샘플에 다시 발급하면 이전 링크는 즉시 무효가 됩니다. `revoke`는 현재 링크를 폐기합니다. 링크 정보는 Git에서 제외한 `private/links.json`에 보관하며 **원본 토큰 대신 SHA-256 해시**만 저장합니다. 만료 시각이 없는 이전 버전 링크는 더 이상 열리지 않으므로 새로 발급해야 합니다. 배포 주소를 출력하려면 `BASE_URL` 환경 변수를 설정합니다. 명령 출력에 나타난 URL은 링크를 받을 사람에게만 전달하고 로그에 복사하지 않습니다.

링크를 가진 누구나 해당 안내장을 볼 수 있습니다. 현재 구현은 두 샘플 이미지, 샘플 PDF와 로컬 PNG 한 장의 검증용이며 운영용 업로드·관리 기능은 없습니다. 공개 데모 `/`와 `/sample-notice.svg`는 화면 검증용으로만 유지합니다.

PDF 샘플 링크는 2페이지짜리 가상 문서를 브라우저 안에서 렌더링합니다. PDF.js 라이브러리와 worker를 같은 서버에서 제공하므로 별도 PDF 앱이나 외부 CDN 요청이 필요하지 않습니다. 샘플은 코드로 생성하며 실제 학생 정보가 없습니다. 모바일 브라우저 동작은 별도로 확인해야 합니다.

유효한 링크의 화면에는 파일 저장 버튼이 있습니다. 샘플 A·B는 SVG 원본이므로 `.svg`, 로컬 PNG는 `.png`, PDF는 `.pdf`로 내려받습니다. 폐기되거나 만료된 링크에서는 다운로드도 차단됩니다. 저장된 파일은 받는 사람의 기기에 남으므로 링크 폐기로 이미 내려받은 사본을 지울 수는 없습니다.

## 로컬 PNG 파일 테스트

`uploads/testImage2.png`를 넣고 서버를 실행합니다. `uploads/`는 Git에서 제외하며 공개 정적 빌드에도 들어가지 않습니다. 파일명과 캡처에는 학생 이름을 넣지 않습니다. 별도 터미널에서 다음 명령으로 링크를 발급합니다.

```sh
npm run links -- issue local-image
```

출력된 주소를 이 컴퓨터의 브라우저에서 열면 긴 PNG를 화면 폭에 맞춰 읽을 수 있습니다. 브라우저의 기본 확대 기능을 사용할 수 있습니다. 테스트 후 다음 명령으로 링크를 폐기합니다.

```sh
npm run links -- revoke local-image
```

기본 서버는 `127.0.0.1`에만 연결되므로 휴대폰에서 직접 열려면 별도의 접속 설정이 필요합니다. 개인정보가 있는 파일을 공개 배포하거나 PR에 첨부하기 전에 접근·보관 정책을 검토해야 합니다.

## 30일 관리 복사본 등록

기존 로컬 절차에서는 PNG·JPG·PDF 파일을 `uploads/`에 둔 뒤 등록합니다. 파일명에도 학생 이름을 넣지 않습니다. 등록 명령은 원본을 `private/managed/`에 무작위 이름의 복사본으로 저장하고 안내장 ID와 서버 복사본 만료 시각을 출력합니다. Git 제외 경로 `private/originals.jsonl`에는 안내장 ID, 원본 경로와 등록일을 기록합니다. 최대 파일 크기는 30 MB입니다.

```sh
npm run notices -- register uploads/file.png
npm run links -- issue <출력된-안내장-ID>
```

복사본의 보관기간은 **등록 시각부터 30일**입니다. 링크는 발급 후 30일 이내에서 복사본 만료 시각까지만 유효합니다. 재발급해도 복사본 보관기간은 늘어나지 않습니다. 서버는 시작할 때와 실행 중 1분마다 만료 복사본을 정리합니다. 서버가 꺼져 있던 동안 만료된 파일은 다음 시작 때 삭제됩니다. 수동 정리도 가능합니다.

```sh
npm run notices -- purge
```

`npm run notices -- originals`로 미삭제 PC 원본을 확인합니다. 운영자가 원하는 시점에 해당 파일을 직접 삭제한 뒤 `npm run notices -- confirm-deleted <안내장-ID>`를 실행할 수 있습니다. 파일이 남아 있으면 삭제 확인은 실패합니다. 등록은 성공했지만 원본 기록에 실패했다면 출력된 복구 명령 `npm run notices -- record <안내장-ID> uploads/file.png`를 실행합니다. 원본 경로가 출력되는 명령 결과와 `private/originals.jsonl`을 공개 PR·로그·화면 캡처에 넣지 않습니다.

`uploads/`의 사용자 원본은 등록·정리 과정에서 자동 삭제하지 않습니다. 관리 복사본과 등록 기록은 Git 및 공개 `dist/`에서 제외됩니다. 실제 안내장 자료는 현재 로컬 검증용이며 인터넷 배포에는 별도의 운영 점검이 필요합니다. 발송 전에는 안내장 파일과 수신자를 대조하고, 링크의 화면·다운로드가 해당 안내장만 제공하는지 확인합니다. [실제 자료 운영 기준](data-policy.md)을 참고합니다.

등록 후에는 원본 내용과 비공개 수신자 명단을 사람이 대조하고 `npm run recipient-check -- review <안내장-ID>`로 확인 기록을 남깁니다. 명단에는 이름·전화번호 대신 별도 관리 코드를 사용합니다. `npm run recipient-check -- status`는 확인 여부와 등록일을 표시합니다. 이 확인은 기존 로컬 준비 절차입니다. 순서는 [실제 안내장 준비 절차](real-notice-runbook.md)를 참고합니다.

Cloudflare에는 가상 데모와 별도로 [운영 후보 환경](cloudflare-production.md)을 준비했습니다. 학생별 웹 업로드·링크 발급 화면을 구현했으며, Cloudflare Access 설정과 가상 자료 검증 후 운영에 사용합니다.

로컬 준비가 끝난 안내장은 `npm run prepare:production-registration -- <안내장-ID>`로 수신자 대조 기록·파일 해시·만료일을 사전 검사할 수 있습니다. 결과는 Git 제외 `private/`에만 기록되고, 파일 업로드나 링크 발급은 하지 않습니다.

