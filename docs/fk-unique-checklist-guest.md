# 현지에게(Guest) Aggregate FK·UNIQUE 체크리스트

- 작성: 조석래 (초안 2026-12-02, 개정 2026-12-02: 테이블 복수형 통일·권역별 기간과 권역 단위 제안, 합의 2026-12-02: Q1~Q8 결정 반영), 리뷰: 홍정현
- 테이블명은 복수형(`regions`와 같은 규칙), 제약명은 `pk_/uk_/fk_/chk_/idx_{테이블}_…`
- 근거: `docs/states.md`, `docs/auth.md`, `docs/backend-ai-development-rules.md` §6·§7, `docs/backend-ai-project-context.md` §8·§9, ADR-0003
- 목적: 되돌리기 비싼 DB 제약만 먼저 합의하고, 칼럼 상세는 각 기능 PR의 Flyway에서 정한다.
- 표기: ★ = 상대 Aggregate를 가리키는 교차 FK. 모두 실제 FK로 걸고 삭제 정책은 RESTRICT (D3)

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
| `guest_profiles` | ★ FK `region_id → regions` ON DELETE RESTRICT | 거주 지역(필수). Region Owner 홍정현. 바로 연결 |
| `guest_profiles` | 닉네임 UNIQUE 없음 | 닉네임은 식별자가 아니므로 중복 허용 (D1) |

## 3. TripRequest (guest/triprequest)

여행 요청 하나가 여러 여행 권역을 권역별 기간과 함께 가진다 (예: 강원 요청 = 동해권 12/10~12 + 평창권 12/13~15). 플래너는 자기 권역 행만 피드에서 보고, 제안서도 권역 행 단위로 쓴다.

| 테이블 | 제약 | 이유 |
|---|---|---|
| `trip_requests` | FK `guest_profile_id → guest_profiles` | 소유자 조건 쿼리(IDOR 방지) |
| `trip_requests` | CHECK `start_date <= end_date`, 인원 ≥ 1, 경비 ≥ 0 | 요청 전체 기간 = 가장 빠른 권역 시작일 ~ 가장 늦은 권역 종료일 (Service 계산, D8) |
| `trip_requests` | INDEX `(status, auto_close_at)` | 자동 마감 배치. 상태는 요청 전체에 하나 (D6) |
| `trip_requests` | `source_trip_request_id` FK → 자기 자신 (nullable) | 이전 의뢰서로 새로 쓰기 (F-REQ-06) |
| `trip_request_regions` | FK `trip_request_id → trip_requests`, ★ FK `region_id → regions` | 요청 1 : N 권역 일정. `TRAVEL_ZONE`만 허용(Service 검증) |
| `trip_request_regions` | 칼럼 `start_date`, `end_date`, `visit_order` | 권역별 기간과 방문 순서 |
| `trip_request_regions` | CHECK `start_date <= end_date`, `visit_order >= 1` | |
| `trip_request_regions` | UNIQUE `(trip_request_id, visit_order)` | 순서 중복 방지 |
| `trip_request_regions` | UNIQUE `(trip_request_id, region_id)` | 같은 권역 두 번 불허, MVP 기준 (D7) |
| `trip_request_regions` | INDEX `(region_id, trip_request_id)` | 플래너 피드: 자기 권역 행만 조회 |
| 요청 | 권역 수 1~3개(D5), 권역 기간끼리 겹치지 않음, 사이 빈 날은 허용(D8) | Service 검증 (DB CHECK로는 행 간 비교 불가) |

- 자동 마감: 마지막 권역 종료일 23:59. 여행 완료: 마지막 권역 종료일이 지난 후 (D6, 2026-12-03 변경).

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
| `charge_packages` | PK, 가격은 seed 데이터, CHECK `price_won = stamps * 100` | 하드코딩 금지 |

## 6. Unlock (guest/proposal)

| 테이블 | 제약 | 이유 |
|---|---|---|
| `unlocks` | FK `guest_profile_id → guest_profiles` | |
| `unlocks` | ★ FK `proposal_id → proposals` ON DELETE RESTRICT | Proposal 테이블(#22) 생성 후 Unlock 마이그레이션에서 연결 |
| `unlocks` | ★ FK `proposal_slot_id → proposal_slots` (SLOT일 때) ON DELETE RESTRICT | 위와 같음. 칸 행은 LOCKED 뒤에는 바뀌지 않으므로 다시 제출과 부딪히지 않음 |
| `unlocks` | UNIQUE `(guest_profile_id, idempotency_key)` | 열람 멱등성 |
| `unlocks` | 개별 칸: UNIQUE `(guest_profile_id, proposal_slot_id)` | 같은 칸 이중 차감 방지 (D2) |
| `unlocks` | 전체 열기: UNIQUE `(guest_profile_id, full_proposal_id)` | 같은 제안서 전체 열기 이중 차감 방지 (D2). `full_proposal_id`는 ALL일 때만 `proposal_id`와 같은 값, SLOT은 NULL이라 칸 열기 여러 건과 안 부딪힘(CHECK로 보장) |
| `unlocks` | FK `ledger_entry_id → wallet_ledger_entries` UNIQUE | 원장 1행 ↔ 열람 1건 |
| `unlocks` | 스냅샷: `price_snapshot`, `plan_at_unlock`, `fee_rate_bps` | 정산은 이 값만 본다 |
| 정산 원천 | `source_entry_id` 생성 규칙 | Settlement 쪽 UNIQUE와 짝. getSettlementSourceEntries |

## 7. Review (guest/review)

| 테이블 | 제약 | 이유 |
|---|---|---|
| `reviews` | UNIQUE `(proposal_id, guest_profile_id)` | 중복 작성 방지 |
| `reviews` | ★ FK `proposal_id → proposals` ON DELETE RESTRICT, FK `guest_profile_id` | 열람자 한정은 Service에서 확인 |
| `reviews` | CHECK `score BETWEEN 0 AND 100` | 5점 단위는 Service 검증 |

## 8. MyPlan (guest/myplan) — SHOULD, 12/16 이후

| 테이블 | 제약 | 이유 |
|---|---|---|
| `my_plans` | UNIQUE `(guest_profile_id, trip_request_id)` | 의뢰서당 내 일정 1개 |
| `my_plan_items` | UNIQUE `(my_plan_id, day_no, sort_order)` | 일자별 순서 중복 금지 |

## 결정 사항 (2026-12-02, 홍정현 답변)

- **D1.** 닉네임은 사용자 식별자가 아니므로 전역 UNIQUE를 두지 않는다. 중복 허용.
- **D2.** 이중 열람은 DB에서도 막는다. 개별 칸은 `(guest_profile_id, proposal_slot_id)`, 전체 열기는 `(guest_profile_id, proposal_id)` 단위 UNIQUE. MySQL에는 부분 인덱스가 없으므로 scope별 generated column(해당 scope가 아니면 NULL)에 UNIQUE를 건다.
- **D3.** 교차 참조는 ID만 저장하지 않고 실제 FK로 건다. 삭제 정책은 CASCADE가 아니라 RESTRICT. `guest_profiles.region_id → regions.id`는 바로 연결하고, `unlocks.proposal_id → proposals.id`, `unlocks.proposal_slot_id → proposal_slots.id`는 홍정현이 Proposal 테이블을 만든 뒤 연결한다.
- **D4.** Flyway 파일명은 `VyyyyMMddHHmmss__` 규칙을 유지한다.
- **D5.** 여행 요청 하나에 고를 수 있는 권역은 최대 3개.
- **D6.** 마감·여행 완료 상태는 요청 전체에 하나. 자동 마감은 마지막 권역 종료일 23:59(2026-12-03 변경: 여행 중에도 새 제안을 받기 위해), 여행 완료는 마지막 권역 종료일이 지난 후.
- **D7.** 같은 권역을 떨어진 날짜로 다시 넣는 경우(강릉 → 평창 → 강릉)는 MVP에서 불허. 필요해지면 이후 확장.
- **D8.** 권역 기간 사이의 빈 날(이동일·휴식일)은 허용하고, 권역 기간끼리 겹치는 것만 막는다. 요청 전체 기간은 가장 빠른 권역 시작일부터 가장 늦은 권역 종료일까지로 계산한다.
