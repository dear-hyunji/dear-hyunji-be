# 협업 규칙

두 명이 같은 백엔드와 스키마를 안전하게 개발하기 위한 협업 규칙입니다. Git·PR·코드 소유권·완료 조건은 이 문서를 원본으로 사용하고, 스프레드시트는 일정·담당·진행 상태만 관리합니다. 두 내용이 다르면 이 문서를 먼저 고친 뒤 스프레드시트를 동기화합니다.

## 작업 시작 전

1. 최신 `develop`에서 `feature/*`, `fix/*`, `chore/*` 작업 브랜치를 만듭니다.
2. 이슈 또는 PR 초안에 관련 화면·기능 ID, 우선순위, 사이트/API Owner, Aggregate Owner/Provider와 Consumer를 적습니다.
3. API, DB/Flyway, 권한, 상태 전이, 동시성, 외부 연동 영향을 먼저 적습니다.
4. `docs/backend-ai-project-context.md`와 관련 계약 문서를 확인합니다.
5. 미정 정책은 구현으로 확정하지 않고 `docs/open-questions.md`에서 합의합니다.

## 코드와 데이터 소유권

패키지 위치는 업무 구조이고 사람별 Owner와는 별개입니다. Aggregate Owner와 사이트/API Owner의 책임은 다음처럼 구분합니다.

| 역할 | 책임 |
|---|---|
| Aggregate Owner | Entity, Repository, 도메인 Flyway, Domain Service, 조회·명령 Port와 내부 계약 |
| 사이트/API Owner | 해당 사이트의 Controller, 공개 REST 경로, API Request/Response DTO, Application Service 조합 |

사이트/API Owner는 상대 Aggregate의 Repository, Entity, 내부 DTO를 직접 참조하지 않고 Aggregate Owner가 제공하는 Service/Port를 사용합니다. 공개 REST의 인증·입력·응답 조합은 사이트/API Owner가, 데이터 규칙과 상태 전이의 정합성은 Aggregate Owner가 책임집니다.

- 사이트 Application Service는 여러 Port 호출과 API 응답 조합을 담당하며 상대 Aggregate를 직접 변경하지 않습니다.
- Aggregate Owner의 Service/Port 구현은 권한·불변식·상태 전이를 검증하고 해당 Aggregate 변경 트랜잭션을 소유합니다.

| Owner | 소유 도메인 |
|---|---|
| 조석래 | Account, OAuthIdentity, GuestProfile, TripRequest, Wallet, Payment, Unlock, Review, MyPlan |
| 홍정현 | PlannerProfile, Region, PlaceLibrary, Proposal, Subscription, Settlement, 제안 검증, 제안 LLM 연동 |

- Guest 앱(현지에게)은 프론트와 백엔드 모두 조석래가 담당합니다.
- Planner 앱(유빈이에게)은 프론트와 백엔드 모두 홍정현이 담당합니다.
- 상대 사이트의 데이터가 필요한 API는 사이트 담당자가 Controller와 공개 REST를 구현하고, 데이터 Owner가 제공하는 Service/Port를 사용합니다.
- 소유권을 바꾸려면 두 명이 먼저 합의하고 이 문서, 관련 기술 문서, WBS를 함께 수정합니다.

도메인 간 확정된 내부 조회 계약은 `docs/backend-ai-project-context.md`의 “패키지 간 의존 관계와 내부 계약”을 따릅니다. 계약 변경은 Owner가 제안하고 Consumer가 확인한 뒤 진행합니다.

## 브랜치와 PR

- `main`과 `develop`에는 직접 푸시하거나 직접 커밋하지 않습니다.
- 작업 브랜치는 최신 `develop`에서 `feature/*`, `fix/*`, `chore/*` 형식으로 만듭니다.
- 일반 흐름은 `작업 브랜치 → develop PR → 상대 팀원 1명 승인 + CI 통과 → Squash merge`입니다.
- 배포할 때만 `develop → main` PR을 만듭니다. 이 PR도 리뷰와 CI를 통과해야 합니다.
- 한 PR에는 하나의 사용자 흐름 또는 하나의 기반 변경만 담습니다.
- GitHub의 `main`·`develop` 보호 규칙에서 직접 푸시를 막고 `Backend CI / check`와 승인 1명을 필수로 설정합니다.

## 커밋

커밋 제목은 `type(scope): 내용` 형식을 사용합니다.

- `type`: `feat`, `fix`, `test`, `refactor`, `docs`, `chore`
- `scope`: `auth`, `guest`, `planner`, `trip-request`, `proposal`, `wallet`, `common`, `infra`, `docs` 등 변경 도메인
- 예시: `feat(trip-request): 여행 요청 등록 API 구현`
- 서로 다른 목적의 변경은 별도 커밋으로 나눕니다.

## API와 도메인 변경

- Owner가 변경안을 제안하고 Consumer가 영향과 계약을 확인합니다.
- Aggregate Owner는 도메인 규칙과 내부 Port를, 사이트/API Owner는 Controller와 공개 REST 계약을 수정합니다.
- 공개 계약 변경은 백엔드 `docs`와 두 프론트의 `src/api` 타입을 같은 PR 또는 연결된 PR에서 동기화합니다.
- 내부 Service/Port와 공개 REST API를 구분하고, 도메인 간 API DTO나 Entity를 공유하지 않습니다.
- 교차 도메인 변경에는 접점 계약 테스트를 포함합니다.
- 중요한 기술 결정은 `docs/decisions`에, 일정·담당·차단 사유는 스프레드시트에 기록합니다.

다음 공유 지점은 수정 전에 상대 팀원에게 알리고 반드시 상호 리뷰합니다.

- `build.gradle`, Gradle Wrapper
- `application*.yml`, `docker-compose.yml`, `.github/workflows/**`
- `common/security`, `common/exception`
- `docs/api.md`, `dto.md`, `errors.md`, `states.md`, `auth.md`
- 모든 Flyway 마이그레이션

`common`에는 실제로 둘 이상의 도메인이 사용하는 기술 코드만 둡니다. 업무 개념을 충돌 회피 목적으로 `common`에 옮기지 않습니다.

## 공통 인프라 소유권

| 영역 | 1차 Owner | 필수 Reviewer | 범위 |
|---|---|---|---|
| 빌드·실행 기반 | 홍정현 | 조석래 | Gradle, CI, Docker Compose, `application*.yml`, JPA·Flyway 기반, `common/config`, `common/time`, 전역 예외 변환 기반 |
| 인증·보안 기반 | 조석래 | 홍정현 | Spring Security, OAuth2, Session, CSRF, `common/security`, 공통 멱등성 기반 |
| 도메인 마이그레이션 | 해당 Aggregate Owner | 상대 팀원 | 업무 테이블·제약·인덱스와 마이그레이션 승인 |

- 도메인 ErrorCode는 해당 Aggregate Owner가 제안하고 전역 변환 구조는 홍정현이 관리합니다.
- 홍정현의 Flyway 조율 책임은 버전 충돌 확인과 공통 DB 설정이며, 다른 Aggregate 마이그레이션의 승인권을 뜻하지 않습니다.
- 공통 인프라 변경은 위 Owner가 작성하더라도 상대 팀원 1명의 승인을 반드시 받습니다.

## 구현 우선순위와 식별자

| 우선순위 | 범위 |
|---|---|
| MUST | 핵심 E2E와 기본 보안 |
| SHOULD | 항목별 열기, MyPlan, 구독 실패 처리, 장소 재검증, LLM fallback, N+1 개선 |
| LATER | 후기 보상, 이상거래 탐지 고도화, DB Primary–Replica, 장소 1,000개 부하 검증 |

SHOULD는 1차 시연의 MUST 흐름을 완료한 뒤 착수하고, LATER는 MVP 범위에서 제외합니다. 상세 결정 배경과 화면·기능 식별자는 `docs/decisions/0002-team-ownership-and-work-scope.md`에 기록합니다.

## DB 변경

- Hibernate는 모든 프로필에서 `ddl-auto=validate`, `generate-ddl=false`를 유지합니다.
- 파일명은 `VyyyyMMddHHmmss__english_snake_case_description.sql`을 사용합니다.
- 기능·Entity 변경과 해당 Flyway 마이그레이션은 같은 PR에 포함합니다.
- 같은 초 단위 버전이 생기면 PR 병합 전에 새 타임스탬프로 바꿉니다.
- 이미 공유되거나 적용된 마이그레이션은 수정하지 않고 새 버전으로 보정합니다.
- 한 PR에는 하나의 스키마 목적만 담고, FK·UNIQUE·NOT NULL·조회 인덱스를 함께 검토합니다.
- 결제·열람·요청 마감·원장 동시성은 MySQL Testcontainers 통합 테스트로 검증하며 H2만으로 대체하지 않습니다.

## API와 보안

- Entity를 응답으로 직접 반환하지 않습니다.
- 가격, 사용자 ID, 수수료, 정산액 등 클라이언트 입력을 신뢰하지 않습니다.
- 공개 API, 인증 API, 소유권 조건을 PR 설명에 적습니다.
- 세션 기반 인증이므로 변경 요청의 CSRF 검증을 비활성화하지 않습니다.
- 비밀키, 세션 ID, 결제 인증값, 개인정보를 코드·로그·PR에 남기지 않습니다.

## Definition of Done

```powershell
.\gradlew.bat check
git diff --check
```

- 관련 정상·실패·경계·인증·소유권 테스트와 전체 CI가 통과했습니다.
- API/DTO/상태 변경 시 백엔드 문서와 프론트 타입을 동기화했습니다.
- DB 변경 시 새 Flyway 파일, 제약·인덱스, 롤백 대신 사용할 보정 방법을 설명했습니다.
- 가격·권한·마스킹·상태 전이를 서버에서 다시 검증했습니다.
- 교차 도메인 변경은 Owner 제안, Consumer 확인, 접점 계약 테스트를 마쳤습니다.
- `.env`, IDE 설정, 생성물, 비밀값, 개인정보가 포함되지 않았습니다.
- WBS 상태, PR 링크, 남은 가정과 차단 사유를 갱신했습니다.
