# Dear Hyunji 프로젝트 및 백엔드 패키지 설명

이 문서는 백엔드 AI가 Dear Hyunji 서비스의 목적과 전체 구조를 이해하기 위한 컨텍스트 문서다. 사람별 소유권과 Git·PR 규칙은 루트 `CONTRIBUTING.md`, 개발 규칙은 `backend-ai-development-rules.md`, 세부 계약은 `api.md`, `dto.md`, `errors.md`, `states.md`, `auth.md`를 함께 참고한다.

## 1. 프로젝트 개요

Dear Hyunji는 여행자가 지역과 일정, 인원, 예산, 여행 성향을 담은 **여행 요청서**를 등록하면 해당 지역의 **플래너**가 여행 제안서를 작성하는 양면 여행 플랫폼이다.

플래너가 작성한 제안서의 일부 장소는 블라인드 상태로 제공된다. 여행자는 서비스 내 재화인 **도장**을 사용해 제안 전체 또는 개별 장소를 열람한다. 열람 매출은 플래너의 정산 데이터에 반영된다. 여행자는 여러 제안에서 열람한 장소를 조합해 자신만의 일정을 만들고 여행 후 후기를 작성할 수 있다.

서비스 역할은 다음 두 가지다.

- Guest: 여행을 계획하고 플래너의 제안을 구매·열람하는 일반 사용자
- Planner: 지역 정보를 바탕으로 여행 제안서를 작성하고 열람 매출을 정산받는 사용자

하나의 계정이 Guest 정보와 Planner 정보를 각각 가질 수 있다. 인증 계정, Guest 프로필, Planner 프로필을 동일 개념으로 합치지 않는다.

## 2. 프론트엔드 구성

현재 저장소에는 두 개의 독립 Vue 3 + Vite + TypeScript 앱이 있다.

```text
dear-hyunji-fe/
├── guest/                 여행자용 프론트엔드, 기본 포트 5173
│   └── src/
│       ├── api/           Guest API 함수, DTO 타입, Mock 서버
│       ├── components/    공통 UI 컴포넌트
│       ├── lib/           세션, 레이아웃, 포맷 유틸리티
│       ├── router/        Guest 화면 라우팅과 인증 가드
│       └── views/         로그인, 여행 요청, 제안, 결제, 후기 등
├── planner/               플래너용 프론트엔드, 기본 포트 5174
│   └── src/
│       ├── api/           Planner API 함수, DTO 타입, Mock 서버
│       ├── components/    장소 검색, 장소 추가 등 UI
│       ├── lib/           세션, 레이아웃, 포맷 유틸리티
│       ├── router/        Planner 화면 라우팅과 온보딩 가드
│       └── views/         피드, 장소함, 제안 작성, 구독, 정산 등
└── docs/                  프론트와 백엔드가 공유하는 API 계약
```

두 프론트 앱은 같은 백엔드의 `/api`를 호출한다. Guest와 Planner 백엔드를 별도 서버로 만들라는 의미가 아니다. 하나의 Spring Boot 애플리케이션 안에서 도메인과 패키지 소유권을 나누는 것을 기본으로 한다.

## 3. 핵심 사용자 흐름

```text
Guest 로그인 및 최초 설정
→ 여행 요청 작성
→ Planner의 지역별 요청 피드에 노출
→ Planner가 장소를 조합하여 제안 작성·제출
→ Guest가 제안 목록과 블라인드 상세 확인
→ 도장 충전 및 전체/개별 장소 열람
→ 열람 원장과 Planner 정산 매출 생성
→ Guest가 열람 장소로 나의 일정 구성
→ 여행 후 후기 작성 및 Planner 평점 반영
```

이 흐름을 끊어서 각각 구현하더라도 데이터와 상태 전이는 하나의 일관된 도메인 모델로 연결되어야 한다.

## 4. 핵심 도메인

| 도메인 | 책임 |
|---|---|
| Auth/Account | OAuth 공급자 계정, 로그인 세션, 로그아웃 |
| GuestProfile | 닉네임, 거주 지역, 최초 설정 여부 |
| PlannerProfile | 활동 지역, 지역 점수, 평점, 온보딩 여부 |
| Region | 플래너 피드와 여행 요청을 연결하는 서비스용 여행권역 기준정보 |
| TripRequest | 여행 기간, 인원, 예산, 목적, 제외 교통수단, 요청 상태 |
| Proposal | 여행 요청에 대한 플래너 제안, 일차, 장소 슬롯, 블라인드 가격 |
| PlaceLibrary | 플래너가 저장한 카카오 장소, 메모, 휴무일, 폐업 의심 상태 |
| Unlock | Guest가 제안 전체 또는 개별 슬롯을 열람한 기록 |
| Wallet/Ledger | 유료·보너스 도장 잔액과 모든 증감 원장 |
| Payment | 도장 충전 상품, 결제 요청 및 승인 결과 |
| MyPlan | 여러 제안에서 열람한 장소로 만든 Guest 개인 일정 |
| Review | 제안 열람 후 작성하는 후기와 평점 |
| Subscription | Planner의 BASIC/TRIAL/PREMIUM 상태, 30일 고정 무료체험과 자동 갱신 |
| Settlement | 열람 매출, 수수료, 지급액 및 지급 상태 |

## 5. 현재 팀 소유권

사용자 역할별 기능은 프론트와 백엔드를 같은 담당자가 세로로 맡습니다. 이 표의 원본은 루트 `CONTRIBUTING.md`이며, 담당 변경 시 두 문서와 WBS를 함께 수정합니다.

| 담당 | 프론트 | 백엔드 도메인 |
|---|---|---|
| 조석래 | 현지에게(Guest) | Account, OAuthIdentity, GuestProfile, TripRequest, Wallet, Payment, Unlock, Review, MyPlan |
| 홍정현 | 유빈이에게(Planner) | PlannerProfile, Region, PlaceLibrary, Proposal, Subscription, Settlement, 제안 검증, 제안 LLM 연동 |

- Aggregate Owner는 Entity, Repository, 도메인 Flyway, Domain Service, 조회·명령 Port와 내부 계약을 관리합니다.
- 사이트/API Owner는 해당 사이트의 Controller, 공개 REST 경로, API Request/Response DTO, Application Service 조합을 관리합니다.
- 상대 사이트의 데이터가 필요한 API는 사이트/API Owner가 Controller와 공개 REST를 구현하고 Aggregate Owner의 Service/Port를 사용합니다.
- 사이트 Application Service는 Port 호출과 응답 조합을, Aggregate Owner의 Service/Port 구현은 권한·불변식·상태 전이와 Aggregate 변경 트랜잭션을 담당합니다.
- 패키지 위치는 업무 구조이며, 상대 Controller·Repository·Entity·DTO를 직접 참조할 근거가 되지 않습니다.
- 공통 빌드·실행 기반은 홍정현, 인증·보안 기반은 조석래가 1차 Owner이고 도메인 마이그레이션은 해당 Aggregate Owner가 소유합니다.

## 6. 권장 백엔드 최상위 구조

아래 구조는 백엔드 프로젝트를 새로 만들 때의 권장안이다. 이미 백엔드 구조가 있다면 기존 구조를 먼저 분석하고, 기능상 문제가 없는 한 전체를 강제로 재구성하지 않는다.

```text
dear-hyunji-be/
├── build.gradle
├── settings.gradle
├── docker-compose.yml
├── src/
│   ├── main/
│   │   ├── java/com/dearhyunji/
│   │   │   ├── DearHyunjiApplication.java
│   │   │   ├── common/
│   │   │   ├── auth/
│   │   │   ├── member/
│   │   │   ├── region/
│   │   │   ├── guest/
│   │   │   └── planner/
│   │   └── resources/
│   │       ├── application.yml
│   │       ├── application-local.yml
│   │       ├── application-test.yml
│   │       └── db/migration/
│   └── test/
│       └── java/com/dearhyunji/
└── docs/
```

## 7. 권장 Java 패키지 구조

```text
com.dearhyunji
├── common
│   ├── config             JPA, Jackson, CORS, OpenAPI 설정
│   ├── exception          전역 예외 처리, ErrorCode, ErrorResponse
│   ├── response           공통 응답이 실제로 필요한 경우만 사용
│   ├── security           인증 사용자 표현, 권한 보조 코드
│   ├── idempotency        결제·열람 멱등성 처리
│   ├── time               Clock, Asia/Seoul 시간 정책
│   └── llm                외부 LLM 클라이언트·설정·연락처 가리기(Planner·Guest 공용, 소유 홍정현). 호출 제한·캐시·프롬프트는 각 기능이 가짐
├── auth
│   ├── controller         로그인 상태, 로그아웃, 개발용 Mock 로그인
│   ├── service            OAuth 계정 연결, 세션 사용자 구성
│   ├── domain             Account, OAuthIdentity
│   ├── repository
│   └── security           OAuth 성공/실패 처리, Security 설정
├── member
│   ├── domain             계정 공통 식별 정보
│   └── repository
├── region
│   ├── controller         지역 목록 API
│   ├── service
│   ├── domain
│   └── repository
├── guest
│   ├── profile            Guest 최초 설정, 닉네임, 거주 지역
│   ├── triprequest        요청 등록·조회·마감
│   ├── proposal           제안 목록·상세·열람
│   ├── wallet             도장 잔액과 원장
│   ├── payment            충전 상품과 PG 결제
│   ├── review             후기 대상 조회와 작성
│   └── myplan             열람 장소 기반 개인 일정
└── planner
    ├── profile            온보딩, 활동 지역, 지역 점수
    ├── feed               지역별 여행 요청 피드
    ├── library            저장 장소와 카카오 장소 검색
    ├── proposal           임시저장, 검증, 추천, 경로, 제출
    ├── subscription       체험·구독·자동 갱신
    └── settlement         월별 매출·수수료·지급액
```

각 기능 패키지 내부는 다음을 기본으로 한다.

```text
triprequest/
├── controller
│   └── TripRequestController.java
├── service
│   └── TripRequestService.java
├── domain
│   ├── TripRequest.java
│   └── TripRequestStatus.java
├── repository
│   └── TripRequestRepository.java
└── dto
    ├── TripRequestCreateRequest.java
    ├── TripRequestDetailResponse.java
    └── TripRequestSummary.java
```

작은 도메인은 불필요하게 빈 계층을 만들지 않아도 된다. 하지만 Controller가 Repository를 직접 호출하거나 Entity가 API DTO 역할까지 맡아서는 안 된다.

## 8. 패키지 간 의존 관계와 내부 계약

```text
Controller → Service → Domain/Repository
Service → 외부 Client 인터페이스
Guest Proposal → TripRequest, Wallet, Unlock
Planner Proposal → TripRequest, PlaceLibrary
Unlock → Proposal, Subscription
Settlement → Unlock의 정산 원천 Port
Review → Proposal, Unlock
```

확정된 도메인 간 조회 계약은 다음과 같습니다. 이름은 구현 시 Port 인터페이스의 의도를 나타내며, 공개 REST API와 구분합니다.

| 내부 계약 | Owner | Consumer | 최소 반환·규칙 |
|---|---|---|---|
| `canPropose(tripRequestRegionId, plannerId)` | 조석래 / TripRequest | 홍정현 / Proposal | 화면·제출 전 사전 조회용. `allowed`, `reason`, `requestStatus`; 상위 의뢰서 OPEN 상태, 마감 시각(`auto_close_at`) 경과, 자기 요청만 검증. 같은 권역 줄 중복 제안은 Proposal이 확인하고 `UNIQUE (trip_request_region_id, planner_id)`로 최종 보장. 이 조회 결과만으로 제출 경합을 보장하지 않음 |
| `checkAndLockForProposalSubmission(tripRequestRegionId, plannerId)` | 조석래 / TripRequest | 홍정현 / Proposal | 실제 제안 제출 트랜잭션 전용. 권역 줄의 상위 `trip_requests` 행 잠금 또는 `status=OPEN` 조건부 갱신으로 자동 마감과 직렬화(마감 상태는 의뢰서 전체에 하나). 마감이 먼저면 409 `REQUEST_CLOSED`, 제출이 먼저면 제안 저장 커밋 후 마감. `UNIQUE (trip_request_region_id, planner_id)`로 중복 제안 방지. 호출 트랜잭션에서 의뢰서를 먼저 읽었어도 잠금 뒤 의뢰서·권역 줄을 최신 값으로 다시 읽으므로, 의뢰서 수정으로 사라진 권역 줄은 404 `NOT_FOUND` |
| `findForProposal(tripRequestId, regionId)` | 조석래 / TripRequest | 홍정현 / Proposal | 임시저장·규칙 검증용 잠금 없는 읽기. 구현: `TripRequestReader` → `Optional<TripRequestView>`. 의뢰서 ID + 플래너 등록 권역으로 권역 줄을 찾고(둘 다 `TRAVEL_ZONE`이라 `region_id` 일치), 의뢰서가 없거나 그 권역 줄이 없으면 빈 값. 권역 줄 기간, `status`, `autoCloseAt`, 인원, 인당 경비, 목적 순위, 제외 이동수단, 요청사항, AI 되묻기로 확정한 조건(`clarifications[quote, question, answer]`) 반환. 제출 가능 여부는 `canPropose`, 제출은 `checkAndLockForProposalSubmission` |
| `countSubmitted(tripRequestId)`, `discardDrafts(tripRequestId)`, `holdDrafts(tripRequestId)`·`restoreDrafts(tripRequestId, drafts)`, `countSubmitted(tripRequestIds)`, `countUnread(guestProfileId, tripRequestIds)` | 홍정현 / Proposal | 조석래 / TripRequest | 구현: `TripRequestProposalPort` ← `ProposalTripRequestAdapter`. `countSubmitted`는 `SUBMITTED`·`LOCKED`·`EXPIRED`만 셈(임시저장 제외). 단건 `countSubmitted`·`discardDrafts`는 의뢰서 수정·삭제 트랜잭션용이며, `discardDrafts`는 호출자 트랜잭션 필수(`MANDATORY`)이고 권역 줄을 다시 만들기 전에 그 의뢰서의 `DRAFT` 제안서를 지움. 수정은 권역·날짜가 바뀔 때만 `holdDrafts`(행 잠금(`PESSIMISTIC_WRITE`)으로 읽어 플래너 임시저장과 겹쳐도 커밋된 내용을 받고, 지우고 내용 반환, `MANDATORY`. 지우기만 하는 구현이 끼지 않게 default 없음) → 권역 줄 재생성·flush → `restoreDrafts`(같은 권역이 남으면 새 권역 줄에 Day 순서대로 옮긴 작업본과 `notice`를 다시 만듦). 묶음 `countSubmitted(tripRequestIds)`는 내 의뢰서 목록·여행자 피드의 `proposalCount`, `countUnread`는 내 의뢰서 목록의 `unreadCount` 집계용(잠금 없는 읽기). 둘 다 요청한 ID를 키로 `Map<tripRequestId, count>`를 돌려주고 없는 키는 0으로 봄. unread 기준은 받은 제안서 목록과 같음(상세를 연 적도, 도장으로 연 적도 없는 제출된 제안서). 묶음 `countSubmitted`는 group by 쿼리 한 번, `countUnread`는 쿼리 세 번(제출본 ID, `proposal_reads`, `UnlockSummaryReader`)으로 의뢰서 수와 무관 |
| `getSubscriptionSnapshot(plannerId)` | 홍정현 / Subscription | 조석래 / Unlock, 홍정현 / Proposal | `plan`, `status`, `periodEndAt`, `feeRateBps`; Unlock은 열람 트랜잭션에서 스냅샷을 저장하고 boolean 하나로 축약하지 않음. 구현: `SubscriptionSnapshotReader` → `PlanSnapshot`. 조회 시각 기준이라 끝난 체험·구독은 배치 전에도 `BASIC`(5000bps, `periodEndAt=null`), 행이 없으면 `status=null` |
| `lockForUnlock(proposalId)` | 홍정현 / Proposal | 조석래 / Unlock | 열람 트랜잭션 전용(`MANDATORY`). 구현: `ProposalUnlockLocker` → `ProposalUnlockTarget(proposalId, plannerId, tripRequestId, tripRequestRegionId, fullPriceOriginal, firstUnlock)`. 제안서 행을 `PESSIMISTIC_WRITE`로 잠가 플래너의 임시저장·다시 제출과 직렬화하고, 첫 열람이면 `SUBMITTED`→`LOCKED`. 열람 원장과 같은 트랜잭션에서 호출하므로 열람이 롤백되면 전환도 취소. 임시저장·없는 제안서 404, `EXPIRED` 409 `INVALID_TRANSITION`. 전체 열기는 반환된 `fullPriceOriginal`을 씀 |
| `getBlindSlotIds(proposalId)` | 홍정현 / Proposal | 조석래 / Unlock | 제출본의 가린 칸 ID를 순서대로 반환(전체 열기 응답 `unlockedSlotIds`·재요청 응답용). 칸 행은 공유 잠금(MySQL `FOR SHARE`)으로 읽어 `lockForUnlock` 뒤에도 트랜잭션 첫 읽기 시점 스냅샷이 아닌 최신 칸을 봄. 구현: `ProposalBlindSlotReader` ← `ProposalBlindSlotAdapter`. 제출된 적 있는 제안서(`SUBMITTED`·`LOCKED`·`EXPIRED`)만, 임시저장·없는 제안서는 404 `NOT_FOUND`. EXPIRED도 허용해 여행이 끝난 뒤 같은 키 재요청에도 응답 |
| `getSlotPrices(proposalId)` | 홍정현 / Proposal | 조석래 / Unlock | 칸 하나 열기 가격 계산·재요청 응답용. 칸 행은 공유 잠금(MySQL `FOR SHARE`)으로 읽어 `lockForUnlock` 뒤에도 트랜잭션 첫 읽기 시점 스냅샷이 아닌 최신 칸을 봄. 구현: `ProposalSlotPriceReader` ← `ProposalSlotPriceAdapter` → `ProposalSlotPrices(fullPrice, blindSlots[slotId, price])`, 가린 칸만 Day·순서대로. 제출된 적 있는 제안서(`SUBMITTED`·`LOCKED`·`EXPIRED`)만, 임시저장·없는 제안서는 404 `NOT_FOUND`. 칸 열기 차감 = min(칸 가격, max(0, `fullPrice` - 이미 연 칸 가격 합)) |
| `getProposalCards(proposalIds)` | 홍정현 / Proposal | 조석래 / MyPage(열어 본 제안서) | 열어 본 제안서 목록 카드용. 구현: `ProposalCardReader` ← `ProposalCardAdapter` → `Map<proposalId, ProposalCard(regionId, placeCount)>`. 요청한 ID는 모두 키로 들어가고(null은 무시, 중복은 하나로, 요청 순서 유지) `regionId`는 제안서 권역, `placeCount`는 제출본 칸 수. 쿼리 2번(제안서·칸 수 집계). 없거나 임시저장인 ID가 하나라도 있으면 전체 404 `NOT_FOUND` |
| `getUnlockedSlots(guestProfileId, proposalId)` | 조석래 / Unlock | 홍정현 / Proposal | 구현: `UnlockReader` → `UnlockedSlots(allUnlocked, slotIds)`. 전체 열기면 `allUnlocked=true`, 칸 열기는 `slotIds`; 서버 마스킹은 `isUnlocked(slotId)`로 판단. Unlock이 Proposal 칸 목록을 다시 묻지 않도록(순환 의존 방지) 전체 열기는 플래그로 돌려줌. 제안서당 1회 호출, 반복 호출 금지 |
| `summarizeUnlocks(guestProfileId, proposalIds)` | 조석래 / Unlock | 홍정현 / Proposal | 받은 제안서 목록의 `fullPriceNow`·안 읽음용 배치 조회. 구현: `UnlockSummaryReader` ← `UnlockSummaryAdapter` → `Map<proposalId, UnlockSummary(allUnlocked, slotCount, slotPaid)>`. 요청한 ID는 모두 키로 들어가고 연 적 없으면 `NONE`. `slotPaid`는 열람 차감 계산(`sumPrice`)과 같은 기준이라 `fullPriceNow = 전체 열기면 0, 아니면 max(0, 전체가 - slotPaid)` |
| `findOwnerGuestProfileId(tripRequestId)` | 조석래 / TripRequest | 홍정현 / Proposal | 받은 제안서 목록의 의뢰서 주인 확인용. 구현: `TripRequestOwnerReader` ← `TripRequestOwnerAdapter` → `Optional<guestProfileId>`. 의뢰서가 없으면 빈 값(404), 주인이 아니면 Proposal이 403 |
| `findOpen(plannerId, regionId, order, after, excludedIds, limit)`·`findOpenIds(plannerId, regionId)` | 조석래 / TripRequest | 홍정현 / Planner Feed | 현지 홈 의뢰서 피드용. 구현: `FeedRequestReader`(`planner/feed/service/port`) → `List<FeedRequest(tripRequestId, startDate, endDate, women, men, budgetPerPersonWon, purposes, mustKeep, notes, autoCloseAt)>`. 여행권역 `regionId` 줄이 있는 `OPEN` 의뢰서만, `plannerId` 본인이 여행자로 쓴 의뢰서는 제외(`SELF_PROPOSAL`과 같은 기준). `startDate`·`endDate`는 그 권역 줄 기간, `purposes`는 라벨을 고른 순서대로, `mustKeep`은 상세 `tags`(예: `렌터카 안 탐`) 뒤에 되묻기 확정 조건(`원문 → 답`). `order`: `DEADLINE`=`autoCloseAt` 오름차순·같으면 id 오름차순, `LATEST`=id 내림차순. `after`(`FeedPosition(autoCloseAt, tripRequestId)`, `LATEST`는 id만 씀) 다음부터, `excludedIds` 제외, 최대 `limit`건. `findOpenIds`는 같은 조건의 ID 전부(집계용). 구현체 `TripRequestFeedAdapter`(`guest/triprequest/service`)는 자동 마감 배치 전이라도 `autoCloseAt`이 지난 의뢰서를 뺌 |
| `currentPlans(plannerIds)` | 홍정현 / Subscription | 홍정현 / Proposal | 받은 제안서 목록의 `premium` 표시용 배치 조회. 구현: `PlannerPlanReader` ← `PlannerPlanAdapter` → `Map<plannerId, PlanType>`. 요청한 ID는 모두 키로 들어가고 구독이 없거나 끝났으면 `BASIC` |
| `countUnlocks(proposalIds)` | 조석래 / Unlock | 홍정현 / Proposal | 내 제안서 목록 `unlockCount`용 배치 조회. 구현: `UnlockReader` → `Map<proposalId, 연 여행자 수>`. 요청한 ID는 모두 키로 들어가고 열람이 없으면 0. 전체·칸 열기를 가리지 않고 여행자 기준 중복 없이 셈 |
| `getSlotPlaces(slotIds)` | 홍정현 / Proposal | 조석래 / Unlock·MyPlan | 요청 순서를 보존해 제출 당시 ProposalSlot 장소 snapshot을 일괄 반환. `slotId`, `proposalId`, `requestId`, `blind`, `name`, `category`, 주소, 좌표, 전화번호, `placeUrl`, Guest 공개 `note`; 제출된 제안서 슬롯만 허용하고 하나라도 누락·임시저장이면 전체 실패. 플래너 내부 `memo` 제외. Consumer가 공개 여부 또는 `getUnlockedSlots`로 권한 확인 후 사용. 구현: `ProposalSlotPlaceReader` → `SlotPlace`. 다시 제출하면 칸 ID가 바뀌므로 열람 전 칸 ID는 404일 수 있음(열람 후 LOCKED에서는 고정) |
| `getSubmittedSlots(proposalIds)` | 홍정현 / Proposal | 조석래 / MyPlan | 내 일정 후보 칸 일괄 조회. 구현: `MyPlanSlotReader` ← `MyPlanSlotAdapter` → `List<MyPlanSlot(slotId, proposalId, visitDate, time, category, blind, hint, name, latitude, longitude)>`. 요청한 제안서 순서(null은 무시, 중복은 하나로)대로, 제안서 안에서는 Day·순서대로. 쿼리 2번(제안서·칸). 제출된 적 있는 제안서(`SUBMITTED`·`LOCKED`·`EXPIRED`)만. 가린 칸도 이름이 오며 열람 여부는 MyPlan이 `unlocks`로 판단해 이름을 가리고 LLM에 보내지 않음. 공개 칸 `hint`는 빈 문자열. 없거나 임시저장인 제안서가 하나라도 있으면 전체 404 `NOT_FOUND` |
| `getSubmittedSlotsOfTripRequest(tripRequestId)` | 홍정현 / Proposal | 조석래 / MyPlan | 이 의뢰서에 제출된 적 있는 제안서(`SUBMITTED`·`LOCKED`·`EXPIRED`) 전부의 칸. 행 모양·정렬은 `getSubmittedSlots`와 같음(제안서 ID순). 결제 전에도 공개 칸을 내 일정에 담게 하려고 추가(QA P0-03). 의뢰서 주인 확인은 MyPlan이 먼저 함. 포트 기본 구현은 빈 목록이라 `MyPlanSlotAdapter`가 덮어써야 함 |
| `getLocalScores(plannerIds)` | 조석래 / Review | 홍정현 / Proposal·PlannerProfile(내 정보) | planner별 `score`, `ratingCount`를 배치 반환. 구현: `LocalScoreReader` ← `LocalScoreAdapter` → `Map<plannerId, LocalScore(score, ratingCount)>`. 요청한 ID는 모두 키로 들어가고(null은 무시, 중복은 하나로) 후기가 없으면 `(50, 0)`. `score = round((50×5 + 반영 점수 합) / (5 + ratingCount))`(사전 평균 50, 가중치 5). 같은 여행자→같은 현지는 달마다 첫 후기만 반영 |
| `findLatestReview(plannerId)` | 조석래 / Review | 홍정현 / Proposal | 받은 제안서 상세 `review`용. 구현: `LatestReviewReader` ← `LatestReviewAdapter` → `Optional<ReviewQuote(text, meta)>`. 그 현지가 받은 후기 중 글이 있는 가장 최근 것(없으면 빈 값 → `review: null`). `text`는 연락처를 `[연락처]`로 가림, `meta`는 `닉네임 · N인 · M월 여행`(인원 = 의뢰서 여성+남성, 월 = 여행 시작일) |
| `getRegion(regionId)` | 홍정현 / Region | 조석래 / GuestProfile·TripRequest | 비활성 지역을 포함한 기존 데이터 표시용 snapshot. `id`, `code`, `name`, `type`, `parentId`, `parentCode`, `parentName`, `active` 반환 |
| `getSelectableRegion(regionId)` | 홍정현 / Region | 조석래 / GuestProfile·TripRequest, 홍정현 / PlannerProfile | 신규 등록·변경용. 활성 `TRAVEL_ZONE`과 활성 상위 `REGION_GROUP`을 검증하고 같은 snapshot 반환. 실패 시 400 `REGION_INVALID` |
| `GuestProfileReader.findByAccountId(accountId)` | 조석래 / GuestProfile | 홍정현 / PlannerProfile | Planner 온보딩·내 정보 응답용 `guestProfileId`, `accountId`, `nickname`, `regionId` snapshot. Guest Entity·Repository는 노출하지 않음 |
| `getTrialSubjectKey(accountId)` | 조석래 / Auth | 홍정현 / Subscription | 무료 체험 중복 방지용 `sha256(provider + ':' + provider_id + pepper)`만 반환. 원본 OAuth 식별자는 Subscription에 노출하지 않음 |
| `getRegisteredRegion(plannerId)` | 홍정현 / PlannerProfile | 홍정현 / Planner Feed·Proposal | 플래너가 등록한 활동 여행권역을 반환. `plannerId`, `regionId`, `regionCode`, `regionName`, `groupId`, `groupCode`, `groupName`; 실제 거주 인증을 의미하지 않음 |
| `lockForLibraryRegistration(plannerId)` | 홍정현 / PlannerProfile | 홍정현 / PlaceLibrary | 신규 등록과 archived 장소 복원 트랜잭션에서 해당 PlannerProfile 행을 `PESSIMISTIC_WRITE`로 잠그고 존재·온보딩 상태를 검증. 잠금 뒤 활성 장소 수를 확인하여 300개 제한 직렬화 |
| `getOwnedActivePlaces(plannerId, libraryPlaceIds)` | 홍정현 / PlaceLibrary | 홍정현 / Proposal | 요청 순서를 보존한 장소 snapshot 일괄 반환. `libraryPlaceId`, `kakaoPlaceId`, `name`, `category`, 주소, 좌표, 전화번호, `placeUrl`, `closedDays`, `closedDaysSource`, `closedDaysCheckedAt`, `status`, `verificationStatus`, `publicDataCheckedAt`; 플래너 내부 `memo`는 제외. 하나라도 타인 소유·보관 해제·누락이면 전체 실패 |
| `findRecommendablePlaces(plannerId)` | 홍정현 / PlaceLibrary | 홍정현 / Proposal | AI 장소 추천 후보. 구현: `RecommendablePlaceReader` → `RecommendablePlace`. 보관 해제되지 않은 `OPEN` 장소만 최근 등록 순으로 `libraryPlaceId`, `name`, `category`, `kakaoCategoryName`, `closedDays`, `memo` 반환. 추천 이유는 플래너 본인에게만 보이므로 `memo` 포함, 칸 snapshot·게스트 응답에는 넣지 않음 |
| `getSettlementSourceEntries(plannerId, settlementDate, cursor, size)` | 조석래 / Unlock | 홍정현 / Settlement | Asia/Seoul 일자 기준 `SettlementSourcePage(items, nextCursor)` 반환. 각 원천은 `sourceEntryId`, `unlockId`, `occurredAt`, `paidSpent`, `bonusSpent`, `grossRevenueWon`, `planAtUnlock`, `feeRateBps`, `entryType`, `reversalOfSourceEntryId` 포함. `grossRevenueWon=(paidSpent+bonusSpent)×100`; 보너스도 플래너 매출에 포함. UNLOCK은 양수, REVERSAL은 음수. 구현: `SettlementSourceReader` ← `SettlementSourceService` → `SettlementSourcePage(items: SettlementSourceEntry[], nextCursor)`, `entryType`은 `SettlementEntryType`. `sourceEntryId`는 원장 행 ID이고 그날(`occurredAt` 00:00 이상 다음 날 00:00 미만) 원장 ID 오름차순. 0도장 열람은 원장이 없어 빠짐. `size` 1~1000(벗어나면 400 `BAD_REQUEST`), cursor는 플래너·정산일에 묶여 다른 조건이면 400 `INVALID_CURSOR` |

- Settlement는 Unlock Entity·Repository나 일반 WalletLedger를 직접 참조하지 않고 위 정산 전용 Port만 사용합니다.
- Settlement는 `sourceEntryId`에 UNIQUE를 적용하여 같은 원천을 다시 읽어도 정산 결과를 한 번만 생성합니다.
- 보너스 사용분은 플랫폼 프로모션 부담으로 분류하되 플래너의 수수료·지급액은 유료·보너스를 합한 `grossRevenueWon`을 기준으로 계산합니다.
- Unlock Owner는 원천 누락·중복 0건과 스냅샷 계약 테스트를, Settlement Owner는 수수료·지급액 계산과 중복 정산 방지 테스트를 담당합니다.
- `원장 합계 - 정산 합계 = 0원` 대사 통합 테스트는 두 Owner가 공동으로 관리합니다.

- `guest`와 `planner`는 상대편 Controller나 DTO를 호출하지 않는다.
- 공유 데이터가 필요하면 해당 도메인의 Service 또는 명시적인 조회 인터페이스를 사용한다.
- 순환 의존이 발생하면 공통 패키지로 전부 옮기지 말고 소유 도메인을 정한 뒤 인터페이스로 연결한다.
- `common`에는 실제로 여러 도메인에서 사용하는 기술 공통 코드만 둔다. `TripRequest`, `Proposal` 같은 업무 개념을 common에 넣지 않는다.

## 9. 중요 데이터 관계

```text
Account 1 ─ 0..1 GuestProfile
Account 1 ─ 0..1 PlannerProfile
GuestProfile 1 ─ N TripRequest
TripRequest 1 ─ N Proposal
PlannerProfile 1 ─ N Proposal
Proposal 1 ─ N ProposalDay 1 ─ N ProposalSlot
GuestProfile 1 ─ 1 Wallet 1 ─ N WalletLedger
GuestProfile 1 ─ N Unlock ─ 1 Proposal/ProposalSlot
PlannerProfile 1 ─ N PlaceLibraryItem
PlaceLibraryItem 1 ─ N PlaceLibraryClosedDay
GuestProfile 1 ─ N MyPlan
Proposal 1 ─ N Review
PlannerProfile 1 ─ N SubscriptionHistory
Unlock N ─ 1 Settlement
```

실제 테이블 설계에서는 열람 당시 가격, 수수료율, 요금제를 스냅샷으로 보관한다. 현재 값만 참조하면 이후 가격 또는 구독 변경으로 과거 정산이 달라질 수 있다.

## 10. 프론트와 연결할 때의 기준

- Guest API 구현 기준: `guest/src/api/index.ts`, `guest/src/api/types.ts`
- Planner API 구현 기준: `planner/src/api/index.ts`, `planner/src/api/types.ts`
- 인증 기준: `docs/auth.md`
- 요청·응답 기준: `docs/dto.md`
- 상태 기준: `docs/states.md`
- 오류 기준: `docs/errors.md`

프론트 Mock 서버는 UX 확인용 참고자료이며 최종 보안·정합성의 기준이 아니다. 가격, 권한, 잔액, 상태 전이는 백엔드가 다시 검증한다.

공통 인프라와 초기 정책 10건의 확정 내용은 `docs/decisions/0003-common-infrastructure-and-foundational-policies.md`를 따른다.

## 11. 백엔드 AI 시작 프롬프트

```text
당신은 Dear Hyunji의 Spring Boot 백엔드 개발자다.
먼저 루트 CONTRIBUTING.md에서 역할별 프론트·백엔드 담당, 사이트/API Owner, Aggregate Owner, 우선순위와 Git·PR 규칙을 확인하라.
먼저 docs/backend-ai-project-context.md로 서비스와 권장 패키지 구조를 이해하고,
docs/backend-ai-development-rules.md 및 api/dto/errors/states/auth 문서를 읽어라.
Guest와 Planner는 별도 프론트이지만 같은 백엔드를 사용한다.
Account, GuestProfile, PlannerProfile을 구분하고 도메인 소유권과 패키지 의존 방향을 지켜라.
상대 사이트의 데이터는 Controller나 DTO가 아니라 확정된 Service/Port 계약으로 조회하라.
프론트의 src/api/index.ts와 types.ts를 연동 참고자료로 확인하고, 백엔드 docs 계약과 차이가 있으면 연결 PR로 동기화하라.
현재 백엔드 코드가 있다면 권장 구조로 무조건 재작성하지 말고 기존 구조와 사용자 변경을 보존하라.
구현 전 관련 사용자 흐름, 패키지, 엔티티 관계, API, 권한, 상태 전이, 트랜잭션 위험을 설명한 뒤 작업하라.
```
