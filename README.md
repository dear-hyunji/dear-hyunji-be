# Dear Hyunji Backend

여행자가 의뢰서를 올리면 현지인이 일정을 제안하고, 여행자는 궁금한 칸부터 도장으로 열어봅니다.

Dear Hyunji의 Guest·Planner 프론트가 함께 사용하는 단일 Spring Boot 백엔드입니다.

## 구현 현황

개발 순서는 의뢰서 → 제안 → 열람입니다.

| 상태 | 기능 | 비고 |
|---|---|---|
| 완료 | Google·Naver OAuth 로그인, 로그아웃 | `GET /oauth2/authorization/{provider}`, `POST /api/auth/logout` |
| 완료 | Mock 로그인 (`local`·`test` 전용) | `POST /api/auth/{provider}/mock-login` → 204 |
| 완료 | 로그인 상태·CSRF 토큰 | `GET /api/me`, `GET /api/csrf` |
| 완료 | 지역 조회 | `GET /api/regions` |
| 완료 | Swagger·OpenAPI 문서 | `local`·`test` 전용 |
| 완료 | Security 401·403·CSRF 오류 JSON 응답 | [errors.md](docs/errors.md) |
| 완료 | 여행자 최초 정보 설정·약관 동의 이력 | `POST /api/me/setup` |
| 완료 | 지갑 원장 (적립·차감·취소, 동시 차감 잠금) | 서비스 계층만, API는 결제·열람에서 연결 |
| 완료 | 여행 의뢰서 작성·홈 피드·상세·내 의뢰서 | F-REQ-01, F-REQ-04 |
| 완료 | 도장 충전 상품·충전 결제 (멱등성, 가짜 PG) | `GET /api/charge-packages`, `POST /api/payments` |
| 예정 | 제안 작성·조회, 칸 열람(도장 차감) | 의뢰서 이후 |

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
- 제안서는 장소함 없이 제출본(`proposals`, `proposal_slots`)만 직접 넣습니다. 장소 이름·좌표는 합성 값입니다.
- 의뢰서 3개 중 1개꼴로 열람 뒤 여행 날짜를 과거로 옮겨 후기까지 남깁니다.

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
