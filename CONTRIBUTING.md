# 협업 규칙

두 명이 같은 공통 파일과 스키마를 동시에 수정하면서 생기는 충돌을 줄이기 위한 최소 규칙입니다.

## 작업 시작 전

1. `docs/backend-ai-project-context.md`와 관련 계약 문서를 읽습니다.
2. 이슈 또는 PR 초안에 작업 소유 영역을 `Guest`, `Planner`, `Common` 중 하나로 적습니다.
3. API, DB, 권한, 상태 전이, 외부 연동 영향을 먼저 적습니다.
4. 미정 정책은 구현으로 확정하지 않고 `docs/open-questions.md`에서 합의합니다.

## 브랜치와 커밋

- `main`에 직접 커밋하지 않습니다.
- 브랜치는 `feature/guest-wallet`, `feature/planner-proposal`, `fix/payment-duplicate`, `chore/ci`처럼 만듭니다.
- 커밋은 `feat(guest): 여행 요청 등록 API 구현`, `chore: Gradle 설정 정리` 형식을 권장합니다.
- 한 PR에는 하나의 사용자 흐름 또는 하나의 기반 변경만 담습니다.

## 코드 소유 방식

한 기능의 Controller, Service, Domain, Repository, DTO, 테스트는 한 사람이 세로로 맡습니다. Guest와 Planner는 상대 영역의 Controller나 DTO를 직접 참조하지 않습니다.

다음 공유 지점은 수정 전에 상대 팀원에게 알리고 반드시 상호 리뷰합니다.

- `build.gradle`, Gradle Wrapper
- `application*.yml`, `docker-compose.yml`
- `common/security`, `common/exception`
- `docs/api.md`, `dto.md`, `errors.md`, `states.md`, `auth.md`
- 모든 Flyway 마이그레이션

`common`에는 실제로 둘 이상의 도메인이 사용하는 기술 코드만 둡니다. 업무 개념을 충돌 회피 목적으로 `common`에 옮기지 않습니다.

## DB 변경

- 파일명은 `VyyyyMMddHHmmss__english_snake_case_description.sql`을 사용합니다.
- 같은 초 단위 버전이 생기면 PR 병합 전에 새 타임스탬프로 바꿉니다.
- 이미 공유되거나 병합된 마이그레이션은 절대 수정하지 않습니다.
- 한 PR에는 하나의 스키마 목적만 담고, FK·UNIQUE·NOT NULL·조회 인덱스를 함께 검토합니다.
- Entity 자동 생성으로 스키마를 관리하지 않습니다. 로컬 프로필도 `ddl-auto=validate`를 유지합니다.

## API와 보안

- Entity를 응답으로 직접 반환하지 않습니다.
- 가격, 사용자 ID, 수수료, 정산액 등 클라이언트 입력을 신뢰하지 않습니다.
- 공개 API, 인증 API, 소유권 조건을 PR 설명에 적습니다.
- 세션 기반 인증이므로 변경 요청의 CSRF 검증을 비활성화하지 않습니다.
- 비밀키, 세션 ID, 결제 인증값, 개인정보를 코드·로그·PR에 남기지 않습니다.

## 완료 전 확인

```powershell
.\gradlew.bat check
git diff --check
```

- 정상·실패·경계·권한 테스트가 필요한지 확인합니다.
- 계약 변경 시 백엔드 `docs`와 프론트 타입을 함께 수정합니다.
- DB 변경 시 새 Flyway 파일과 롤백/보정 방법을 PR에 설명합니다.
- `.env`, IDE 설정, 생성물, 비밀값이 포함되지 않았는지 확인합니다.
