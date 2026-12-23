# 상태값과 전이표 [초안]

> 원본은 백엔드 레포 `docs/states.md`. 프론트 레포의 같은 파일은 사본이에요. DB 칼럼이라 되돌리기 비싸니, 바꿀 때는 팀이 먼저 합의해요.
> CLAUDE.md 원칙대로 **enum + 전이표**로 관리하고, State 클래스는 만들지 않아요.
> 전이는 모두 `UPDATE … SET status = :to WHERE id = :id AND status = :from` 조건부 업데이트로 해요. 영향받은 행이 0이면 `409 INVALID_TRANSITION`.

## 1. 의뢰서 `TripRequestStatus`

| 값 | 화면 표시 | 뜻 |
|---|---|---|
| `OPEN` | 모집 중 | 현지가 제안서를 낼 수 있어요 |
| `CLOSED` | 마감 | 새 제안은 못 받아요. 열람·내 일정 만들기는 돼요 |
| `TRAVELED` | 여행 완료 | 여행 끝난 날 다음 날. 열람이 막히고 후기를 쓸 수 있어요 |
| `ENDED` | 종료 | 여행 완료 14일 뒤. 후기도 막혀요 |

| 출발 | 도착 | 누가 | 조건 |
|---|---|---|---|
| `OPEN` | `CLOSED` | 유빈이 | 의뢰서 주인만 (`POST /api/trip-requests/{id}/close`) |
| `OPEN` | `CLOSED` | 배치 | `auto_close_at` 도달: 마지막 권역 종료일 23:59(Asia/Seoul). 여행 중에도 남은 일정 제안을 받기 위해 |
| `CLOSED` | `TRAVELED` | 배치 | `end_date` 다음 날 |
| `TRAVELED` | `ENDED` | 배치 | `TRAVELED`가 된 지 14일 |

- 수정·삭제는 `OPEN` 이면서 제안이 0건일 때만. 1건이라도 오면 마감과 “이 의뢰서로 새로 쓰기”만 돼요.
- 수정·삭제는 `TripRequest` 행 잠금(`SELECT … FOR UPDATE`) 뒤 제안 수를 세요. 제안 제출(`checkAndLockForProposalSubmission`)도 같은 행을 잠그므로 둘이 동시에 와도 한쪽씩 처리돼요. 제출된 제안 수는 `TripRequestProposalPort.countSubmitted`로 받아요. 수정·삭제는 권역 줄을 지우고 다시 만들어 `trip_request_region_id`가 바뀌므로, 같은 트랜잭션에서 그 의뢰서의 임시저장 제안서를 먼저 지워요. 수정은 권역·날짜가 그대로면 권역 줄을 그대로 두어 임시저장도 남기고, 바뀌면 `holdDrafts`로 지우기 전 내용을 받아 두었다가 새 권역 줄을 만든 뒤 `restoreDrafts`로 같은 권역의 임시저장을 새 날짜로 옮겨 다시 만들고(QA-UX-01), 삭제는 `discardDrafts`로 지우기만 해요(구현: Proposal `ProposalTripRequestAdapter`. `countSubmitted`는 `SUBMITTED`·`LOCKED`·`EXPIRED`만 세고 `DRAFT`는 세지 않음).
- “이 의뢰서로 새로 쓰기”는 프론트가 상세로 폼을 채우고 `POST /api/trip-requests`에 `sourceTripRequestId`를 실어 보내요. 원본은 내 의뢰서여야 하고(남의 것 403, 없으면 404) 상태는 상관없어요. 날짜는 새로 검증해요.
- 자동 마감 순간에 제안이 들어오는 경우(5-1장 17번): 제안 저장 트랜잭션에서 `status = 'OPEN'` 조건으로 확인해요.
- `auto_close_at`은 timezone이 포함된 시각으로 계산하고 API에서는 ISO-8601 `autoCloseAt`으로 반환해요.
- 상태 배치는 매분(Asia/Seoul) 조건부 일괄 UPDATE로 `OPEN→CLOSED`, `CLOSED→TRAVELED`(`end_date < 오늘`), `TRAVELED→ENDED`(`end_date < 오늘-14일`) 순서로 돌려요. 같은 시각에 다시 돌려도 결과가 같아서 서버가 여러 대여도 중복 실행을 막지 않아요. 마감을 놓친 채 여행이 끝난 의뢰서는 한 번에 `TRAVELED`까지 가요.
- Port 구현은 `TripRequestProposalGate`예요. `canPropose`는 `allowed`, `reason`(`ALLOWED`·`REQUEST_NOT_FOUND`·`REQUEST_CLOSED`·`OWN_REQUEST`), `requestStatus`를 돌려주고, `checkAndLockForProposalSubmission`은 호출자 트랜잭션이 없으면 실패(`MANDATORY`)하며 `ProposalTarget(tripRequestId, tripRequestRegionId, regionId, startDate, endDate)`를 돌려줘요. 둘 다 `auto_close_at`이 지났으면 배치 전이라도 마감으로 봐요. 같은 권역 줄 중복 제안은 Proposal의 `UNIQUE (trip_request_region_id, planner_id)`가 막아요.
- `canPropose(tripRequestRegionId, plannerId)`는 사전 조회에만 사용해요. 실제 제출은 `checkAndLockForProposalSubmission(tripRequestRegionId, plannerId)`이 상위 TripRequest 행 잠금 또는 `status = 'OPEN'` 조건부 갱신을 수행한 같은 트랜잭션에서 처리해요. 마감이 먼저면 409 `REQUEST_CLOSED`, 제출이 먼저면 제안 저장 후 마감돼요.

## 2. 제안서 `ProposalStatus`

| 값 | 현지 화면 `editState` | 뜻 |
|---|---|---|
| `DRAFT` | (작성 중) | 임시 저장. 유빈이에게 안 보여요 |
| `SUBMITTED` | `EDITABLE` | 제출됨, 아직 아무도 안 열었어요. 수정 가능 |
| `LOCKED` | `LOCKED_UNLOCKED` | 한 칸이라도 열람됨. 수정 불가 (`409 PROPOSAL_LOCKED`) |
| `EXPIRED` | `LOCKED_EXPIRED` | 의뢰서가 `TRAVELED` 이후가 됨 |

| 출발 | 도착 | 누가 | 조건 |
|---|---|---|---|
| `DRAFT` | `SUBMITTED` | 현지 | 의뢰서 `OPEN` + 코드 검증 위반 0 + 미해결 AI 충돌 0 (`422 VALIDATION_FAILED`) |
| `SUBMITTED` | `LOCKED` | 열람 트랜잭션 | 첫 열람 원장 행과 같은 트랜잭션 |
| `SUBMITTED`, `LOCKED` | `EXPIRED` | 배치 | 의뢰서가 `TRAVELED`가 됨 |

- 의뢰서의 권역 한 줄에 현지 한 명은 제안서 하나: `UNIQUE (trip_request_region_id, planner_id)`.
- 작업본과 제출본을 나눠요. 임시저장(`PUT …/draft`)은 `proposals.draft_content`(JSON)만 바꾸고, 게스트에게 보이는 제출본은 `proposal_slots` 행이에요. 제출한 제안서를 고쳐 임시저장해도 다시 제출하기 전까지 게스트 화면은 그대로예요.
- 다시 제출(`SUBMITTED` → `SUBMITTED`)하면 같은 제안서 ID로 칸 행을 통째로 바꿔요. 열람(`LOCKED`) 뒤에는 칸 행이 바뀌지 않으므로 열람 기록의 `proposal_slot_id` FK가 깨지지 않아요.
- 미해결 AI 요청사항 충돌(`items`의 `CHECK`·`AI`·`needsResponse=true`)이 남으면 `canSubmit=false`이고 제출·다시 제출 모두 422 `VALIDATION_FAILED`예요. 대응 방법에 글을 적는 것만으로는 해제되지 않으며 재검증으로 충돌 해결을 확인해야 해요. 마지막 성공 판정을 플래너·의뢰서별 `proposal_semantic_states`에 보존해, AI 확인 실패·한도 초과·캐시 만료·삭제·재시작에도 현재 칸의 기존 충돌은 유지해요. 이전 충돌이 없는 미검증 칸만 `CHECK`·`AI`·`needsResponse=false` 안내 후 제출을 허용해요(별도 규칙 위반은 계속 차단). 대응을 AI가 검토해 통과하면 `PASS`·`AI`로 저장해요.
- 제출 트랜잭션은 `checkAndLockForProposalSubmission`으로 의뢰서 행을 먼저 잠그고, 그다음 제안서 행을 `PESSIMISTIC_WRITE`로 잠가요. 임시저장도 같은 제안서 행을 잠가요. 열람 트랜잭션은 `lockForUnlock`(`ProposalUnlockLocker`)으로 같은 제안서 행을 잠그고 첫 열람이면 `LOCKED`로 바꿔요. 그래서 수정과 열람이 겹치지 않아요.
- 의뢰서가 마감(`CLOSED`, 또는 `auto_close_at` 경과)되면 새 제안뿐 아니라 제출한 제안서 수정도 막아요(409 `REQUEST_CLOSED`). 화면 `editState`는 `LOCKED_EXPIRED`로 보여 줘요. `EXPIRED` 전환 배치 전에도 조회 시각으로 판단해요.
- MVP 제출 검증은 구조 규칙만 봐요: 모든 Day에 장소 1곳 이상, 전체 열기 가격 ≤ 가린 칸 가격 합계. 가린 칸 가격은 0~10도장이고 공개 칸은 가격·힌트 없이 저장해요. 휴무·운영 정보·예산·이동수단 규칙은 F-VER-01에서 더해요.

## 3. 현지 요금제 `PlanType` / 구독 `SubscriptionStatus`

`PlanType`은 화면과 수수료에 쓰는 값이고, `SubscriptionStatus`는 구독 행의 상태예요.

| PlanType | 수수료 | 비고 |
|---|---|---|
| `BASIC` | 50% | 무료 현지 |
| `TRIAL` | 0% | 시작 시각부터 30일 고정 체험. (provider, provider_id) 해시당 1회 |
| `PREMIUM` | 0% | MVP 상품 seed 9,900원. 실결제 가격은 PG 연동 전에 별도 승인 |

| 출발 | 도착 | 누가 | 조건 |
|---|---|---|---|
| (없음) | `TRIAL` | 현지 | 첫 진입에서 체험 시작, `trial_usage`에 해시가 없을 때 (`409 TRIAL_ALREADY_USED`) |
| `TRIAL` | `ACTIVE` | 현지 | 프리미엄 결제. 결제 시각부터 새 기간 시작(체험 잔여 기간 버림) |
| `TRIAL` | `ACTIVE` | 배치 | 체험 종료 + 자동 전환 켬 → 체험 종료 시각부터 `PREMIUM` |
| `TRIAL` | `EXPIRED` | 배치 | 체험 종료 + 자동 전환 끔 → `BASIC` |
| `ACTIVE` | `ACTIVE` | 배치 | 기간 끝 + 자동 갱신 → 이전 종료 시각부터 다음 기간 (MVP는 결제 실패 없음, F-SUB-05) |
| `EXPIRED` 또는 행 없음 | `ACTIVE` | 현지 | 프리미엄 결제 |
| `ACTIVE` | `CANCELED` | 현지 | 자동 갱신 끔. 기간 끝까지 `PREMIUM` 유지 |
| `CANCELED` | `ACTIVE` | 현지 | 기간 안에 자동 갱신 다시 켬 |
| `ACTIVE`, `CANCELED` | `EXPIRED` | 배치 | 기간 끝 + 갱신 안 됨(또는 결제 실패) → `BASIC` |

- 열람 시점의 수수료율은 원장 행에 같이 적어요. 정산은 그 값만 봐요(요금제가 나중에 바뀌어도 과거 정산은 그대로).
- TRIAL 기간은 모든 사용자가 같은 혜택을 받도록 시작 시각부터 정확히 30일이며, 종료 시각은 exclusive입니다.
- 배치는 1분마다 돌지만 화면과 `getSubscriptionSnapshot`은 배치를 기다리지 않고 조회 시각으로 판단해요. 종료 시각이 지난 행은 배치 전이라도 `BASIC`(수수료 50%)으로 봐요.
- 구독 행 변경(결제·자동 갱신 변경·배치)은 행을 `PESSIMISTIC_WRITE`로 잠가 순서대로 처리해요.
- PREMIUM 기간은 30일 고정이 아니라 결제 시각에서 다음 달 같은 날짜·시각까지예요. 다음 달에 같은 날짜가 없으면 그 달 말일로 보정하고, `period_end_at`은 다음 기간 시작을 뜻하는 exclusive 시각이에요.

## 4. 결제 `PaymentStatus`

| 출발 | 도착 | 조건 |
|---|---|---|
| (없음) | `REQUESTED` | 결제 요청 저장 (Idempotency-Key·요청 해시·상품 금액 스냅샷과 함께) |
| `REQUESTED` | `CONFIRMED` | PG 승인 응답의 금액·상태 확인 → 같은 트랜잭션에서 원장 `CHARGE`(+`BONUS`) 기록 |
| `REQUESTED` | `FAILED` | PG의 명시적 승인 거절 또는 승인 금액 불일치. 원장 기록 없음 |
| `REQUESTED` | `UNKNOWN` | 타임아웃·네트워크 오류처럼 PG 승인 여부를 알 수 없음. 원장 기록 없음 |
| `UNKNOWN` | `CONFIRMED` | 같은 키 재요청 때 PG 조회로 승인·금액 확인 → 원장 `CHARGE`(+`BONUS`) 기록 |
| `UNKNOWN` | `FAILED` | 같은 키 재요청 때 PG 조회 결과 승인 없음 또는 금액 불일치 |

- `CONFIRMED`, `FAILED`는 끝 상태예요. 같은 키 재요청은 `CONFIRMED`면 첫 결과, `FAILED`면 402 `PAYMENT_FAILED`, `REQUESTED`면 409 `IDEMPOTENCY_IN_PROGRESS`예요. 단, 마지막 변경 후 1분이 지난 `REQUESTED`는 서버가 PG 호출 중 멈춘 것으로 보고 `UNKNOWN`과 같이 PG 조회로 확정해요.
- `UNKNOWN`의 같은 키 재요청은 PG를 다시 승인하지 않고 조회만 해요. 조회도 실패하면 `UNKNOWN`을 유지하고 409 `PAYMENT_RESULT_UNKNOWN`을 줘요. 새 키로 재결제하면 이중 결제가 될 수 있어서 프론트는 같은 키로 다시 확인해요.
- PG 호출은 DB 트랜잭션 밖에서 하고, 결과 반영은 결제 행을 잠근 뒤 `REQUESTED`·`UNKNOWN`일 때만 해요.
- 서버가 PG 호출 중 죽어 `REQUESTED`로 남거나 `UNKNOWN`인 결제는 복구 배치(`PaymentRecoveryBatch`, 매분 15초)가 마지막 변경 후 1분이 지난 것부터 100건씩 PG에 조회해 `CONFIRMED`·`FAILED`로 확정해요. 오래 멈춘 것부터(`updated_at` 순) 조회하고, PG 조회도 실패하면 `UNKNOWN`으로 두되 `updated_at`을 지금으로 바꿔 다음 회차에서 뒤로 보내요. 조회가 계속 실패하는 결제가 100건 넘게 쌓여도 그 뒤 결제가 밀리지 않아요. 적립은 결제 행 잠금 안에서 열린 상태일 때만 하므로 재요청·배치가 겹쳐도 한 번이에요.
- 1분은 PG 승인 응답 대기 시간보다 길어야 해요. 실제 PG 어댑터의 읽기 제한 시간은 1분보다 짧게 둬요.
- `FakePaymentGateway`는 승인 기록을 메모리에만 둬서, 서버를 다시 띄우면 재기동 전 결제는 조회 결과가 거절로 나와 `FAILED`가 돼요. 실제 PG에서는 PG가 기록을 가지고 있어요.
- 프로토타입은 단일 `POST /api/payments` + `FakePaymentGateway`예요. 실제 PG를 붙일 때 2단계(주문 생성 → 승인)로 바꿔요([pg-test-mode-check.md](pg-test-mode-check.md)).

도장 사용은 보너스 잔액을 먼저, 유료 잔액을 나중에 차감해요. 열람 원장에는 `bonus_spent`, `paid_spent`를 저장하고 정정 `REVERSAL`은 같은 재원으로 복원해요. MVP 보너스 도장은 만료되지 않으며 현금 환불은 포함하지 않아요.

- 개별 칸 열람 후 전체 열기의 추가 차감액은 `max(0, full_price_original - 기존 개별 열람 slot price_snapshot의 중복 없는 합계)`예요.
- Unlock의 `quoteUnlock`이 누적 차감과 0도장 하한을 계산하고 Proposal은 원래 전체·슬롯 가격만 제공해요.
- 보너스로 열람한 금액도 플래너 매출에 포함해요. 정산 원천의 `gross_revenue_won`은 `(paid_spent + bonus_spent) × 100`이고 보너스 사용분은 플랫폼 프로모션 부담이에요.

## 5. 그 밖의 enum

| enum | 값 | 쓰는 곳 |
|---|---|---|
| `LedgerKind` | `CHARGE`, `BONUS`, `UNLOCK_ALL`, `UNLOCK_SLOT`, `REVERSAL` | 원장. `REVERSAL`은 사용 당시 재원으로 되돌리는 정정 역거래 |
| `UnlockScope` | `ALL`, `SLOT` | 열람 요청 |
| `LibraryPlaceStatus` | `OPEN`, `SUSPECT_CLOSED`, `CLOSED` | 카카오 장소는 `OPEN`으로 등록. 폐업 의심은 `SUSPECT_CLOSED`, 폐업이 명확하면 `CLOSED`, 정상 재확인 시 `OPEN`. 외부 장애·단순 미매칭만으로 상태를 바꾸지 않아요 |
| `PlaceVerificationStatus` | `KAKAO_ONLY`, `PUBLIC_DATA_VERIFIED` | 공공데이터 미매칭·장애여도 `KAKAO_ONLY`로 등록. 정상 영업 사업장과 매칭되면 `PUBLIC_DATA_VERIFIED` |
| `PlaceCategory` | `식당`, `카페`, `숙소`, `볼거리`, `즐길거리`, `쇼핑` | DB 코드: `RESTAURANT`, `CAFE`, `ACCOMMODATION`, `ATTRACTION`, `ACTIVITY`, `SHOPPING` |
| `ClosedDaysSource` | `UNCONFIRMED`, `PLANNER_CONFIRMED` | 미확인 장소도 장소함 저장 가능. 플래너가 카카오맵 또는 매장 공식 채널에서 확인 완료하면 확인 시각을 기록 |
| `ClosedDay` | 월~일 | DB 코드: `MONDAY`, `TUESDAY`, `WEDNESDAY`, `THURSDAY`, `FRIDAY`, `SATURDAY`, `SUNDAY`. `PLANNER_CONFIRMED`인데 행이 없으면 정기 휴무 없음 확인 |
| `BadgeKind` | `PASS`, `CHECK`, `VIOLATION` | 검증 배지. `VIOLATION` 또는 미해결 AI 충돌(`CHECK`·`needsResponse=true`)이 하나라도 있으면 제출 불가. 단순 미검증(`CHECK`·`needsResponse=false`)만으로는 차단하지 않음 |
| `BadgeSource` | `PUBLIC_DATA`, `AI`, `RULE` | 배지 근거 출처 |
| `AuthProvider` | `GOOGLE`, `NAVER` | 계정 구분 |
