# 요청·응답 모양 [초안]

> 원본은 백엔드 레포 `docs/dto.md`. 프론트 레포의 같은 파일은 사본이에요.
> 아래 응답 타입은 `guest/src/api/types.ts`, `planner/src/api/types.ts`를 그대로 옮긴 거예요. 바꿀 때는 이 문서와 두 `types.ts`를 같이 고쳐요.
> 백엔드는 Java record로 같은 이름·같은 필드를 만들어요(JSON은 camelCase).

## 공통 규칙

- 날짜는 `YYYY-MM-DD`, 시각은 ISO-8601(`2026-11-28T15:00:00+09:00`), 시간대는 Asia/Seoul.
- 도장은 정수(1도장 = 100원). 원 단위는 `…Won` 접미사의 정수. 서버 원장은 원 단위 `long`.
- 가격·결제 금액은 요청에 넣지 않아요. 서버가 DB·PG에서 다시 읽어요.
- id는 문자열(서버는 숫자 id여도 문자열로 내려 줘요) [추정].
- 목록은 지금 페이지 없이 전체를 줘요. 100건이 넘을 수 있는 곳(피드, 원장)은 `?cursor=`를 나중에 붙여요.

## 요청 본문

### 현지에게 (유빈이)

| 주소 | 본문 |
|---|---|
| `POST /api/me/setup` | `{ nickname: string, region: Region, marketing: boolean }` |
| `PATCH /api/me/nickname` | `{ nickname: string }` |
| `PATCH /api/me/region` | `{ region: Region }` |
| `POST /api/trip-requests/clarify` | `{ notes: string }` |
| `POST /api/trip-requests` | `TripRequestInput` |
| `POST /api/proposals/{id}/unlocks` | `{ scope: 'ALL' \| 'SLOT', slotId: string \| null }` + `Idempotency-Key` 헤더 |
| `POST /api/payments` | `{ packageId: string }` + `Idempotency-Key` 헤더 |
| `POST /api/proposals/{id}/reviews` | `{ score: number, text: string }` (0~100, 5점 단위) |
| `PUT /api/me/trip-requests/{id}/my-plan` | `{ selected: Record<day, slotId[]> }` |
| `POST /api/me/trip-requests/{id}/my-plan/order` | `{ day: number, slotIds: string[] }` → 응답은 정렬된 `string[]` |

### 유빈이에게 (현지)

| 주소 | 본문 |
|---|---|
| `POST /api/planner/me/onboarding` | `{ regionConfirmed: Region, startTrial: boolean }` |
| `PATCH /api/planner/me/region` | `{ region: Region }` |
| `POST /api/planner/me/library-places` | `{ kakaoId: string, memo: string, closedDays: string[] }` |
| `PUT /api/planner/me/proposals/draft?requestId=` | `ProposalDraft` |
| `POST /api/planner/me/proposals/validate` | `ProposalDraft` |
| `POST /api/planner/me/proposals/ai-picks` | `{ requestId: string }` |
| `POST /api/planner/me/proposals/route` | `ProposalDraft` |
| `POST /api/planner/me/proposals` | `ProposalDraft` (서버가 다시 검증) |
| `POST /api/planner/me/subscription` | `{ plan: 'PREMIUM' }` |
| `PATCH /api/planner/me/subscription` | `{ autoRenew: boolean }` |

## 응답 타입: 현지에게 (유빈이)

```ts

export interface Region {
  sido: string
  sigungu: string
}

export interface Me {
  loggedIn: boolean
  nickname: string
  region: Region | null
  setupDone: boolean
  regionChangedAt: string | null
}

export type TripRequestStatus = 'OPEN' | 'CLOSED' | 'TRAVELED' | 'ENDED'

export interface TripRequestCard {
  id: string
  region: Region
  startDate: string
  endDate: string
  women: number
  men: number
  budgetPerPersonWon: number
  purposes: string[]
  tags: string[]
  status: TripRequestStatus
  proposalCount: number
  viewCount: number
}

export interface TripRequestDetail extends TripRequestCard {
  excludedTransports: string[]
  notes: string
  confirmedConditions: string[]
  autoCloseDate: string
  editable: boolean
}

export interface TripRequestInput {
  startDate: string
  endDate: string
  region: Region
  women: number
  men: number
  purposes: string[]
  budgetPerPersonWon: number
  excludedTransports: string[]
  notes: string
  clarifications: ClarifyAnswer[]
}

// AI 되묻기: LLM은 질문과 선택지만 만든다. 유빈이가 고른 답만 저장된다.
export interface ClarifyQuestion {
  id: string
  quote: string
  question: string
  options: string[]
}
export interface ClarifyAnswer {
  questionId: string
  answer: string
}

export interface MyTripRequest {
  id: string
  region: Region
  startDate: string
  endDate: string
  status: TripRequestStatus
  proposalCount: number
  unreadCount: number
  unlockedCount: number
}

export interface ProposalSummary {
  id: string
  plannerLabel: string
  premium: boolean
  localScore: number
  ratingCount: number
  placeCount: number
  blindSlotCount: number
  passCount: number
  checkCount: number
  fullPriceNow: number
  unread: boolean
}

export type BadgeKind = 'PASS' | 'CHECK' | 'VIOLATION'
export type BadgeSource = 'PUBLIC_DATA' | 'AI'

export interface SlotBadge {
  kind: BadgeKind
  source: BadgeSource
}

// GET /api/proposals/{id} 의 칸. 열람 기록이 없는 칸은 서버가 place 를 비워서 보낸다(프론트에서 가리지 않는다).
export interface ProposalSlot {
  id: string
  order: number
  time: string
  meal: string | null
  category: string
  badge: SlotBadge
  ownerRecommended: boolean
  blind: boolean
  price: number
  hint: string | null
  unlocked: boolean
  place: SlotContent | null
  // 지도 위 대략 위치(0~100). 잠긴 칸은 서버가 범위만 주므로 정확한 좌표가 아니다.
  mapPos: { x: number; y: number }
}

export interface SlotContent {
  name: string
  note: string
}

export interface ProposalDay {
  day: number
  date: string
  slots: ProposalSlot[]
  legs: string[]
}

export interface Proposal {
  id: string
  requestId: string
  plannerLabel: string
  premium: boolean
  review: { text: string; meta: string } | null
  days: ProposalDay[]
  fullPriceOriginal: number
  fullPriceNow: number
  lockedCount: number
}

export type UnlockScope = 'ALL' | 'SLOT'
export interface UnlockResult {
  spent: number
  balanceAfter: number
  fullPriceNow: number
  unlockedSlotIds: string[]
}

export interface Wallet {
  paid: number
  bonus: number
}

export type LedgerKind = 'CHARGE' | 'BONUS' | 'UNLOCK_ALL' | 'UNLOCK_SLOT'
export interface LedgerItem {
  id: string
  at: string
  kind: LedgerKind
  title: string
  detail: string
  amount: number
}

export interface ChargePackage {
  id: string
  stamps: number
  bonus: number
  priceWon: number
}

export interface PaymentResult {
  paymentId: string
  status: 'CONFIRMED'
  wallet: Wallet
}

export interface UnlockedProposal {
  proposalId: string
  title: string
  summary: string
  unlockedLabel: string
  reviewable: boolean
  reviewed: boolean
}

export interface ReviewTarget {
  proposalId: string
  title: string
  deadline: string
}

export interface MyPlanCandidate {
  slotId: string
  proposalId: string
  day: number
  time: string
  category: string
  plannerLabel: string
  // 열어 본 칸만 이름이 온다. 잠긴 칸은 힌트만 오고 고를 수 없다.
  name: string | null
  hint: string | null
  selectable: boolean
}

export interface MyPlan {
  requestId: string
  title: string
  days: { day: number; date: string }[]
  candidates: MyPlanCandidate[]
  selected: Record<number, string[]>
}
```

## 응답 타입: 유빈이에게 (현지)

```ts
export interface Region {
  sido: string
  sigungu: string
}

export type PlanType = 'BASIC' | 'TRIAL' | 'PREMIUM'

export interface PlannerMe {
  loggedIn: boolean
  onboarded: boolean
  nickname: string
  region: Region | null
  localScore: number
  ratingCount: number
  plan: PlanType
  trialUsed: boolean
  trialStart: string | null
  trialEnd: string | null
  autoRenew: boolean
  premiumMonthlyWon: number | null
}

export interface FeedItem {
  id: string
  region: Region
  startDate: string
  endDate: string
  women: number
  men: number
  budgetPerPersonWon: number
  purposes: string[]
  mustKeep: string[]
  notes: string
  proposalCount: number
  deadline: string
  urgent: boolean
  myProposalId: string | null
}

export interface FeedSummary {
  openCount: number
  zeroProposalCount: number
  libraryCount: number
  items: FeedItem[]
}

export type PlaceCategory = '식당' | '카페' | '숙소' | '볼거리' | '즐길거리' | '쇼핑'
export const CATEGORIES: PlaceCategory[] = ['식당', '카페', '숙소', '볼거리', '즐길거리', '쇼핑']

export interface LibraryPlace {
  id: string
  name: string
  area: string
  category: PlaceCategory
  memo: string
  closedDays: string[]
  status: 'OPEN' | 'SUSPECT_CLOSED'
}

// 카카오 장소 검색 결과. 직접 입력은 받지 않는다.
export interface MapPlace {
  kakaoId: string
  name: string
  area: string
  kind: string
  category: PlaceCategory
}

export type BadgeKind = 'PASS' | 'CHECK' | 'VIOLATION'

export interface DraftItem {
  id: string
  placeId: string | null
  kakaoId: string | null
  name: string
  category: PlaceCategory
  time: string
  meal: string | null
  memo: string
  blind: boolean
  ownerRecommended: boolean
  price: number
  hint: string
  response: string
}

export interface DraftDay {
  day: number
  date: string
  items: DraftItem[]
}

export interface ProposalDraft {
  id: string | null
  requestId: string
  days: DraftDay[]
  fullPrice: number
  locked: boolean
}

export interface ItemValidation {
  itemId: string
  kind: BadgeKind
  source: 'PUBLIC_DATA' | 'AI' | 'RULE'
  message: string
  needsResponse: boolean
}

export interface ValidationResult {
  items: ItemValidation[]
  steps: { label: string; result: string; kind: BadgeKind }[]
  canSubmit: boolean
  problems: string[]
}

export interface AiPick {
  placeId: string
  name: string
  reason: string
}

export interface RouteResult {
  day: number
  legs: string[]
  note: string
}

export interface MyProposalRow {
  proposalId: string
  requestId: string
  title: string
  people: string
  requestStatus: string
  unlockCount: number
  editState: 'EDITABLE' | 'LOCKED_UNLOCKED' | 'LOCKED_EXPIRED'
}

export interface SettlementRow {
  date: string
  unlocks: number
  revenueWon: number
  feeRatePercent: number
  planAtUnlock: PlanType
  feeWon: number
  payoutWon: number
  paid: boolean
}

export interface Settlement {
  month: string
  months: string[]
  revenueWon: number
  feeWon: number
  payoutWon: number
  rows: SettlementRow[]
}
```
