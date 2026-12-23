# 요청·응답 모양 [초안]

> 원본은 백엔드 레포 `docs/dto.md`. 프론트 레포의 같은 파일은 사본이에요.
> 이 문서가 백엔드 DTO 계약 원본입니다. 2026-12-01 확정된 cursor·`autoCloseAt` 변경은 두 프론트의 `src/api/types.ts`와 Mock 서버에 연결 PR로 동기화해야 합니다.
> 백엔드는 Java record로 같은 이름·같은 필드를 만들어요(JSON은 camelCase).

## 공통 규칙

- 날짜는 `YYYY-MM-DD`, 시각은 ISO-8601(`2026-11-28T15:00:00+09:00`), 시간대는 Asia/Seoul.
- 도장은 정수(1도장 = 100원). 원 단위는 `…Won` 접미사의 정수. 서버 원장은 원 단위 `long`.
- 가격·결제 금액은 요청에 넣지 않아요. 서버가 DB·PG에서 다시 읽어요.
- 공개 JSON의 모든 id는 문자열입니다. 서버 내부가 숫자 ID여도 API DTO에서는 문자열로 변환합니다.
- `GET /api/trip-requests`, `GET /api/me/ledger`, `GET /api/planner/me/feed`는 첫 구현부터 cursor를 사용합니다.
- cursor 목록은 기본 20건·최대 100건이며 빈 페이지도 `items: []`, 마지막 페이지는 `nextCursor: null`을 반환합니다.

## 공통 응답 타입

```ts
export interface CursorPage<T> {
  items: T[]
  nextCursor: string | null
}

export interface RegionOption {
  id: string
  code: string
  name: string
}

export interface TravelZoneOption extends RegionOption {
  // 이 권역에 들어가는 시·군·구. 시·도 전체면 "부산 전역"처럼 한 줄
  districts: string[]
}

export interface RegionGroup extends RegionOption {
  travelZones: TravelZoneOption[]
}
```

## 요청 본문

### 현지에게 (유빈이)

| 주소 | 본문 |
|---|---|
| `POST /api/me/setup` | `{ nickname: string, regionId: string, ageOver14: boolean, serviceTerms: boolean, privacyPolicy: boolean, marketing: boolean }` (필수 3개는 `true`만 허용) |
| `PATCH /api/me/nickname` | `{ nickname: string }` |
| `PATCH /api/me/region` | `{ regionId: string }` |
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
| `POST /api/planner/me/onboarding` | `{ regionId: string, startTrial: boolean }` |
| `PATCH /api/planner/me/region` | `{ regionId: string }` |
| `POST /api/planner/me/library-places` | `{ placeToken: string, memo: string, closedDays: ClosedDay[], operatingInfoConfirmed: boolean, openingHours?: OpeningHours[] }` |
| `PATCH /api/planner/me/library-places/{id}` | `{ memo: string, closedDays: ClosedDay[], operatingInfoConfirmed: boolean, version: number, openingHours?: OpeningHours[] }` (빼면 그대로 둠) |
| `DELETE /api/planner/me/library-places/{id}?version={version}` | 본문 없음 |
| `PUT /api/planner/me/proposals/draft?requestId=` | `ProposalDraft` |
| `POST /api/planner/me/proposals/validate` | `ProposalDraft` |
| `POST /api/planner/me/proposals/ai-picks` | `{ requestId: string }` |
| `POST /api/planner/me/proposals/route` | `ProposalDraft` |
| `POST /api/planner/me/proposals` | `ProposalDraft` (서버가 다시 검증) |
| `POST /api/planner/me/subscription` | `{ plan: 'PREMIUM' }` |
| `PATCH /api/planner/me/subscription` | `{ autoRenew: boolean }` |

`operatingInfoConfirmed=false`이면 `closedDays`는 빈 배열이어야 하며 장소함 저장은 허용합니다. `true`이면 플래너가 카카오맵 장소 페이지 또는 매장 공식 채널에서 최신 운영 정보를 확인했다는 뜻이며, 빈 배열은 `정기 휴무 없음`을 확인한 것으로 처리합니다.

`ProposalDraft` 요청 규칙 (`PUT …/draft`, `POST /api/planner/me/proposals`)
- `days`는 의뢰서에서 내 활동 권역 줄의 기간과 같아야 해요(`day` 1부터, `date` 순서대로). 다르면 400 `INVALID_PROPOSAL_DRAFT`.
- 칸 `id`는 프론트가 만든 50자 이하 문자열이며 제안서 안에서 겹치지 않아요. 하루 최대 12곳.
- `source=LIBRARY`는 `placeId`(내 활성 장소함 장소)만 보내면 되고 이름·카테고리·휴무·운영 정보 확인 여부는 서버가 장소함 값으로 채워요. 요청의 같은 필드는 무시해요.
- `source=KAKAO_DIRECT`는 처음 넣을 때 `placeToken`, 이후 저장은 같은 칸 `id`와 `kakaoId`로 이전 snapshot을 이어 써요. 둘 다 없으면 400 `MAP_PLACE_REQUIRED`. `closedDays`·`operatingInfoConfirmed`는 요청 값을 써요(장소함 규칙과 같음).
- `time`은 `HH:mm`, `meal`은 `아침`·`점심`·`저녁`·`null`. `memo`(게스트 공개 추천 문구)·`response`는 500자, `hint`는 100자 이하.
- 가린 칸 `price`는 0~10도장. 공개 칸(`blind=false`)은 서버가 `price=0`, `hint=""`로 저장해요.
- 응답의 `placeToken`은 항상 `null`이에요(토큰 원문을 저장하지 않음).

## 응답 타입: 현지에게 (유빈이)

```ts

// regionId는 내 여행권역 id. 피드 regionId 필터 기본값·지역 선택 미리 채우기용
export interface Region {
  regionId: string
  group: string
  travelZone: string
}

export interface Me {
  loggedIn: boolean
  nickname: string
  region: Region | null
  setupDone: boolean
  regionChangedAt: string | null
}

export type TripRequestStatus = 'OPEN' | 'CLOSED' | 'TRAVELED' | 'ENDED'

// 의뢰서의 권역 한 줄(visit 순서대로). group·travelZone은 화면 표시용 이름
export interface TripRegion {
  regionId: string
  group: string
  travelZone: string
  startDate: string
  endDate: string
}

export interface TripRequestCard {
  id: string
  regions: TripRegion[]
  // 전체 기간 = 권역 기간 min~max
  startDate: string
  endDate: string
  women: number
  men: number
  budgetPerPersonWon: number
  purposes: string[]
  tags: string[]
  status: TripRequestStatus
  // 제안서 기능 전까지 0
  proposalCount: number
  // 주인이 아닌 사람이 상세를 열 때마다 +1
  viewCount: number
}

export interface TripRequestDetail extends TripRequestCard {
  excludedTransports: string[]
  notes: string
  // AI 되묻기로 확정한 조건. "‘표현’ → 고른 답" 문장. 카드 태그에는 넣지 않음
  confirmedConditions: string[]
  // 수정 화면에 그대로 다시 채워 보낼 수 있는 원본
  clarifications: ClarifyAnswer[]
  // 마지막 권역 종료일 23:59 Asia/Seoul. 유빈이가 직접 마감하면 그 전에 닫힘
  autoCloseAt: string
  editable: boolean
}

// 권역 1~3개, 권역별 기간. 기간끼리 겹치면 안 되고 방문 순서는 서버가 날짜순으로 매긴다.
export interface TripRegionInput {
  regionId: string
  startDate: string
  endDate: string
}

export interface TripRequestInput {
  regions: TripRegionInput[]
  women: number
  men: number
  // 고른 순서 = 순위. 관광·덕질·쇼핑·효도·힐링·데이트·먹거리·호캉스·액티비티
  purposes: string[]
  budgetPerPersonWon: number
  // 대중교통·비행기·배·자차·렌터카·택시·도보·자전거
  excludedTransports: string[]
  // 1000자까지
  notes: string
  // AI 되묻기에서 고른 답. 최대 3개. quote가 notes에 없으면(공백 정리 후 비교) 저장하지 않고 버림. 수정하면 통째로 교체
  clarifications: ClarifyAnswer[]
  // "이 의뢰서로 새로 쓰기"일 때 내 이전 의뢰서 id. 작성에서만 쓰고 수정에서는 무시. 빈 문자열은 없는 것과 같음
  sourceTripRequestId?: string | null
}

// AI 되묻기: LLM은 질문과 선택지만 만든다. 유빈이가 고른 답만 저장된다.
export interface ClarifyQuestion {
  id: string
  quote: string
  question: string
  options: string[]
}
// 받은 ClarifyQuestion의 quote·question과 고른 option을 그대로 보낸다. quote 100자, question 100자, answer 30자까지
export interface ClarifyAnswer {
  quote: string
  question: string
  answer: string
}

export interface MyTripRequest {
  id: string
  regions: TripRegion[]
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
  // 요청 반영도 0~100(1점 단위). 맞춤순(sort=fit, 기본) 정렬 기준 [BE 추가]
  fitScore: number
  // fitScore의 10점 구간 0~10. 화면이 fitScore로 바뀌면 뺀다
  fitGrade: number
  // 봉한 카드의 동선 미리보기. 좌표는 Proposal 상세 mapPos와 같은 값, 봐도 unread는 그대로 [BE 추가]
  routePreview: { day: number; points: { x: number; y: number; unlocked: boolean }[] }[]
}

export type BadgeKind = 'PASS' | 'CHECK' | 'VIOLATION'
// RULE: 플래너가 확인한 운영 정보로 통과 [BE 추가]
export type BadgeSource = 'PUBLIC_DATA' | 'AI' | 'RULE'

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
  // 제출 때 장소의 인허가 공공데이터 확인 상태. badge.source와 따로 본다. 잠긴 칸도 내려 준다 [BE 추가]
  verification: 'KAKAO_ONLY' | 'PUBLIC_DATA_VERIFIED'
  ownerRecommended: boolean
  blind: boolean
  price: number
  hint: string | null
  unlocked: boolean
  place: SlotContent | null
  // 지도 위치(10~90). 범위는 열린 칸으로만 잡고, 잠긴 칸은 10 단위 대략 위치다.
  mapPos: { x: number; y: number }
}

export interface SlotContent {
  name: string
  category: PlaceCategory
  addressName: string
  roadAddressName: string | null
  latitude: number
  longitude: number
  phone: string | null
  placeUrl: string
  note: string
}

export interface ProposalDay {
  day: number
  date: string
  slots: ProposalSlot[]
  // legs[i]는 i번째 칸에서 다음 칸으로 가는 이동. 잠긴 칸이 끼면 "이동 약 10분"(5분 단위, 거리·수단 없음), 시간을 모르면 "열면 보여요"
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

// ROUTE_OPTIMIZE: 내 일정 동선 최적화(무료 3번 뒤 1번에 1도장) [BE 추가]
export type LedgerKind = 'CHARGE' | 'BONUS' | 'UNLOCK_ALL' | 'UNLOCK_SLOT' | 'ROUTE_OPTIMIZE' | 'REVERSAL'
export interface LedgerItem {
  id: string
  at: string
  kind: LedgerKind
  title: string
  detail: string
  amount: number
  proposalId: string | null
  tripRequestId: string | null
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
  tripRequestId: string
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
  // 카카오 장소 ID. 여러 현지가 같은 장소를 추천했는지 셀 때 쓴다. 연 칸·공개 칸만 [BE 추가]
  placeKey: string | null
  // 현지가 칸에 적은 한 줄 설명. 연 칸·공개 칸만 [BE 추가]
  note: string | null
}

// 동선 비교. 거리·시간은 제안서 legs와 같은 기준(직선거리 × 1.3)으로 칸 사이를 더한 값
export interface MyPlanRoute {
  distanceM: number
  minutes: number
  // 되돌아가는 길, 긴 이동 있음, 모두 걸어서
  badges: string[]
}

// 동선 최적화 결과. 시각은 그대로, 순서만 바뀐다. 요청에 Idempotency-Key 필수
export interface MyPlanOrder {
  order: string[]
  // 왜 이 순서인지 AI가 쓴 두세 문장(최대 300자). AI를 못 쓰면 대신 정렬했다는 안내
  reason: string
  before: MyPlanRoute
  after: MyPlanRoute
  // 가까운 곳끼리, 되돌아가지 않게, 식사 시간에 식당, 숙소는 마지막, 같은 곳은 시간 띄워서
  intents: string[]
  // 이번 요청 뒤 남은 무료 횟수
  freeLeft: number
  // 이번에 쓴 도장(무료·AI를 못 쓴 정렬·AI가 같은 순서를 돌려준 경우·같은 입력 다시 보내기는 0)
  spent: number
}

export interface MyPlan {
  requestId: string
  title: string
  days: { day: number; date: string }[]
  candidates: MyPlanCandidate[]
  // 배열 순서 = 방문 순서
  selected: Record<number, string[]>
  // 예전 모양: 칸별 첫 방문의 바꾼 시각 HH:mm
  times: Record<string, string>
  // 날짜별 방문(순서 = 방문 순서). 같은 칸이 하루 3번까지, 연달아는 안 옴
  visits: Record<number, MyPlanVisit[]>
  // 이 일정에서 남은 무료 동선 최적화 횟수(일정당 3번, 그 뒤로는 1번에 1도장) [BE 추가]
  optimizeFreeLeft: number
}

export interface MyPlanVisit {
  slotId: string
  // 여행자가 정한 시각 HH:mm. null이면 후보의 time
  time: string | null
}

// visits를 보내면 그것만 쓴다. 예전 모양(selected + times)은 같은 칸 한 번만.
export interface MyPlanSave {
  visits?: Record<number, { slotId: string; time?: string | null }[]>
  selected?: Record<number, string[]>
  times?: Record<string, string>
}
```

## 응답 타입: 유빈이에게 (현지)

```ts
export interface Region {
  group: string
  travelZone: string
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
  // PREMIUM일 때 이번 이용 기간의 끝. autoRenew=true면 이때 갱신하고, false면 이때 BASIC으로 돌아간다. 그 밖에는 null.
  premiumEnd: string | null
  autoRenew: boolean
  // 현재 MVP 상품 seed는 9,900원. 상품이 없으면 null.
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
  // 아래 3개 count는 현재 페이지가 아니라 Planner 활동 지역 전체 집계다.
  openCount: number
  zeroProposalCount: number
  libraryCount: number
  items: FeedItem[]
  nextCursor: string | null
}

export type PlaceCategory = '식당' | '카페' | '숙소' | '볼거리' | '즐길거리' | '쇼핑'
export const CATEGORIES: PlaceCategory[] = ['식당', '카페', '숙소', '볼거리', '즐길거리', '쇼핑']

export type ClosedDay =
  | 'MONDAY'
  | 'TUESDAY'
  | 'WEDNESDAY'
  | 'THURSDAY'
  | 'FRIDAY'
  | 'SATURDAY'
  | 'SUNDAY'

// 한 요일의 영업 시간. HH:mm(00:00~23:59), open≠close. close가 open보다 이르면 자정을 넘겨 닫음(18:00~02:00)
export interface OpeningHours {
  day: ClosedDay
  open: string
  close: string
}

export interface LibraryPlace {
  id: string
  kakaoId: string
  name: string
  // 목록 표시용 '시·군·구 동·읍·면' (예: '강릉시 초당동'). 지번 주소에서 시·도와 번지를 뺀 값
  area: string
  category: PlaceCategory
  memo: string
  closedDays: ClosedDay[]
  // 요일별 영업 시간(월→일 순). 없는 요일은 모름
  openingHours: OpeningHours[]
  status: 'OPEN' | 'SUSPECT_CLOSED' | 'CLOSED'
  verificationStatus: 'KAKAO_ONLY' | 'PUBLIC_DATA_VERIFIED'
  closedDaysSource: 'UNCONFIRMED' | 'PLANNER_CONFIRMED'
  publicDataCheckedAt: string | null
  closedDaysCheckedAt: string | null
  placeUrl: string
  // 카카오 장소 좌표(WGS84). 제안서 쓰기 화면 지도용 [BE 추가]
  latitude: number
  longitude: number
  // 낙관적 잠금 버전. PATCH 본문과 DELETE 쿼리에 그대로 보내며, 다르면 409 PLACE_UPDATE_CONFLICT
  version: number
}

export interface LibraryPlaceList {
  items: LibraryPlace[]
  totalCount: number
  capacity: 300
}

// 카카오 장소 검색 결과. 직접 입력은 받지 않는다.
export interface MapPlace {
  kakaoId: string
  name: string
  // LibraryPlace.area와 같은 규칙. 전체 주소는 addressName·roadAddressName
  area: string
  kind: string
  category: PlaceCategory
  addressName: string
  roadAddressName: string | null
  phone: string | null
  latitude: number
  longitude: number
  placeUrl: string
  // 백엔드가 확인한 카카오 검색 결과임을 증명하는 10분 유효 opaque 서명 토큰
  placeToken: string
}

export interface PlaceSearchResult {
  items: MapPlace[]
  page: number
  isEnd: boolean
}

export type BadgeKind = 'PASS' | 'CHECK' | 'VIOLATION'

export interface DraftItem {
  id: string
  source: 'LIBRARY' | 'KAKAO_DIRECT'
  placeId: string | null
  // KAKAO_DIRECT 입력 시에만 전달하며 백엔드가 즉시 검증한 뒤 원문을 저장하지 않는다.
  placeToken?: string | null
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
  closedDays: ClosedDay[]
  operatingInfoConfirmed: boolean
  // 요일별 영업 시간. LIBRARY는 장소함 값으로 채움. KAKAO_DIRECT는 선택이고 빼면(null) 같은 장소로 저장한 값 유지,
  // 운영 정보를 확인했을 때만 받고 정기 휴무 요일 시간은 버림 [BE 추가]
  openingHours?: OpeningHours[]
  // 응답 전용 좌표(WGS84). 작업본을 저장할 때의 장소 좌표(LIBRARY도 저장 때 장소함 값이라 그 뒤 장소함을 새로고침하면 다를 수 있음). 요청에 보내도 무시 [BE 추가]
  latitude?: number | null
  longitude?: number | null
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
  // 여행자가 의뢰서를 고쳐 서버가 작업본을 새 날짜로 옮겼을 때의 안내. 다시 저장하면 null. 저장 요청에서는 무시
  notice?: string | null
}

export interface ItemValidation {
  itemId: string
  kind: BadgeKind
  source: 'PUBLIC_DATA' | 'AI' | 'RULE'
  message: string
  // CHECK·AI + true: 미해결 충돌(제출 차단). CHECK·AI + false: 단순 미검증 안내
  needsResponse: boolean
}

export interface ValidationResult {
  items: ItemValidation[]
  steps: {
    label: string
    result: string
    kind: BadgeKind
    unavailableReason: 'RATE_LIMITED' | 'CHECK_FAILED' | 'NOT_CHECKED' | null
    retryAt: string | null // UTC ISO-8601. 한도 초과 시 가장 이른 재시도 시점
  }[]
  canSubmit: boolean // 규칙 위반·미해결 AI 충돌 등 problems가 없으면 true. 이전 충돌은 AI 확인 실패 시에도 유지
  problems: string[]
}

export interface AiPick {
  placeId: string
  name: string
  reason: string
  // 운영 정보 미확인이거나 확인한 지 30일이 지나 '확인 필요'. 그대로 넣으면 제출 검증에서 위반
  needsCheck: boolean
  // 의뢰서 여행권역 밖 장소(주소의 시·군·구 기준). 주소로 판단할 수 없으면 false
  outsideRegion: boolean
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
