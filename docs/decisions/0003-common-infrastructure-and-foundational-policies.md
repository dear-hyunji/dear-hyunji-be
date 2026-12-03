# ADR-0003: 공통 인프라 소유권과 초기 정책 확정

- 상태: 승인
- 날짜: 2026-12-01

## 배경

초기 세팅 이후 공통 인프라의 1차 담당과 Wallet, 인증, 상태, 구독, 목록 계약에 10개의 미결정 항목이 남아 있었습니다. 기능별 구현이 서로 다른 가정을 코드와 Flyway에 고정하지 않도록 구현 전에 기준을 확정합니다.

## 공통 인프라 소유권

| 영역 | 1차 Owner | 필수 Reviewer | 책임 |
|---|---|---|---|
| 빌드·실행 기반 | 홍정현 | 조석래 | Gradle, CI, Docker Compose, `application*.yml`, JPA·Flyway 기반, `common/config`, `common/time`, 전역 예외 변환 기반 |
| 인증·보안 기반 | 조석래 | 홍정현 | Spring Security, OAuth2, Session, CSRF, `common/security`, 공통 멱등성 기반 |
| 도메인 마이그레이션 | 해당 Aggregate Owner | 상대 팀원 | 업무 테이블·제약·인덱스와 마이그레이션 승인 |

- 도메인 ErrorCode는 해당 Aggregate Owner가 제안하고 전역 변환 구조는 홍정현이 관리합니다.
- 홍정현은 Flyway 버전 충돌과 공통 DB 설정을 조율하며 다른 Aggregate 마이그레이션의 승인권을 갖지 않습니다.
- 모든 공통 인프라 PR은 상대 팀원 1명의 승인을 받아야 합니다.

## 정책 결정

### 1. 도장 차감과 정정

- 보너스 잔액을 먼저, 유료 잔액을 나중에 차감합니다.
- 열람 원장에 `bonusSpent`, `paidSpent`를 각각 저장합니다.
- `REVERSAL`은 사용 당시 유료·보너스 재원으로 복원하며 MVP 보너스 도장은 만료되지 않습니다.
- MVP에는 현금 환불을 포함하지 않습니다.

### 2. Planner 온보딩 전 접근

- 미온보딩 Planner는 Planner 전용 경로 중 `GET /api/planner/me`, `POST /api/planner/me/onboarding`만 사용할 수 있습니다.
- 공개 `GET /api/regions`, `GET /api/csrf`, 인증·로그아웃은 온보딩 여부와 무관합니다.
- 그 밖의 `/api/planner/me/**`는 로그인과 온보딩 완료를 모두 요구합니다.

### 3. CSRF

- `GET /api/csrf`는 `permitAll`, `204 No Content`이며 `HttpOnly=false`인 `XSRF-TOKEN` 쿠키를 발급합니다.
- 두 프론트는 `credentials: include`를 사용하고 변경 요청에 `X-XSRF-TOKEN`을 보냅니다.
- 로그인·로그아웃 뒤에는 token을 다시 조회합니다.

### 4. OAuth 개발 경로

- 로컬 canonical callback은 `http://localhost:8080/login/oauth2/code/{provider}`입니다.
- 프론트는 백엔드 `/oauth2/authorization/{provider}`에서 로그인을 시작합니다.
- 성공 후 Guest 5173 또는 Planner 5174의 서버 허용 목록 경로로만 이동합니다.

### 5. 공개 ID

Java 내부 타입과 무관하게 모든 공개 JSON ID는 문자열로 반환합니다.

### 6. 세션 만료

미사용 만료 기본값은 30분이며 `SESSION_TIMEOUT`으로 환경별 조정합니다.

### 7. 여행 요청 자동 마감

- 마지막 권역 종료일 23:59(Asia/Seoul)에 자동 마감합니다. 여행 중에도 남은 일정 제안을 받기 위해서이며 유빈이는 그 전에 직접 마감할 수 있습니다(2026-12-03 변경, 기존: 출발일 전날 00:00).
- DB에는 `auto_close_at`을 저장하고 API는 ISO-8601 `autoCloseAt`을 반환합니다.
- 배치는 `OPEN` 조건부 업데이트로 제안 제출과의 경합을 처리합니다.

### 8. 장소 카테고리 DB 코드

`RESTAURANT`, `CAFE`, `ACCOMMODATION`, `ATTRACTION`, `ACTIVITY`, `SHOPPING`을 사용하고 화면 한글명은 별도 매핑합니다.

### 9. PREMIUM 상품

- 9,900원은 MVP 시연용 seed 값이며 코드에 하드코딩하지 않습니다.
- 실결제 가격은 PG 연동 전에 팀이 별도로 승인합니다.
- 기간은 결제 시각부터 다음 달 같은 날짜·시각까지이고, 같은 날짜가 없으면 다음 달 말일로 보정합니다. `periodEndAt`은 다음 기간 시작을 가리키는 exclusive 시각입니다.

### 10. Cursor 페이지네이션

- 첫 구현부터 `GET /api/trip-requests`, `GET /api/me/ledger`, `GET /api/planner/me/feed`에 적용합니다.
- 기본 20건, 최대 100건입니다.
- cursor는 endpoint 버전, sort·filter, 마지막 정렬 키와 ID를 포함하고 서버가 위변조를 검증합니다. 인증 목록은 로그인 subject에도 묶습니다.
- Guest 피드와 원장은 `CursorPage<T>`, Planner 피드는 기존 전체 집계와 현재 페이지 `items`, `nextCursor`를 반환합니다.
- 잘못되거나 다른 조건에서 재사용된 cursor는 400 `INVALID_CURSOR`입니다.

## 결과

- `api.md`, `dto.md`, `states.md`, `auth.md`, `errors.md`가 이 결정을 계약 원본으로 반영합니다.
- Guest 피드와 원장의 배열 응답이 envelope로 바뀌므로 Guest 프론트 API·타입·Mock 수정이 필요합니다.
- Planner `FeedSummary`에는 `nextCursor`가 추가됩니다.
- 현재 백엔드는 기능 구현 전 기준선이므로 CSRF endpoint, OAuth handler, 도메인 Entity·Port는 각 기능 PR에서 이 계약에 맞춰 구현합니다.
