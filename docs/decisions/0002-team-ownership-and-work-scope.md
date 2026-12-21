# ADR-0002: 역할별 소유권과 MVP 작업 범위

- 상태: 승인
- 날짜: 2026-12-01

## 배경

두 명이 Guest와 Planner 기능을 동시에 구현할 때 프론트 담당과 백엔드 Aggregate 담당이 어긋나면 화면·API 조율과 Flyway 충돌이 늘어납니다. 스프레드시트에서 담당, 교차 도메인 접점, MVP 우선순위, 화면·기능 ID를 합의했고 이를 저장소 기준으로 고정합니다.

## 결정

### 역할별 세로 소유

- 조석래는 현지에게(Guest) 프론트와 백엔드를 담당합니다.
- 홍정현은 유빈이에게(Planner) 프론트와 백엔드를 담당합니다.
- 조석래는 Account, OAuthIdentity, GuestProfile, TripRequest, Wallet, Payment, Unlock, Review, MyPlan을 소유합니다.
- 홍정현은 PlannerProfile, Region, PlaceLibrary, Proposal, Subscription, Settlement, 제안 검증, 제안 LLM 연동을 소유합니다.
- Aggregate Owner는 Entity, Repository, 도메인 Flyway, Domain Service, 조회·명령 Port와 내부 계약을 소유합니다.
- 사이트/API Owner는 해당 사이트의 Controller, 공개 REST 경로, API Request/Response DTO, Application Service 조합을 소유합니다.
- 상대 사이트의 데이터가 필요한 API는 사이트/API Owner가 Controller와 공개 REST를 구현하고 Aggregate Owner의 Service/Port를 사용합니다.
- 사이트 Application Service는 Port 호출과 응답 조합을, Aggregate Owner의 Service/Port 구현은 권한·불변식·상태 전이와 Aggregate 변경 트랜잭션을 담당합니다.

실행 중인 소유권 표와 변경 절차의 원본은 루트 `CONTRIBUTING.md`입니다.

### 내부 접점

다음 계약으로 도메인 간 직접 참조를 막습니다.

- 조석래 TripRequest → 홍정현 Proposal: `canPropose(tripRequestRegionId, plannerId)`
- 조석래 TripRequest → 홍정현 Proposal: `checkAndLockForProposalSubmission(tripRequestRegionId, plannerId)`
- 홍정현 Subscription → 조석래 Unlock·홍정현 Proposal: `getSubscriptionSnapshot(plannerId)`
- 홍정현 Proposal → 조석래 Unlock: `getProposalBasePrice(proposalId, slotId?)` (2026-12-08 #23·후속 PR에서 `lockForUnlock`의 `fullPriceOriginal`과 `getBlindSlotIds(proposalId)`로 대체)
- 조석래 Unlock → 홍정현 Proposal: `getUnlockedSlotIds(guestProfileId, proposalId)` (2026-12-08 #23에서 `getUnlockedSlots` → `UnlockedSlots(allUnlocked, slotIds)`로 변경)
- 홍정현 Proposal → 조석래 Unlock·MyPlan: `getSlotPlaces(slotIds)`
- 조석래 Unlock → 홍정현 Settlement: `getSettlementSourceEntries(plannerId, settlementDate, cursor, size)`
- 조석래 Review → 홍정현 Proposal: `getLocalScores(plannerIds)`
- 홍정현 Region → 조석래 GuestProfile·TripRequest: `getRegion(regionId)`
- 조석래 GuestProfile → 홍정현 PlannerProfile: `GuestProfileReader.findByAccountId(accountId)`
- 조석래 Auth → 홍정현 Subscription: `getTrialSubjectKey(accountId)`
- 홍정현 PlannerProfile → 홍정현 Planner Feed·Proposal: `getRegisteredRegion(plannerId)`

반환값과 검증 규칙은 `docs/backend-ai-project-context.md`를 따릅니다.

정산 원천의 누락·중복과 스냅샷 계약 테스트는 Unlock Owner, 수수료·지급액 계산과 중복 정산 방지는 Settlement Owner가 담당합니다. 원장과 정산의 대사 차이 0원 통합 테스트는 두 Owner가 공동으로 관리합니다.

- 제안 대상은 의뢰서의 권역 한 줄(`trip_request_regions.id`)입니다. 현지 한 명은 권역 한 줄에 제안서 하나만 낼 수 있습니다: `UNIQUE (trip_request_region_id, planner_id)` (2026-12-03 변경, 기존: 의뢰서 단위).
- `canPropose`는 사전 조회이며 실제 제출은 `checkAndLockForProposalSubmission`을 같은 트랜잭션에서 호출하여 자동 마감과 직렬화합니다. 잠금은 권역 행이 아니라 상위 `trip_requests` 행에 겁니다. 마감 상태가 의뢰서 전체에 하나이기 때문입니다.
- 전체 열기의 추가 차감액은 `max(0, fullPriceOriginal - 기존 개별 열람 slot priceSnapshot의 중복 없는 합계)`입니다.
- 보너스로 열람한 금액도 플래너 매출에 포함하며 `grossRevenueWon=(paidSpent+bonusSpent)×100`으로 고정합니다. 보너스 사용분은 플랫폼 프로모션 부담입니다.

### 구현 우선순위

| 우선순위 | 범위 |
|---|---|
| MUST | 핵심 E2E, 기본 인증·권한·소유권·서버 가격·마스킹 검증 |
| SHOULD | 항목별 열기, MyPlan, 구독 실패 처리, 장소 재검증, LLM fallback, N+1 개선 |
| LATER | 후기 보상, 이상거래 탐지 고도화, DB Primary–Replica, 장소 1,000개 부하 검증 |

- 코드 규칙 우선과 LLM 입력 분리는 MUST입니다.
- 고급 다층 프롬프트 방어는 SHOULD입니다.
- SHOULD는 1차 시연의 MUST 흐름을 완료한 뒤 착수합니다.
- LATER는 MVP 범위에서 제외하고 후속 일정에서 재검토합니다.

### 화면·기능 식별자

- `S-01a`: 로그인 화면
- `S-01b`: Guest 최초 설정 화면
- `S-04a`: MyPlan 화면
- `F-MYP-01`: MyPlan 기능
- `P02`: 별도 기능 ID를 만들지 않고 `F-REQ-04`, `F-REQ-05`를 재사용
- `F-CRD-05`: 항목별 열기 기능 ID 유지, 우선순위 SHOULD

### Git·PR

- `main`·`develop` 직접 푸시를 금지합니다.
- 작업 브랜치에서 `develop`으로 PR을 만들고 상대 팀원 1명 승인과 CI 통과 후 Squash merge합니다.
- 배포할 때만 `develop → main` PR을 사용합니다.
- 세부 운영 규칙의 원본은 루트 `CONTRIBUTING.md`입니다.

## 결과

- 사용자 역할 하나를 프론트부터 DB 마이그레이션까지 한 사람이 추적할 수 있습니다.
- Planner 피드의 TripRequest 조회와 Guest 제안 화면의 Proposal 조회처럼 교차 데이터가 필요한 지점은 내부 Port가 필요합니다.
- 공개 REST API, DTO, 오류 코드, 상태 전이는 이번 결정만으로 바뀌지 않습니다.
- 담당이나 우선순위가 바뀌면 `CONTRIBUTING.md`, 이 ADR을 대체하는 새 ADR, 관련 기술 문서, WBS를 함께 갱신합니다.
