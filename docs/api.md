# REST API 목록 (프론트 기준 초안)

`guest/src/api/index.ts`, `planner/src/api/index.ts` 에서 뽑은 목록이에요. 요청 본문과 응답 모양은 [dto.md](dto.md), 오류 코드는 [errors.md](errors.md), 상태값은 [states.md](states.md), 로그인은 [auth.md](auth.md)에 있어요.
공개 API 스펙은 되돌리기 비싼 곳이라, 백엔드와 합의되면 이 문서와 두 `types.ts` 를 같이 고쳐 주세요.

공통 규칙
- 오류 응답은 `{ "code": "INSUFFICIENT_STAMPS", "message": "…" }` 모양. 화면은 `code` 로 분기해요.
- 돈이 움직이는 요청(열람·결제)에는 `Idempotency-Key` 헤더. 같은 키 + 다른 내용 → 409 `IDEMPOTENCY_KEY_REUSED`.
- 금액: 도장은 정수(1도장 = 100원), 원은 `…Won` 접미사의 정수.
- `GET /api/proposals/{id}` 는 항상 가린 버전. 장소 내용은 `…/slots/{slotId}/content` 로만, 원장에 열람 기록이 있을 때만.
- 현지 개인 데이터는 `/api/planner/me/...` 로만.

## 현지에게 (유빈이)

| 메서드 | 주소 | 함수 | 응답 | 헤더 |
|---|---|---|---|---|
| GET | `/api/me` | `me` | `Me` |  |
| POST | `/api/auth/{provider}/mock-login` | `login` | `Me` |  |
| POST | `/api/auth/logout` | `logout` | `void` |  |
| POST | `/api/me/setup` | `setup` | `Me` |  |
| PATCH | `/api/me/nickname` | `changeNickname` | `Me` |  |
| PATCH | `/api/me/region` | `changeRegion` | `Me` |  |
| GET | `/api/regions` | `regions` | `Record<string, string[]>` |  |
| GET | `/api/trip-requests?sido={sido}&sigungu={sigungu}&sort=views|latest` | `feed` | `TripRequestCard[]` |  |
| POST | `/api/trip-requests/clarify` | `clarify` | `ClarifyQuestion[]` |  |
| POST | `/api/trip-requests` | `createRequest` | `{ id: string }` |  |
| GET | `/api/me/trip-requests` | `myRequests` | `MyTripRequest[]` |  |
| GET | `/api/trip-requests/{id}` | `request` | `TripRequestDetail` |  |
| POST | `/api/trip-requests/{id}/close` | `closeRequest` | `TripRequestDetail` |  |
| GET | `/api/trip-requests/{id}/proposals?sort={sort}` | `proposalsOf` | `ProposalSummary[]` |  |
| GET | `/api/proposals/{id}` | `proposal` | `Proposal` |  |
| GET | `/api/proposals/{proposalId}/slots/{slotId}/content` | `slotContent` | `SlotContent` |  |
| POST | `/api/proposals/{proposalId}/unlocks` | `unlock` | `UnlockResult` | Idempotency-Key |
| GET | `/api/me/wallet` | `wallet` | `Wallet` |  |
| GET | `/api/me/ledger` | `ledger` | `LedgerItem[]` |  |
| GET | `/api/charge-packages` | `chargePackages` | `ChargePackage[]` |  |
| POST | `/api/payments` | `pay` | `PaymentResult` | Idempotency-Key |
| GET | `/api/proposals/{proposalId}/review-target` | `reviewTarget` | `ReviewTarget` |  |
| POST | `/api/proposals/{proposalId}/reviews` | `writeReview` | `void` |  |
| GET | `/api/me/unlocked-proposals` | `unlockedProposals` | `UnlockedProposal[]` |  |
| GET | `/api/me/trip-requests/{requestId}/my-plan` | `myPlan` | `MyPlan` |  |
| PUT | `/api/me/trip-requests/{requestId}/my-plan` | `saveMyPlan` | `MyPlan` |  |
| POST | `/api/me/trip-requests/{requestId}/my-plan/order` | `orderMyPlan` | `string[]` |  |

## 유빈이에게 (현지)

| 메서드 | 주소 | 함수 | 응답 | 헤더 |
|---|---|---|---|---|
| GET | `/api/planner/me` | `me` | `PlannerMe` |  |
| POST | `/api/auth/{provider}/mock-login` | `login` | `PlannerMe` |  |
| POST | `/api/auth/logout` | `logout` | `void` |  |
| POST | `/api/planner/me/onboarding` | `onboard` | `PlannerMe` |  |
| PATCH | `/api/planner/me/region` | `changeRegion` | `PlannerMe` |  |
| GET | `/api/regions` | `regions` | `Record<string, string[]>` |  |
| GET | `/api/planner/me/feed?sort={sort}&hideProposed={hideProposed}` | `feed` | `FeedSummary` |  |
| GET | `/api/planner/me/library-places?category={category}` | `library` | `LibraryPlace[]` |  |
| GET | `/api/places/search?q=${encodeURIComponent(q)}` | `searchMap` | `MapPlace[]` |  |
| POST | `/api/planner/me/library-places` | `addPlace` | `LibraryPlace` |  |
| GET | `/api/planner/me/proposals/draft?requestId={requestId}` | `draft` | `ProposalDraft` |  |
| PUT | `/api/planner/me/proposals/draft?requestId={requestId}` | `saveDraft` | `ProposalDraft` |  |
| POST | `/api/planner/me/proposals/validate` | `validate` | `ValidationResult` |  |
| POST | `/api/planner/me/proposals/ai-picks` | `aiPicks` | `AiPick[]` |  |
| POST | `/api/planner/me/proposals/route` | `route` | `RouteResult[]` |  |
| POST | `/api/planner/me/proposals` | `submit` | `{ proposalId: string }` |  |
| GET | `/api/planner/me/proposals` | `myProposals` | `MyProposalRow[]` |  |
| POST | `/api/planner/me/subscription` | `startPremium` | `PlannerMe` |  |
| PATCH | `/api/planner/me/subscription` | `setAutoRenew` | `PlannerMe` |  |
| GET | `/api/planner/me/settlements?month=YYYY-MM` | `settlements` | `Settlement` |  |
