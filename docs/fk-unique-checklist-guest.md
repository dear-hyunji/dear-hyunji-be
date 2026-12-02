# 현지에게(Guest) Aggregate FK·UNIQUE 체크리스트 [초안]

- 작성: 조석래 (초안 2026-12-02, 개정 2026-12-02: 테이블 복수형 통일·권역별 기간과 권역 단위 제안), 리뷰: 홍정현
- 테이블명은 복수형(`regions`와 같은 규칙), 제약명은 `pk_/uk_/fk_/chk_/idx_{테이블}_…`
- 근거: `docs/states.md`, `docs/auth.md`, `docs/backend-ai-development-rules.md` §6·§7, `docs/backend-ai-project-context.md` §8·§9, ADR-0003
- 목적: 되돌리기 비싼 DB 제약만 먼저 합의하고, 칼럼 상세는 각 기능 PR의 Flyway에서 정한다.
- 표기: ★ = 상대 Aggregate를 가리키는 교차 FK (홍정현 확인 필요)

## 1. Account / OAuthIdentity (auth)

| 테이블 | 제약 | 이유 |
|---|---|---|
| `accounts` | PK `id` | 공개 JSON에서는 문자열 ID (ADR-0003 §5) |
| `oauth_identities` | UNIQUE `(provider, provider_id)` | 이메일이 아니라 provider 식별자로 계정 구분, 이메일 자동 병합 금지 |
| `oauth_identities` | FK `account_id → accounts` | |
| `terms_agreements` | FK `account_id → accounts`, UNIQUE `(account_id, terms_code, terms_version)` | 약관 동의 이력은 덧붙이기만, 같은 버전 중복 동의 방지 |

## 2. GuestProfile (guest/profile)

| 테이블 | 제약 | 이유 |
|---|---|---|
| `guest_profiles` | UNIQUE `account_id`, FK `→ accounts` | Account 1 : 0..1 GuestProfile |
| `guest_profiles` | ★ FK `region_id → regions` | 거주 지역(필수). Region Owner 홍정현 |
| `guest_profiles` | 닉네임 UNIQUE 여부 | **결정 필요** (아래 Q1) |

## 3. TripRequest (guest/triprequest)

여행 요청 하나가 여러 여행 권역을 권역별 기간과 함께 가진다 (예: 강원 요청 = 동해권 12/10~12 + 평창권 12/13~15). 플래너는 자기 권역 행만 피드에서 보고, 제안서도 권역 행 단위로 쓴다.

| 테이블 | 제약 | 이유 |
|---|---|---|
| `trip_requests` | FK `guest_profile_id → guest_profiles` | 소유자 조건 쿼리(IDOR 방지) |
| `trip_requests` | CHECK `start_date <= end_date`, 인원 ≥ 1, 경비 ≥ 0 | 요청 전체 기간. 권역 기간의 합집합과 같다 |
| `trip_requests` | INDEX `(status, auto_close_at)` | 자동 마감 배치 (상태는 요청 전체에 하나, Q6) |
| `trip_requests` | `source_trip_request_id` FK → 자기 자신 (nullable) | 이전 의뢰서로 새로 쓰기 (F-REQ-06) |
| `trip_request_regions` | FK `trip_request_id → trip_requests`, ★ FK `region_id → regions` | 요청 1 : N 권역 일정. `TRAVEL_ZONE`만 허용(Service 검증) |
| `trip_request_regions` | 칼럼 `start_date`, `end_date`, `visit_order` | 권역별 기간과 방문 순서 |
| `trip_request_regions` | CHECK `start_date <= end_date`, `visit_order >= 1` | |
| `trip_request_regions` | UNIQUE `(trip_request_id, visit_order)` | 순서 중복 방지 |
| `trip_request_regions` | UNIQUE `(trip_request_id, region_id)` | 같은 권역 두 번 방지 (Q7) |
| `trip_request_regions` | INDEX `(region_id, trip_request_id)` | 플래너 피드: 자기 권역 행만 조회 |
| 요청 | 권역 기간은 요청 기간 안, 서로 겹치지 않음, 권역 수 1~N(Q5) | Service 검증 (DB CHECK로는 행 간 비교 불가) |

- Proposal 대상이 `trip_request_id` → `trip_request_region_id`로 바뀐다 (Proposal Owner 홍정현). UNIQUE `(trip_request_region_id, planner_id)`.
- 내부 Port `canPropose`, `checkAndLockForProposalSubmission`의 인자가 `tripRequestRegionId`로 바뀐다. 잠금은 상위 `trip_requests` 행 기준(자동 마감과 직렬화).
- 피드는 플래너 활동 권역과 같은 `trip_request_regions` 행을, 그 행의 기간으로 노출한다.
- 바꿔야 할 문서: states.md("의뢰서 하나에 현지 한 명은 제안서 하나"), ADR-0002, api.md·dto.md(`TripRequestInput.regions: {regionId, startDate, endDate}[]`), 두 프론트 타입.

## 4. Wallet / WalletLedger (guest/wallet)

| 테이블 | 제약 | 이유 |
|---|---|---|
| `wallets` | UNIQUE `guest_profile_id`, FK `→ guest_profiles` | GuestProfile 1 : 1 Wallet |
| `wallets` | CHECK `paid_balance >= 0`, `bonus_balance >= 0` | 0 미만 금지 |
| `wallets` | `version` 칼럼 또는 비관적 잠금 | 동시 차감 제어. 방식은 F-CRD-04에서 측정 후 결정 |
| `wallet_ledger_entries` | FK `wallet_id → wallet` | append-only, UPDATE·DELETE 금지 |
| `wallet_ledger_entries` | FK `reversal_of_id → wallet_ledger_entries` (nullable), UNIQUE `reversal_of_id` | 정정은 역거래 한 번만 |
| `wallet_ledger_entries` | CHECK `paid_spent >= 0`, `bonus_spent >= 0` | 재원별 스냅샷 |
| `wallet_ledger_entries` | INDEX `(wallet_id, created_at, id)` | 원장 cursor 조회 |

## 5. Payment (guest/payment)

| 테이블 | 제약 | 이유 |
|---|---|---|
| `payments` | FK `guest_profile_id → guest_profiles` | |
| `payments` | UNIQUE `(guest_profile_id, idempotency_key)` | 같은 키 재요청은 기존 결과 반환 (지표: 중복 10회→1건) |
| `payments` | UNIQUE `pg_payment_key` (nullable) | 같은 PG 거래로 두 번 충전 방지. 지금은 FakePaymentGateway 값 |
| `payments` | `request_hash` 저장 | 같은 키 + 다른 본문이면 409 `IDEMPOTENCY_KEY_REUSED` |
| `wallet_ledger_entries` | FK `payment_id → payments` (nullable), UNIQUE `(payment_id, kind)` | 결제 1건당 `CHARGE`·`BONUS` 각 1행만 |
| `charge_packages` | PK, 가격은 seed 데이터 | 하드코딩 금지 |

## 6. Unlock (guest/proposal)

| 테이블 | 제약 | 이유 |
|---|---|---|
| `unlocks` | FK `guest_profile_id → guest_profiles` | |
| `unlocks` | ★ FK `proposal_id → proposals` | Proposal Owner 홍정현 |
| `unlocks` | ★ FK `proposal_slot_id → proposal_slots` (SLOT일 때) | |
| `unlocks` | UNIQUE `(guest_profile_id, idempotency_key)` | 열람 멱등성 |
| `unlocks` | 이중 열람 방지 UNIQUE | **결정 필요** (아래 Q2) |
| `unlocks` | FK `ledger_entry_id → wallet_ledger_entries` UNIQUE | 원장 1행 ↔ 열람 1건 |
| `unlocks` | 스냅샷: `price_snapshot`, `plan_at_unlock`, `fee_rate_bps` | 정산은 이 값만 본다 |
| 정산 원천 | `source_entry_id` 생성 규칙 | Settlement 쪽 UNIQUE와 짝. getSettlementSourceEntries |

## 7. Review (guest/review)

| 테이블 | 제약 | 이유 |
|---|---|---|
| `reviews` | UNIQUE `(proposal_id, guest_profile_id)` | 중복 작성 방지 |
| `reviews` | ★ FK `proposal_id → proposals`, FK `guest_profile_id` | 열람자 한정은 Service에서 확인 |
| `reviews` | CHECK `score BETWEEN 0 AND 100` | 5점 단위는 Service 검증 |

## 8. MyPlan (guest/myplan) — SHOULD, 12/16 이후

| 테이블 | 제약 | 이유 |
|---|---|---|
| `my_plans` | UNIQUE `(guest_profile_id, trip_request_id)` | 의뢰서당 내 일정 1개 |
| `my_plan_items` | UNIQUE `(my_plan_id, day_no, sort_order)` | 일자별 순서 중복 금지 |

## 홍정현님께 확인할 것

- **Q1.** 닉네임 전역 UNIQUE인가요? 기획서와 화면에는 근거가 없어요. 제안: UNIQUE 없음.
- **Q2.** 같은 칸·같은 제안 이중 열람을 DB로 막을 방법. 제안: `unlock_slots`(guest, slot) UNIQUE + 전체 열기는 `(guest, proposal, scope=ALL)` UNIQUE. MySQL에는 부분 인덱스가 없어서 generated column으로 처리.
- **Q3.** ★ 교차 FK를 실제 FK로 걸지, ID만 저장할지. 실제 FK로 걸면 Flyway 순서상 `regions`, `proposals`, `proposal_slots` 마이그레이션이 먼저 있어야 해요.
- **Q4.** Flyway 파일 이름 충돌을 막기 위한 timestamp 규칙(`VyyyyMMddHHmmss__`)은 그대로 쓰는 거 맞죠?
- **Q5.** 여행 요청 하나에 권역을 최대 몇 개까지 고를 수 있게 할까요? 제안: 3개.
- **Q6.** 마감·여행 완료 상태는 요청 전체에 하나로 둘까요, 권역마다 둘까요? 제안: 요청 전체 하나(자동 마감 = 첫 권역 출발 전날 00:00).
- **Q7.** 같은 권역을 떨어진 날짜로 두 번 넣는 경우(예: 강릉→평창→강릉)를 허용할까요? 제안: MVP는 불허.
- **Q8.** 권역 기간 사이에 빈 날(이동일)이 있어도 될까요? 제안: 허용, 겹침만 금지.
