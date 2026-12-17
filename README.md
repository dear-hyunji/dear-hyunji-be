# Dear Hyunji Backend

여행자가 의뢰서를 올리면 현지인이 일정을 제안하고, 여행자는 궁금한 칸부터 도장으로 열어봅니다.

Dear Hyunji의 Guest·Planner 프론트가 함께 사용하는 단일 Spring Boot 백엔드입니다.

## 구현 현황

여행자가 의뢰서를 올리고, 현지가 장소함에서 골라 제안하고, 여행자가 도장으로 열고, 후기를 남기는 흐름까지 API가 있습니다. 기준은 `develop`이고, 리뷰 중인 PR은 따로 적었습니다.

| 상태 | 영역 | 기능 | API·비고 |
|---|---|---|---|
| 완료 | 공통 | Google·Naver OAuth, Mock 로그인(`local`·`test`), 로그아웃, CSRF, Security 오류 JSON | `POST /api/auth/{provider}/mock-login`, `GET /api/csrf`, [errors.md](docs/errors.md) |
| 완료 | 공통 | 지역 조회, Swagger(`local`·`test`) | `GET /api/regions` |
| 완료 | 여행자 | 최초 설정·약관 동의, 닉네임·지역 변경 | `POST /api/me/setup`, `PATCH /api/me/nickname`, `PATCH /api/me/region` |
| 완료 | 여행자 | 의뢰서 작성·수정·삭제·복사·마감, 홈 피드·상세·내 의뢰서, 자동 마감 배치 | F-REQ-01·04·05·06 |
| 완료 | 여행자 | AI 되묻기(요청사항 확인 질문) | `POST /api/trip-requests/clarify` |
| 완료 | 여행자 | 도장 충전(멱등 키, 가짜 PG, 승인 불명 조회·복구 배치) | `POST /api/payments`, [아래 가짜 PG 범위](#가짜-pg로-검증한-범위) |
| 완료 | 여행자 | 지갑 잔액·원장 | `GET /api/me/wallet`, `GET /api/me/ledger` |
| 완료 | 여행자 | 받은 제안서 목록·상세(서버 마스킹), 전체 열기·칸 하나 열기 | `GET /api/trip-requests/{id}/proposals`, `GET /api/proposals/{id}`, `POST /api/proposals/{id}/unlocks` |
| 완료 | 여행자 | 후기·현지력 | `POST /api/proposals/{id}/reviews` |
| 완료 | 현지 | 온보딩·체험·구독, 장소함(카카오 검색·공공데이터 영업 확인), 제안서 작업본·검증·AI 추천·이동 추정·제출 | `/api/planner/me/**` |
| 완료 | 현지 | 정산 배치·월별 정산 조회 | `GET /api/planner/me/settlements` |
| 완료 | 여행자 | 열어 본 제안서 목록 | `GET /api/me/unlocked-proposals` |
| 리뷰 중 | 여행자 | 내 일정(열어 본 칸만 AI 순서 정리) | #52, `/api/me/trip-requests/{id}/my-plan` |
| 완료 | 개발 | 합성 데이터 생성기, 잠금 방식 비교 측정 | `seed` 프로필, [합성 데이터](#합성-데이터) |
| 미구현 | 현지 | 현지 홈 의뢰서 피드 | `GET /api/planner/me/feed` (지금은 404). 시연 전 필수 |
| 보류 | 여행자 | 칸 내용 단건 조회 | `GET /api/proposals/{id}/slots/{slotId}/content`. 상세가 열린 칸 장소를 함께 줘서 화면에서 쓰지 않음 |

## 기술 기준선

- Java 21
- Spring Boot 4.2.0
- Gradle 9.9.3 Wrapper
- MySQL 8.4.13 LTS (로컬 Docker)
- H2 (격리된 테스트 프로필 전용)
- Flyway
- Spring Security 세션·OAuth2 Client 기반

버전과 데이터베이스 선택 배경은 [초기 기술 기준 결정](docs/decisions/0001-initial-backend-baseline.md)에 기록되어 있습니다.

## 로컬 실행

필요한 도구는 JDK 21과 Docker Compose입니다. 시스템 Gradle은 설치하지 않아도 됩니다.

Windows PowerShell:

```powershell
Copy-Item .env.example .env
docker compose up -d
.\gradlew.bat bootRun
```

macOS/Linux:

```bash
cp .env.example .env
docker compose up -d
chmod +x gradlew
./gradlew bootRun
```

### 합성 데이터

시연·측정용 데이터를 실제 서비스(충전·의뢰서·열람·후기)로 만듭니다. `seed` 프로필을 더해 띄우면 시작할 때 한 번 만들고, 이미 있으면 건너뜁니다.

```powershell
.\gradlew.bat bootRun --args="--spring.profiles.active=local,seed"
```

- 기본: 현지 12명, 여행자 30명, 여행자당 의뢰서 2개, 여행권역 4곳. `app.seed.planners`, `app.seed.guests`, `app.seed.requests-per-guest`, `app.seed.zones`, `app.seed.random-seed`로 바꿉니다.
- 로그인: `POST /api/auth/google/mock-login?user=seed-guest-01`(여행자), `POST /api/auth/naver/mock-login?user=seed-planner-01`(현지)
- 제안서는 장소함 없이 제출본(`proposals`, `proposal_slots`)을 직접 넣고, 같은 칸으로 작업본(`draft_content`)도 만들어 현지 화면에서 열 수 있습니다. 장소 이름·좌표는 합성 값입니다.
- `prod` 프로필과 함께 띄우면 만들지 않습니다.
- 의뢰서 3개 중 1개꼴로 열람 뒤 여행 날짜를 과거로 옮겨 후기까지 남깁니다.

## 시연

### 기능 동결 기준

새 DB에서 여행자와 현지 두 계정이 화면으로 거래 한 건을 끝내고, 그 거래의 차감액·수수료·정산액이 일치하는 것을 처음 보는 사람이 재현할 수 있으면 기능을 동결합니다.

### 거래 한 건 순서

1. 백엔드(`local`)와 두 프론트(여행자 5173, 현지 5174)를 띄웁니다.
2. 여행자 A로 로그인해 최초 설정 후 의뢰서를 올립니다.
3. 현지 B로 로그인해 A의 여행권역으로 온보딩하고, 장소함에 장소를 담습니다.
4. B가 현지 홈 피드에서 A의 의뢰서를 찾아 제안서를 쓰고 검증 후 제출합니다. (피드 API 연결 전에는 이 단계에서 멈춥니다.)
5. A가 받은 제안서에서 잠긴 칸을 확인하고, 도장을 충전한 뒤 칸 하나 또는 전체를 엽니다.
6. A의 지갑 원장, 다음 날 00:30 정산 배치 뒤 B의 정산 내역에 같은 거래가 찍히는지 봅니다.
7. 여행이 끝난 의뢰서에 A가 후기를 남기고 B의 현지력이 바뀌는지 봅니다.

### 거래 한 건의 돈

1도장은 100원이고, 보너스 도장으로 연 금액도 현지 매출에 넣습니다(보너스는 플랫폼 부담). 수수료율은 열람 시점 요금제 값입니다: BASIC 50%, 체험·PREMIUM 0%.

| 예: BASIC 현지의 제안서를 10도장으로 전체 열기 | 값 | 확인할 곳 |
|---|---|---|
| 여행자 잔액 | −10도장 | `wallet_ledger_entries` `UNLOCK_ALL` |
| 열람 매출 | 1,000원 | `settlement_entries` |
| 수수료 | 500원 | 〃 |
| 현지 정산액 | 500원 | `GET /api/planner/me/settlements` |

같은 열람을 동시에 100번 보내도 차감은 한 번이고(`UnlockServiceTest`), 정산 배치를 다시 돌려도 합계는 그대로입니다(`SettlementBatchFailureTest`).

### 가짜 PG로 검증한 범위

12/2 결정으로 프로토타입은 외부 PG 대신 `FakePaymentGateway`를 씁니다. 실제 결제창은 없고 돈이 나가지 않습니다.

- 검증한 것: 서버가 상품 id로 금액을 정함, 승인 금액 ≠ 상품 금액이면 실패, 같은 `Idempotency-Key` 10번 → 결제 1건·적립 1건, 승인 응답 유실(`UNKNOWN`) 뒤 같은 키 재요청은 재승인 없이 조회로 확정, 승인 직후 서버가 멈춰 `REQUESTED`로 남은 결제는 1분 뒤 같은 키 재요청이나 복구 배치가 조회로 확정.
- 검증하지 않은 것: 외부 PG 테스트 결제창, 결제창 → 서버 승인 2단계, 환불, 웹훅. 붙일 때의 순서는 [pg-test-mode-check.md](docs/pg-test-mode-check.md)에 있습니다.
- 현지 정산금 실제 지급과 프리미엄 구독 결제는 기획부터 화면 목업입니다.

## 남은 일과 앞으로 할 일

### 12/27 시연 전

| 순서 | 일 | 담당 | 완료 기준 |
|---|---|---|---|
| 1 | 현지 홈 의뢰서 피드 API | 홍정현 (TripRequest 조회 Port는 조석래) | A의 의뢰서가 같은 권역 현지 홈에 보이고, 제안서 쓰기로 그 의뢰서 작성 화면에 들어감 |
| 2 | #52 병합 | 조석래·홍정현 | develop에서 열어 본 제안서가 마이에 보이고, 내 일정 AI 정리에 안 연 칸이 들어가지 않음 |
| 3 | 내 일정용 제출 칸 조회 Port(`MyPlanSlotReader`) 구현 | 홍정현 | #52 병합 후 앱이 기동되고 테스트용 `JdbcMyPlanSlotReader` 삭제 |
| 4 | 두 계정으로 화면에서 거래 한 건 완주 | 조석래 | 위 시연 순서 1~7을 새 DB에서 끝냄 |
| 5 | 돈 흐름 표를 실제 거래 데이터로 채우기 | 조석래 | 같은 거래의 원장·정산 내역 캡처와 숫자 일치 |
| 6 | 검증 한계 예시 두 개 준비 | 홍정현 | 정기 휴무와 겹쳐 제출이 막히는 예, 공공데이터 미매칭으로 확인 필요가 뜨는 예 |
| 7 | develop → main, README 시연 계정·영상 | 조석래·홍정현 | 기본 브랜치에서 이 README대로 재현 가능 |

### 범위 밖으로 둔 것

- 예산 초과 차단: 칸에 예상 비용 입력이 없어 지금 검증기는 예산·이동수단을 판단하지 않습니다. 기준을 정하면 제출 검증에 추가합니다.
- 식약처 레시피 재료 대조: 미구현입니다.
- SHOULD(ADR-0002): 구독 갱신 실패 처리, 장소 재검증, LLM 장애 대체, 제안 목록 N+1 개선은 시연 흐름이 끝난 뒤 착수합니다.
- LATER(ADR-0002): 후기 보상, 이상거래 탐지 고도화, DB Primary–Replica, 장소 1,000개 부하 검증은 MVP 밖입니다.
- 외부 PG 연동: 위 [가짜 PG 범위](#가짜-pg로-검증한-범위)를 보세요.

## API 문서

로컬 애플리케이션 실행 후 다음 주소에서 API 계약을 확인하고 직접 호출할 수 있습니다.

- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- Common API JSON: `http://localhost:8080/v3/api-docs/common`
- Guest API JSON: `http://localhost:8080/v3/api-docs/guest`
- Planner API JSON: `http://localhost:8080/v3/api-docs/planner`

Swagger UI 상단 문서 선택 메뉴에서 `common`, `guest`, `planner`를 전환할 수 있습니다. 표준 `XSRF-TOKEN` 쿠키와 `X-XSRF-TOKEN` 헤더를 사용하도록 설정되어 있으며, 로그인 세션이 필요한 API는 같은 브라우저의 `JSESSIONID` 쿠키를 사용합니다. OpenAPI 문서와 Swagger UI는 `local`·`test`에서만 활성화하고 `prod`에서는 비활성화합니다.

Swagger UI에서 `POST`·`PUT`·`PATCH`·`DELETE` 요청을 시험하려면 먼저 `common` 문서의 `GET /api/csrf`를 한 번 실행해 `XSRF-TOKEN` 쿠키를 발급받으세요.

`.env`는 Docker Compose가 읽습니다. Spring 실행 환경을 바꾸려면 IDE 또는 셸에 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`를 설정하세요. 기본값은 `.env.example`과 일치합니다.

`SecurityConfig`는 명시적으로 연 공개 경로 외의 `/api/**` 요청에 로그인을 요구하고, 그 밖의 주소는 거부합니다. 새 API를 추가할 때 공개 여부를 계약에 맞춰 함께 정합니다.
로그인 후에는 `GET /api/csrf`를 다시 호출해 새 `XSRF-TOKEN`을 받은 뒤 `GET /api/me`로 로그인 상태를 확인합니다.

## 테스트

```powershell
.\gradlew.bat check
```

```bash
./gradlew check
```

테스트는 `test` 프로필과 인메모리 H2를 사용하므로 로컬 MySQL 없이 실행할 수 있습니다. MySQL 전용 쿼리가 생기면 H2로 대체하지 말고 별도 MySQL 통합 테스트를 추가합니다.

## 환경변수

| 변수 | 로컬 기본값 | 설명 |
|---|---|---|
| `DB_URL` | `jdbc:mysql://localhost:3307/dear_hyunji...` | Spring JDBC URL |
| `DB_USERNAME` | `dear_hyunji` | 애플리케이션 DB 사용자 |
| `DB_PASSWORD` | `dear_hyunji_local` | 애플리케이션 DB 비밀번호 |
| `SESSION_TIMEOUT` | `30m` | 세션 미사용 만료 시간 |
| `SESSION_COOKIE_SECURE` | `false` | HTTPS 운영 환경에서는 반드시 `true` |
| `MYSQL_PORT` | `3307` | Compose 호스트 포트. 로컬 MySQL의 기본 3306과 충돌하지 않도록 분리 |
| `GOOGLE_CLIENT_ID` | (`local` 프로필 더미값) | Google OAuth 클라이언트 ID |
| `GOOGLE_CLIENT_SECRET` | (`local` 프로필 더미값) | Google OAuth 클라이언트 비밀값 |
| `NAVER_CLIENT_ID` | (`local` 프로필 더미값) | Naver OAuth 클라이언트 ID |
| `NAVER_CLIENT_SECRET` | (`local` 프로필 더미값) | Naver OAuth 클라이언트 비밀값 |
| `CURSOR_SECRET` | (`local` 프로필 기본값, 운영은 필수) | cursor 목록 서명 키, 32자 이상 |
| `AUTH_ALLOWED_REDIRECT_ORIGINS` | `http://localhost:5173,http://localhost:5174` | 로그인 성공 후 이동을 허용하는 프론트 주소 |
| `TRIAL_SUBJECT_PEPPER` | (`local` 프로필 개발값) | 무료 체험 중복 판별용 OAuth 식별자 해시 비밀값. 운영에서는 별도 비밀값 필수 |

실제 비밀값이 든 `.env`와 비밀 프로필은 커밋하지 않습니다.

`local`·`test` 이외의 프로필은 `TRIAL_SUBJECT_PEPPER` 기본값을 제공하지 않습니다. 운영 배포에서는 반드시 충분히 긴 별도 비밀값을 주입해야 하며, 누락하면 애플리케이션이 의도적으로 기동되지 않습니다.

## 구조와 계약

```text
src/main/java/com/dearhyunji/
├── DearHyunjiApplication.java
├── common/            설정, 예외, 보안, 멱등성, 시간 기술 기반
├── auth/              OAuth·세션 인증
├── member/            계정 공통 식별 정보
├── region/            지역 기준 정보
├── guest/             프로필, 요청, 제안 열람, 지갑, 결제, 후기, 일정
└── planner/           프로필, 피드, 장소함, 제안, 구독, 정산
```

각 소유 패키지는 Git에서도 구조가 유지되도록 책임만 설명하는 `package-info.java`를 포함합니다. Guest·Planner 기능 내부의 `controller`, `service`, `domain`, `repository`, `dto` 계층은 실제 기능을 구현할 때 필요한 것만 추가합니다.

백엔드의 계약 원본은 [docs](docs/README.md)에 있습니다. API 또는 상태를 바꾸는 PR은 백엔드 문서와 프론트 `src/api` 타입을 같은 작업에서 함께 갱신해야 합니다.
현재 역할별 프론트·백엔드 소유권과 MVP 범위는 [ADR-0002](docs/decisions/0002-team-ownership-and-work-scope.md)에 기록되어 있습니다.
공통 인프라 담당과 초기 정책 10건은 [ADR-0003](docs/decisions/0003-common-infrastructure-and-foundational-policies.md)에 기록되어 있습니다.

## DB 마이그레이션

마이그레이션은 `src/main/resources/db/migration`에 다음 형식으로 추가합니다.

```text
VyyyyMMddHHmmss__english_snake_case_description.sql
```

이미 공유되거나 병합된 마이그레이션은 수정하지 않고 새 파일로 보정합니다.

## 프론트 연동 전 확인할 사항

- Guest와 Planner Vite 앱은 `/api`를 `localhost:8080`으로 프록시하므로 기본 개발 흐름에는 CORS가 필요하지 않습니다.
- 두 프론트는 시작 시와 로그인·로그아웃 후 `GET /api/csrf`를 호출하고 변경 요청에 `X-XSRF-TOKEN`을 보내야 합니다. 현재 프론트 `http.ts`는 연결 PR에서 보완해야 합니다.
- 로컬 OAuth는 `localhost:8080/oauth2/authorization/{provider}`에서 시작하고 callback도 백엔드 8080을 사용합니다. 성공 후에는 서버 allowlist의 5173·5174 경로로 이동합니다.
- Guest 피드·원장과 Planner 피드는 cursor 계약으로 프론트 API 함수, 타입, Mock 서버를 연결 PR에서 동기화해야 합니다.
- 새로 발생한 미결정 사항은 [미결정 사항](docs/open-questions.md)에 기록하고 계약 확정 전 구현하지 않습니다.

협업 및 PR 규칙의 단일 원본은 [CONTRIBUTING.md](CONTRIBUTING.md)입니다.
