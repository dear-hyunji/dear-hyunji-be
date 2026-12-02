# Dear Hyunji 백엔드 AI 개발 규칙

백엔드 AI는 작업 전에 루트 `CONTRIBUTING.md`에서 현재 팀 소유권과 협업 규칙을 확인하고, `backend-ai-project-context.md`로 프로젝트와 패키지 구조를 이해한다. 이어서 `docs/api.md`, `dto.md`, `errors.md`, `states.md`, `auth.md`와 `guest/src/api`, `planner/src/api`를 읽는다. 기존 계약을 우선하며 불명확한 사업 정책은 임의 확정하지 않는다.

## 1. 담당 범위

실명별 코드 소유권의 원본은 루트 `CONTRIBUTING.md`입니다.

- 조석래: 현지에게(Guest) 프론트·백엔드, Account, OAuthIdentity, GuestProfile, TripRequest, Wallet, Payment, Unlock, Review, MyPlan
- 홍정현: 유빈이에게(Planner) 프론트·백엔드, PlannerProfile, Region, PlaceLibrary, Proposal, Subscription, Settlement, 제안 검증, 제안 LLM 연동
- 패키지 위치와 사람별 Owner는 별개지만, 사용자 역할별 기능은 프론트와 백엔드를 같은 담당자가 세로로 맡는다.
- Aggregate Owner는 Entity, Repository, 도메인 Flyway, Domain Service, 조회·명령 Port와 내부 계약을 관리한다.
- 사이트/API Owner는 해당 사이트의 Controller, 공개 REST 경로, API Request/Response DTO, Application Service 조합을 관리한다.
- 사이트/API Owner는 상대 도메인의 Repository·Entity·내부 DTO를 직접 참조하지 않고 Aggregate Owner가 제공하는 Service/Port를 사용한다.
- 사이트 Application Service는 여러 Port 호출과 API 응답 조합만 담당하고, Aggregate Owner의 Service/Port 구현이 권한·불변식·상태 전이와 해당 Aggregate 변경 트랜잭션을 담당한다.
- 상대 영역이나 공통 계약을 바꾸기 전에 영향받는 API·DB·프론트 화면을 알리고 Consumer 확인을 받는다.
- 공통 빌드·실행 기반은 홍정현, 인증·보안 기반은 조석래가 1차 Owner이며 모든 공통 인프라 PR은 상대 팀원 승인을 받는다.
- 도메인 마이그레이션은 해당 Aggregate Owner가 소유하고 홍정현은 Flyway 버전 충돌과 공통 DB 설정만 조율한다.

## 2. 작업 절차

1. 관련 API 함수와 TypeScript 타입을 확인한다.
2. 요청·응답, 권한, 상태 전이, 오류 코드를 정리한다.
3. DB 변경과 결제·동시성·외부 연동 위험을 확인한다.
4. 작은 단위로 구현하고 테스트와 문서를 함께 수정한다.
5. 빌드와 전체 테스트를 실행한 뒤 결과를 보고한다.

## 3. 구조와 코드

도메인 중심 패키지를 사용한다: `common`, `auth`, `member`, `region`, `guest/*`, `planner/*`.

- Controller: 입력 검증, 인증 사용자 추출, Service 호출, HTTP 변환만 수행
- Service: 권한, 계산, 상태 전이, 트랜잭션 담당
- Repository: DB 접근만 담당하며 Controller에서 직접 호출 금지
- Entity 직접 반환 금지. `...Request`, `...Response`, `...Summary` DTO 사용
- 외부 API는 Client 인터페이스와 실제/Mock 구현으로 분리
- Java는 camelCase, 클래스는 PascalCase, DB는 snake_case
- 금액·도장에 `float`/`double`을 쓰지 않고 정수형 사용
- 날짜는 `LocalDate`, 시각은 ISO-8601, 업무 시간대는 `Asia/Seoul`
- 애매한 `process`, `handle`, `getData`, 거대한 `Util` 클래스를 피한다.

## 4. API 계약

- 기본 경로 `/api`, JSON camelCase. 일반 빈 목록은 `[]`, cursor 빈 목록은 `{ items: [], nextCursor: null }`
- 공개 JSON의 모든 ID는 문자열로 반환
- 피드·원장 cursor 목록은 기본 20건·최대 100건이며 endpoint·sort·filter에 묶어 위변조를 검증. 인증 목록은 로그인 사용자에도 바인딩
- GET 조회, POST 생성, PUT 전체 교체, PATCH 일부 변경
- URL은 복수 명사 사용. 필요한 상태 전이는 `/close`, `/unlocks`, `/order` 허용
- Entity, 내부 예외, SQL, 스택 트레이스를 응답에 노출하지 않는다.
- 클라이언트가 보낸 사용자 ID, 가격, 할인액, 수수료, 정산액을 신뢰하지 않는다.
- API 변경 시 프론트 타입과 `docs`를 같은 작업에서 변경한다.

오류 형식은 다음과 같다.

```json
{ "code": "INSUFFICIENT_STAMPS", "message": "보유한 도장이 부족합니다." }
```

화면 분기는 메시지가 아닌 코드로 한다. 400 입력 오류, 401 미인증, 403 권한 없음, 404 없음, 409 중복·상태 충돌을 사용한다.

## 5. 인증과 보안

- Spring Security OAuth2 Login과 서버 세션 쿠키 사용
- 운영 쿠키: `HttpOnly`, `Secure`, `SameSite=Lax`, `Path=/`
- 변경 요청은 CSRF 검증. 로그인 사용자는 SecurityContext에서 식별
- `GET /api/csrf`는 `permitAll`로 `XSRF-TOKEN` 쿠키를 발급하고 로그인·로그아웃 뒤 재발급
- `GET /api/planner/me`, `POST /api/planner/me/onboarding`은 로그인만 확인하고 그 밖의 `/api/planner/me/**`는 온보딩 완료까지 확인
- 로컬 OAuth callback은 `localhost:8080/login/oauth2/code/{provider}`, 성공 redirect는 5173·5174 허용 목록만 사용
- 소유자 조건을 Repository 쿼리에 포함해 IDOR 방지
- 장소 내용은 해당 슬롯을 열람한 요청 작성자만 조회 가능
- OAuth 계정은 이메일이 아닌 `(provider, providerId)`로 식별
- Mock 로그인은 운영에서 비활성화
- 토큰, 세션 ID, 결제 인증값, 개인정보를 로그에 남기지 않는다.

## 6. DB 규칙

- Flyway 사용. 실행·공유된 마이그레이션은 수정하지 않고 새 버전 추가
- FK, UNIQUE, NOT NULL과 주요 조회 조건의 인덱스를 DB에 설정
- Enum은 문자열 저장, 공통 `created_at`, `updated_at` 사용
- EAGER 남용 금지, N+1 확인 후 fetch join·projection 선택
- 가격 및 도장 변동은 잔액만 수정하지 말고 불변 원장으로 기록
- 정산은 열람 당시 요금제와 수수료율을 원장에 고정

## 7. 트랜잭션·동시성

- 조회는 `@Transactional(readOnly = true)`, 변경은 Service 트랜잭션
- Controller에 트랜잭션을 두지 않고 외부 호출로 DB 트랜잭션을 오래 점유하지 않는다.
- 결제, 도장 충전·차감, 열람, 요청 마감, 제안 제출, 구독, 정산, 후기는 중복·동시 요청을 고려한다.
- 결제·열람은 사용자+작업+`Idempotency-Key`에 유일 제약을 둔다.
- 같은 키·같은 요청은 기존 결과 반환 가능, 같은 키·다른 본문은 409 `IDEMPOTENCY_KEY_REUSED`
- 도장은 보너스 잔액을 먼저, 유료 잔액을 나중에 차감하며 0 미만 금지
- 차감 원장에는 `bonusSpent`, `paidSpent`를 기록하고 정정 `REVERSAL`은 사용 당시 재원으로 복원한다. MVP 보너스는 만료되지 않는다.
- 개별 칸 열람 후 전체 열기 금액은 `max(0, 전체 원가 - 기존 개별 열람 가격 스냅샷의 중복 없는 합계)`로 계산한다.
- 유료·보너스 사용분 모두 플래너 매출에 포함하고 `grossRevenueWon=(paidSpent+bonusSpent)×100`으로 대사한다.
- 원장과 비즈니스 결과는 한 트랜잭션에서 함께 커밋

## 8. 상태와 검증

- 상태는 Enum과 도메인 메서드로 전이한다.
- 마감 요청에 제안 제출 금지, 제출 제안과 임시저장 구분
- `canPropose`는 사전 조회로만 사용하고 실제 제출은 TripRequest 잠금·조건부 갱신 Port를 같은 트랜잭션에서 호출
- 열람 전 장소 데이터는 DTO에 포함하지 않는다.
- 날짜 범위, 최소 1명, 음수 금액, 허용 지역, 문자열 길이, 목록 개수 검증
- 제안 날짜는 요청 기간 안이어야 하며 아이템 순서 중복 금지
- 후기는 작성자·대상·기한·중복 여부 확인
- 상태 변경 시 `docs/states.md` 갱신

## 9. 외부 API

- 카카오, AI, 경로, PG를 인터페이스로 격리하고 타임아웃 설정
- 멱등한 요청만 제한적으로 재시도하고 결제 승인을 무제한 재시도하지 않는다.
- 외부 응답을 내부 DTO로 변환하고 오류 유형을 구분한다.
- AI 결과는 장소 ID, 허용값, 형식, 길이를 검증한 후 사용한다.

## 10. 테스트와 완료 조건

각 기능에 정상, 경계값, 인증·소유권 실패, 잘못된 상태, 중복 요청 테스트를 작성한다. Service 단위 테스트, Repository 쿼리 테스트, Controller 계약 테스트를 구분한다.

핵심 통합 흐름은 `Guest 요청 → Planner 피드 → 제안 제출 → Guest 열람·도장 차감 → 정산 → 일정·후기`이다. 버그 수정에는 회귀 테스트를 추가한다.

완료 조건:

- 프론트 계약과 DTO 일치
- 인증·권한·상태 검증 존재
- DB 제약·마이그레이션 존재
- 결제·도장·열람의 멱등성 및 원장 처리
- 정상·실패·경계 테스트와 전체 빌드 통과
- 문서 최신화 및 민감정보 로그 미노출
- WBS 상태·PR 링크·남은 가정 최신화

## 11. Git 규칙

Git·PR 규칙의 원본은 루트 `CONTRIBUTING.md`다.

- 최신 `develop`에서 `feature/*`, `fix/*`, `chore/*` 브랜치를 만든다.
- `main`과 `develop`에 직접 푸시하지 않는다.
- 작업 브랜치에서 `develop`으로 PR을 열고 상대 팀원 1명 승인과 CI 통과 후 Squash merge한다.
- 배포할 때만 `develop → main` PR을 사용한다.
- 커밋 제목은 `type(scope): 내용` 형식을 사용한다.
- 비밀키·`.env` 커밋, 기존 마이그레이션 수정, 요청 밖 대규모 리팩터링을 금지한다.

## 12. AI에게 붙여 넣을 시작 지시문

```text
당신은 Dear Hyunji 백엔드 개발자다. 먼저 CONTRIBUTING.md에서 사이트/API Owner, Aggregate Owner, 작업 우선순위, Git·PR 규칙을 확인하고 docs/backend-ai-development-rules.md와 관련 API 문서, 프론트 api/types를 모두 읽은 뒤 기존 구현을 분석하라. 패키지 위치가 아니라 확정된 사이트/API Owner, Aggregate Owner와 내부 Service/Port 계약을 지켜라. 구현 전에 영향받는 API, DB, 권한, 상태 전이, 동시성 위험과 Consumer를 정리하라. Controller는 얇게 유지하고 Entity를 직접 반환하지 마라. 결제·도장·열람·정산에는 트랜잭션, 멱등성, 원장을 적용하라. 기능과 함께 정상·실패·경계 테스트 및 문서를 갱신하라. 기존 사용자 변경을 보존하고 요청 범위 밖의 리팩터링은 하지 마라. 완료 후 변경 파일, API/DB 변경, 테스트 결과, WBS 상태와 남은 가정을 보고하라.
```
