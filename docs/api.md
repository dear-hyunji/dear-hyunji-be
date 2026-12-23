# REST API 계약

초기 목록은 `guest/src/api/index.ts`, `planner/src/api/index.ts`에서 가져왔고 현재는 이 문서가 백엔드 REST 계약 원본입니다. 요청·응답은 [dto.md](dto.md), 오류는 [errors.md](errors.md), 상태는 [states.md](states.md), 인증은 [auth.md](auth.md)를 따릅니다.
공개 API 변경은 이 문서와 두 프론트의 `src/api`, `types.ts`, Mock 서버를 같은 PR 또는 연결된 PR에서 동기화합니다.

공통 규칙
- 오류 응답은 `{ "code": "INSUFFICIENT_STAMPS", "message": "…" }` 모양. 화면은 `code` 로 분기해요.
- 돈이 움직이는 요청(열람·결제)에는 `Idempotency-Key` 헤더. 같은 키 + 다른 내용 → 409 `IDEMPOTENCY_KEY_REUSED`.
- 금액: 도장은 정수(1도장 = 100원), 원은 `…Won` 접미사의 정수.
- 공개 JSON의 모든 ID는 문자열입니다.
- cursor 목록의 `limit` 기본값은 20, 범위는 1~100입니다. cursor는 클라이언트가 해석하지 않는 opaque 문자열이며 endpoint·sort·filter와 마지막 정렬 키·ID에 묶입니다. 인증 목록은 로그인 사용자에도 묶입니다.
- cursor 형식·위변조·다른 조건에서의 재사용은 400 `INVALID_CURSOR`입니다. 정렬·필터 변경 시 cursor를 버리고 첫 페이지부터 조회합니다.
- `GET /api/proposals/{id}` 는 서버가 가린 버전. 원장에 열람 기록이 있거나 가리지 않은 칸만 `place`를 채우고, 잠긴 칸은 `place: null`·대략 위치·이동 숨김으로 보낸다.
- 현지 개인 데이터는 `/api/planner/me/...` 로만.

## 공통 인증

| 메서드 | 주소 | 함수 | 응답 | 비고 |
|---|---|---|---|---|
| GET | `/api/csrf` | `csrf` | `204 No Content` | `XSRF-TOKEN` 쿠키 발급, 인증 불필요 |

## 현지에게 (유빈이)

| 메서드 | 주소 | 함수 | 응답 | 헤더 |
|---|---|---|---|---|
| GET | `/api/me` | `me` | `Me` |  |
| POST | `/api/auth/{provider}/mock-login` | `login` | `204 No Content` | 세션만 생성. 이어서 `GET /api/csrf`, `GET /api/me` |
| POST | `/api/auth/logout` | `logout` | `void` |  |
| POST | `/api/me/setup` | `setup` | `Me` |  |
| PATCH | `/api/me/nickname` | `changeNickname` | `Me` | 앞뒤 공백을 자른 뒤 2~12자 한글·영문·숫자(400 `INVALID_NICKNAME`), 중복 허용. 설정 전 409 `SETUP_REQUIRED` |
| PATCH | `/api/me/region` | `changeRegion` | `Me` | 마지막 변경(처음엔 첫 정보 설정) 뒤 30일이 지나야 바꿈(429 `REGION_CHANGE_TOO_SOON`, message에 남은 일수). 같은 지역이면 지역 검증 없이 그대로 200. 빈 값 400 `REGION_REQUIRED`, 고를 수 없는 지역 400 `REGION_INVALID`. 설정 전 409 `SETUP_REQUIRED` |
| DELETE | `/api/me` | `withdraw` | `204 No Content` | 회원 탈퇴(F1308). 행을 지우지 않고 비활성화: `accounts.withdrawn_at` 기록, 닉네임 `(탈퇴한 사용자)`, 모집 중 의뢰서는 `CLOSED`, 소셜 연결 끊음(같은 계정으로 다시 오면 새 회원). 받은 제안서·열람·후기·원장·정산은 그대로 남고 남은 도장은 더 쓸 수 없음. 이 세션은 바로 끊기고 다른 기기 세션도 다음 요청에서 끊김(401). 결제 진행 중(`REQUESTED`·`UNKNOWN`) 409 `PAYMENT_IN_PROGRESS`, 현지 프로필이 있으면 409 `PLANNER_PROFILE_EXISTS`. 첫 설정 전에도 가능, 이미 탈퇴했으면 그대로 204 |
| GET | `/api/regions` | `regions` | `RegionGroup[]` | 인증 불필요. 여행권역마다 포함된 시·군·구(`districts`) |
| GET | `/api/trip-requests?regionId={regionId?}&sort={views,latest}&cursor={cursor?}&limit={1..100}` | `feed` | `CursorPage<TripRequestCard>` | 인증 불필요. 모집 중 먼저, 그다음 마감. 여행 완료·종료는 제외. sort 기본 `views`, regionId 없으면 전체. regionId가 상위 지역(`RegionGroup.id`)이면 그 아래 활성 여행권역 중 하나라도 들어간 의뢰서, 여행권역이면 그 권역. 없는 id·비활성은 400 `REGION_INVALID` |
| POST | `/api/trip-requests/clarify` | `clarify` | `ClarifyQuestion[]` | 최초 설정 필요. 계정당 1시간 10번(넘으면 429), 같은 요청사항은 10분 동안 지난 결과(횟수 안 셈). AI 실패 시 `[]`. body `{ notes, excludedTransports? }`: 뺀 이동수단 라벨(작성과 같은 8개)을 보내면 요청사항과 어긋나거나(택시 뺐는데 "택시 타고 싶어요") 요청사항 안에서 이동수단 말이 모순될 때도 어느 쪽인지 묻는다. 없는 라벨 400 `INVALID_TRANSPORT`, 안 보내면 예전과 같음 |
| POST | `/api/trip-requests` | `createRequest` | `201 { id: string }` | 전체 기간 6박 7일까지(넘으면 400 `TRIP_TOO_LONG`, 수정·새로 쓰기도 같음). 인당 경비는 0~10,000,000원 정수. 제외 이동수단이 8개 전부면 400 `ALL_TRANSPORTS_EXCLUDED` |
| GET | `/api/me/trip-requests` | `myRequests` | `MyTripRequest[]` |  |
| GET | `/api/trip-requests/{id}` | `request` | `TripRequestDetail` |  |
| POST | `/api/trip-requests/{id}/close` | `closeRequest` | `TripRequestDetail` | 주인만. `OPEN`이 아니면 409 `INVALID_TRANSITION`, 남의 의뢰서는 403 `FORBIDDEN` |
| PUT | `/api/trip-requests/{id}` | `updateRequest` | `TripRequestDetail` | 주인만. 본문은 `TripRequestInput`(sourceTripRequestId 무시). 마감·마감 시각 지남 409 `REQUEST_CLOSED`, 제안 1건 이상 409 `REQUEST_LOCKED` |
| DELETE | `/api/trip-requests/{id}` | `deleteRequest` | `204 No Content` | 수정과 같은 조건. 이 의뢰서로 새로 쓴 의뢰서는 원본 연결만 끊김 |
| GET | `/api/trip-requests/{id}/proposals?sort={fit,score,latest}` | `proposalsOf` | `ProposalSummary[]` | 의뢰서 주인만(403 `FORBIDDEN`, 없는 의뢰서 404 `NOT_FOUND`, 설정 전 409 `SETUP_REQUIRED`). 임시저장 제외. sort 기본 `fit`(맞춤순: `fitScore` 높은 순 → 현지력 높은 순 → 프리미엄 먼저 → 최신순), `score`는 현지력 높은 순(같으면 최신순), `latest`는 처음 제출한 시각 최신순(다시 제출해도 순서 유지), 그 밖은 400 `BAD_REQUEST`. `plannerLabel`은 제안서 권역 이름 + " 현지", `premium`은 체험·프리미엄 구독 중. `passCount`·`checkCount`는 제출 때 저장한 칸 배지 수. `fullPriceNow`는 이 여행자가 칸 열기로 낸 도장을 뺀 남은 전체 열기 가격(전체를 열었으면 0). `unread`는 상세를 연 적도 도장으로 연 적도 없음. `fitScore`는 요청 반영도 0~100(1점 단위), `fitGrade`는 그 10점 구간(0~10, 화면이 fitScore로 바뀌면 뺌): 제출(다시 제출 포함) 때 코드 점수 60(목적 반영 30: 목적마다 순위 비중(n개 중 1순위 n … 마지막 1, 합 1)만큼까지 그 목적에 맞는 칸 비율을 인정해 합산, AI가 요청사항과 어긋날 수 있다고 본 칸 중 대응을 적은 비율 20, 빈 Day 없음 10) + AI 점수 0~40으로 매겨 저장하고, AI 점수가 없으면(키 없음·실패·범위 밖 답) AI 자리에 중간값 20. 목록은 저장한 값만 쓰고 LLM을 부르지 않음. 이유는 가린 칸 내용이 샐 수 있어 내려 주지 않음. 점수 없는 옛 제안서는 목록을 처음 볼 때 코드 점수 + 20으로 채움. `routePreview`는 봉한 카드용 동선 미리보기: Day별 칸 순서대로 `{ x, y, unlocked }`, 좌표는 `GET /api/proposals/{id}`의 `mapPos`와 같은 규칙·같은 값(범위는 열린 칸으로 잡고 잠긴 칸은 10 단위 대략 위치). 목록을 봐도 읽음은 남지 않아 `unread`는 그대로 |
| GET | `/api/proposals/{id}` | `proposal` | `Proposal` | 의뢰서 주인만(403 `FORBIDDEN`), 없거나 임시저장 404 `NOT_FOUND`, 설정 전 409 `SETUP_REQUIRED`. 이 여행자가 열지 않은 가린 칸은 `place: null`, `mapPos`는 10~90 지도 위치. 범위는 열린 칸 좌표로만 잡고(잠긴 칸 좌표 역산 방지), 잠긴 칸은 범위 끝에 붙여 10 단위로 반올림. 열린 칸이 한 축에서 퍼져 있지 않으면 그 축은 전체 칸으로 잡고 열린 칸도 반올림. 잠긴 칸 `price`는 min(칸 가격, `fullPriceNow`), 열린 칸 0. `hint`는 가린 칸만. `legs`는 제출된 칸 좌표로 추정한 이동(의뢰서 제외 이동수단 반영). 잠긴 칸이 끼는 구간은 거리·수단 없이 5분 단위로 반올림한 시간만 `"이동 약 10분"`(최소 5분, 1시간 넘으면 `"이동 약 1시간 5분"`), 시간을 못 정하면(좌표 없음·탈것 모두 제외) `"열면 보여요"`. 연 칸의 `place`에는 주소(`addressName`·`roadAddressName`)와 카카오맵 링크(`placeUrl`)가 있음. `badge`는 제출 때 저장한 결과. `verification`은 제출 때 장소함의 인허가 공공데이터 확인 상태(`KAKAO_ONLY`·`PUBLIC_DATA_VERIFIED`, 장소함에 없는 칸은 `KAKAO_ONLY`)로 `badge.source`와 따로 내려 주고, 잠긴 칸도 내려 줌. `review`는 이 현지가 받은 후기 중 글이 있는 가장 최근 것(`text` 연락처 가림, `meta`=`닉네임 · N인 · M월 여행`), 없으면 `null`. 처음 열면 목록의 `unread`가 꺼짐 |
| GET | `/api/proposals/{proposalId}/slots/{slotId}/content` | `slotContent` | `SlotContent` | 공개 칸 또는 열람 권한 확인 후 제출 당시 장소 snapshot 반환. **구현 보류**: 상세가 열린 칸 `place`를 함께 주고 화면에서 쓰지 않음 |
| POST | `/api/proposals/{proposalId}/unlocks` | `unlock` | `UnlockResult` | Idempotency-Key. 의뢰서 주인만(403 `FORBIDDEN`). `scope=ALL`은 전부, `scope=SLOT`은 `slotId` 칸 하나(없으면 400 `BAD_REQUEST`). 전체 열기 차감 = max(0, 전체가 - 이미 연 칸 가격 합), 칸 열기 차감 = min(칸 가격, 남은 전체가), 0이면 원장 기록 없음. `fullPriceNow`는 열고 난 뒤 남은 전체가(전체 열기는 0). 이미 연 칸이나 전체 열기 뒤 칸 열기 409 `ALREADY_UNLOCKED`. 없거나 제출 전 제안서, 그 제안서의 가린 칸이 아니면 404 `NOT_FOUND`, 기한 지난 제안서 409 `INVALID_TRANSITION`. 첫 열람이면 제안서가 `LOCKED`가 됨 |
| GET | `/api/me/wallet` | `wallet` | `Wallet` | 충전 도장 `paid`, 보너스 도장 `bonus`. 설정 전 409 `SETUP_REQUIRED` |
| GET | `/api/me/ledger?cursor={cursor?}&limit={1..100}` | `ledger` | `CursorPage<LedgerItem>` | 원장 최신순. `amount`는 충전·보너스·되돌림 양수, 열람 음수. `at`은 +09:00 ISO-8601. 열람과 그 되돌림은 `proposalId`·`tripRequestId`와 `detail`에 여행 날짜(예: `12/24~12/26 여행`), 나머지는 null. cursor는 로그인 사용자에 묶임 |
| GET | `/api/charge-packages` | `chargePackages` | `ChargePackage[]` | 인증 불필요. 판매 중 상품만 표시 순서대로 |
| POST | `/api/payments` | `pay` | `PaymentResult` | Idempotency-Key. 200. 같은 키 재요청은 첫 결과 반환. 승인 여부 불명이면 409 `PAYMENT_RESULT_UNKNOWN`, 같은 키 재요청 때 PG 조회로 확정. 1분 넘게 `REQUESTED`로 멈춘 결제도 같은 키 재요청·복구 배치가 PG 조회로 확정([states.md](states.md) 4). 프로토타입은 FakePaymentGateway로 즉시 승인 |
| GET | `/api/proposals/{proposalId}/review-target` | `reviewTarget` | `ReviewTarget` | 작성과 같은 조건을 미리 확인. `title`은 `권역 → 권역 · 시작일 ~ 종료일`, `deadline`은 종료일 + 14일 |
| POST | `/api/proposals/{proposalId}/reviews` | `writeReview` | `204 No Content` | 도장을 1개 이상 써서 연 제안서만(0도장·되돌린 열람·안 연 제안서는 403 `NOT_UNLOCKED`). 여행 종료 다음 날부터 14일까지(전 409 `REVIEW_NOT_OPEN`, 후 409 `REVIEW_CLOSED`). 제안서당 1번. `text`는 비워도 되고 앞뒤 공백 제거 후 200자까지. 같은 여행자가 같은 현지에게 같은 달(Asia/Seoul)에 쓴 후기는 첫 번째만 현지력에 반영 |
| GET | `/api/me/unlocked-proposals` | `unlockedProposals` | `UnlockedProposal[]` | 전체·칸 열기를 한 번이라도 한 제안서, 마지막으로 연 순서. `tripRequestId`는 그 제안서를 받은 내 의뢰서(여행 카드로 묶는 키). `title` = 권역 ` → ` + `N박 N+1일 · M.dd ~ M.dd`, `summary` = `여성 N명 · 남성 N명 · 목적·목적 · {권역} 현지 제안\n장소 N곳 · M.dd {unlockedLabel}`(날짜는 마지막으로 연 날). `unlockedLabel`은 `전체 열기`, `칸 N개 열기`, 또는 칸을 하나씩 열어 가린 칸을 모두 열었으면 `칸 N개 열어 모두 열람`. `reviewable`은 도장을 내고(0도장·되돌린 열람 제외) 연 제안서이고 여행 끝난 다음 날~14일 안, 의뢰서가 `ENDED`가 아니며 아직 안 썼을 때. `reviewed`는 후기를 썼으면 true. 설정 전 409 `SETUP_REQUIRED` |
| GET | `/api/me/trip-requests/{requestId}/my-plan` | `myPlan` | `MyPlan` | 내 의뢰서만(남의 것 403). 후보는 이 의뢰서에 제출된 제안서들의 칸 전부(도장으로 연 적 없는 제안서도 포함). 공개 칸과 연 칸은 `name`·`selectable=true`, 안 연 가린 칸은 `hint`만. `day`는 의뢰서 시작일 기준 방문 날짜. `selected`는 모든 날을 키로 보냄(빈 날은 `[]`). `visits`는 날짜별 방문 목록(같은 칸 여러 번 가능, 방문마다 time). `selected`·`times`는 예전 모양으로 같이 옴 |
| PUT | `/api/me/trip-requests/{requestId}/my-plan` | `saveMyPlan` | `MyPlan` | 통째로 바꿈(보내지 않은 날은 비움). 배열 순서 = 방문 순서(서버가 시각순으로 다시 정렬하지 않음). `times`는 선택: selected에 있는 칸만 `HH:mm`(00:00~23:59), 빠진 칸은 제안서 시각으로. 하루 20칸, 같은 칸은 한 번. 안 연 칸 403 `NOT_UNLOCKED`, 형식 오류 400 `INVALID_MY_PLAN`. 새 모양 `{ visits: Record<day, {slotId, time?}[]> }`를 보내면 그것만 씀: 같은 칸은 하루 3번까지, 바로 연달아는 400, 다른 날에도 담을 수 있음, 시각은 방문마다. 예전 모양(selected + times)은 같은 칸 한 번만 |
| POST | `/api/me/trip-requests/{requestId}/my-plan/order` | `orderMyPlan` | `MyPlanOrder` | body `{ day, visits: {slotId, time?}[] }`(또는 예전 `{ day, slotIds, times? }`). 같은 칸 하루 3번까지, 한 칸이 절반을 넘으면 400. 여러 번 담은 칸은 LLM에 횟수(visits)로 알리고, 결과에 같은 칸이 연달아 오면 버리고 가까운 곳 순서로. 저장하지 않고 순서와 이유만. 시각은 바꾸지 않음(화면이 그날 시각을 새 순서대로 다시 매김). 안 연 칸이 있으면 LLM 호출 전에 403. LLM에는 여행 목적(순위 순), 고른 칸의 이름·분류·좌표, 그날 시각 목록만 보냄. 숙소·식당 위치는 강제하지 않음. LLM 실패·키 없음·빠뜨린 응답·계정당 1시간 10회 초과면 가까운 곳부터 정렬하고 reason에 그 안내 |

## 유빈이에게 (현지)

| 메서드 | 주소 | 함수 | 응답 | 헤더 |
|---|---|---|---|---|
| GET | `/api/planner/me` | `me` | `PlannerMe` | `localScore`·`ratingCount`는 Review 현지력(후기 없으면 50, 0). 현지 등록 전이면 0, 0 |
| POST | `/api/auth/{provider}/mock-login` | `login` | `204 No Content` | 세션만 생성. 이어서 `GET /api/csrf`, `GET /api/planner/me` |
| POST | `/api/auth/logout` | `logout` | `void` |  |
| POST | `/api/planner/me/onboarding` | `onboard` | `PlannerMe` |  |
| PATCH | `/api/planner/me/region` | `changeRegion` | `PlannerMe` |  |
| GET | `/api/regions` | `regions` | `RegionGroup[]` | 인증 불필요. 여행권역마다 포함된 시·군·구(`districts`) |
| GET | `/api/planner/me/feed?sort={deadline,latest}&hideProposed={hideProposed}&cursor={cursor?}&limit={1..100}` | `feed` | `FeedSummary` | 내 활동 권역 줄이 있는 모집 중(`OPEN`) 의뢰서. 내가 여행자로 쓴 의뢰서는 빠짐. sort 기본 `deadline`(자동 마감 빠른 순), `latest`(최신 등록 순). `hideProposed=true`면 이미 제출한 의뢰서를 뺌(임시저장은 안 뺌). `startDate`·`endDate`는 내 권역 줄 기간, `deadline`은 자동 마감 시각(+09:00 ISO-8601), `urgent`는 마감까지 48시간 이하. `proposalCount`는 제출된 제안서 수(임시저장 제외), `myProposalId`는 내가 제출한 제안서. `openCount`·`zeroProposalCount`·`libraryCount`는 페이지가 아닌 권역 전체 집계(숨기기와 무관). cursor는 정렬·숨기기·권역에 묶임(다르면 400 `INVALID_CURSOR`) |
| GET | `/api/planner/places/search?q={q}&page={1..45}&size={1..15}` | `searchMap` | `PlaceSearchResult` | Planner 전용 카카오 장소 검색. `placeToken` 유효기간 10분 |
| GET | `/api/planner/me/library-places?category={category?}&status={status?}` | `library` | `LibraryPlaceList` | 활성 장소만 조회, 최대 300곳 |
| POST | `/api/planner/me/library-places` | `addPlace` | `201 LibraryPlace` | 유효한 `placeToken` 필수. 운영 정보 미확인 등록 허용. 식당·카페·숙소는 적재된 인허가데이터로 영업 상태를 확인해 영업 중과 일치하면 `PUBLIC_DATA_VERIFIED`, 미매칭·판단 불가·조회 실패는 `KAKAO_ONLY`. 같은 이름·주소의 사업장이 모두 폐업이면 422 `PLACE_CLOSED`(보관 해제 복원도 같음) (ADR-0006). `openingHours`(요일별 영업 시간)는 선택이고 운영 정보를 확인했을 때만 받음. 정기 휴무 요일 시간은 저장하지 않음. 형식 오류·요일 중복·오픈=마감·미확인인데 시간 있음은 400 `INVALID_OPENING_HOURS` |
| PATCH | `/api/planner/me/library-places/{id}` | `updatePlace` | `LibraryPlace` | 메모·정기 휴무·영업 시간·운영 정보 확인 여부 수정. `openingHours`를 빼면 지금 시간을 그대로 두고(휴무로 바뀐 요일 시간만 지움), 빈 배열이면 모두 지움. 확인 완료 시 확인 시각 갱신. 마지막으로 조회한 `version` 필수, 불일치 시 409 |
| DELETE | `/api/planner/me/library-places/{id}?version={version}` | `removePlace` | `204 No Content` | 물리 삭제가 아니라 보관 해제. `version` 불일치 시 409 `PLACE_UPDATE_CONFLICT` |
| GET | `/api/planner/me/proposals/draft?requestId={requestId}` | `draft` | `ProposalDraft` | 저장한 작업본, 없으면 내 활동 권역 기간만큼 빈 Day(저장 안 함). 열람됐거나 의뢰서 마감이면 `locked=true`. 여행자가 의뢰서를 고쳐도 권역·날짜가 그대로면 작업본은 그대로. 권역·날짜가 바뀌면 작업본을 Day 순서대로 새 날짜에 옮기고(줄어든 날의 칸은 마지막 날 끝, 하루 12곳 넘으면 버리고 전체 열기 가격을 가린 칸 합계 이하로 맞춤, 내 권역이 빠지면 작업본 삭제) 내 권역 날짜가 바뀌었으면 `notice`에 안내를 담음. 다른 권역만 바뀌면 지난 `notice`는 그대로. 다시 저장하면 `notice`는 사라짐 |
| PUT | `/api/planner/me/proposals/draft?requestId={requestId}` | `saveDraft` | `ProposalDraft` | 작업본만 저장(제출본은 다시 제출 전까지 그대로). 장소 정보는 서버가 장소함·`placeToken`으로 채움. `KAKAO_DIRECT`는 `placeToken`을 즉시 검증해 snapshot 저장하고, 이후 저장은 같은 칸 `id`·`kakaoId`면 토큰 없이 유지. 미확인 운영 정보도 임시저장 허용. `KAKAO_DIRECT` 칸의 `openingHours`는 장소함과 같은 규칙(운영 정보 확인 때만, 휴무 요일 시간 버림, 빼면 같은 장소 값 유지, 형식 오류 400 `INVALID_OPENING_HOURS`). `LIBRARY` 칸은 장소함 값으로 채움. 가린 칸이 있고 `fullPrice`가 가린 칸 가격 합계보다 크면 합계로 맞춰 저장하고 응답 `fullPrice`로 돌려줌 |
| POST | `/api/planner/me/proposals/validate` | `validate` | `ValidationResult` | 제출과 같은 규칙으로 검증만 하고 저장하지 않음. 칸마다 휴무 중복·그 요일 영업 시간 밖 시작(장소함 칸은 장소함 값, `KAKAO_DIRECT`는 칸에 적은 값. 전날 자정 넘김 영업의 새벽 포함, 시간을 적지 않은 요일은 따지지 않음)·운영 정보 미확인·확인 후 30일 초과(방문일이 아니라 검증 시점 기준, 장소함·`KAKAO_DIRECT` 모두), 장소함 장소의 `SUSPECT_CLOSED`·`CLOSED`를 `VIOLATION`으로 표시. 같은 날 앞 칸과 견주어 앞 칸 시작부터 이 칸 시작까지가 추정 이동 시간(`route`와 같은 계산, 의뢰서 제외 이동수단 반영)보다 짧거나, 앞 칸과 같은 시각·더 이른 시각이면 그 칸도 `VIOLATION`(머무는 시간은 보지 않음). 같은 장소(카카오 장소 ID)는 하루 3번까지 둘 수 있고(내 일정과 같은 기준), 바로 앞 칸과 같은 장소이거나 그날 3번을 넘는 칸은 `VIOLATION`. 전체 열기 가격이 가린 칸 합계보다 크면 임시저장·검증·제출 모두 합계로 맞추고(가린 칸이 없으면 임시저장에서는 그대로 두고 제출 때 0으로 맞춤) 막지 않음. 빈 Day·위반 건수는 `problems`. `steps`는 `1 규칙`·`2 영업 상태`·`3 AI 의미 검증` 세 단계. AI 의미 검증(F-VER-04)은 위반이 아닌 칸 중 의뢰서 요청사항·AI 되묻기로 확인한 조건(`원문 → 답`)과 어긋날 수 있는 칸을 `CHECK`·`AI`·`needsResponse=true`로 표시하고, `response`(대응 방법)를 적으면 `PASS`·`AI`(`needsResponse=true` 유지). `CHECK`는 제출을 막지 않으며 AI는 위반을 뒤집지 못함. LLM은 칸 ID와 요청사항·확인 조건 원문 일부만 고를 수 있고 서버가 확인. 요청사항이 없으면(되묻기 조건은 요청사항 안에서만 생김) 3단계 `통과 (요청사항 없음)`, 키 없음·실패·한도 초과(플래너당 1시간 60번)면 `AI 확인 못 함`(`CHECK`). LLM에는 칸마다 Day·날짜·방문 시각과 장소 이름·분류·설명, 가린 칸은 힌트도 보냄(조건을 만족하는 칸은 고르지 않도록 지시). 칸 순서·장소·날짜·시각·설명·힌트·요청사항·확인 조건이 같으면 1시간 동안 지난 결과를 씀(가격·대응 문구만 바꾸면 다시 부르지 않음, 제출도 이 결과를 씀). 고칠 수 없는 제안서는 제출과 같은 409 |
| POST | `/api/planner/me/proposals/ai-picks` | `aiPicks` | `AiPick[]` | 내 장소함에서 여행 일수 × 5곳(10~20곳)까지. 작성 화면이 분류별로 묶어 고르므로 잘 맞는 곳이 있으면 여러 분류에서 고루 고르도록 지시하고, LLM 후보와 대신 추천도 같은 권역·운영 정보 확인 묶음 안에서 분류를 번갈아 놓음. LLM은 잘 맞는 곳만 골라 이보다 적을 수 있고, 장소마다 다른 근거를 쓰며 이름만 보고 성격을 짐작하거나 메모·카카오 분류에 없는 사실을 쓰지 않도록 지시함. 앞 추천과 같은 문장을 되풀이한 추천은 버림. 코드가 먼저 폐업·폐업 의심과 여행 기간 내내 휴무인 장소를 빼고, 의뢰서 여행권역 안(장소 주소의 시·군·구가 `GET /api/regions`의 `districts`에 있음) → 운영 정보를 확인한(30일 이내, 제출 검증과 같은 기준) 장소 → 목적 순위로 후보를 40곳까지 줄인 뒤, LLM은 후보 안에서 고르고 이유만 씀(후보 밖 장소는 버림, 이름은 장소함 값). 의뢰서·메모는 지시문과 분리해 데이터로만 전달. 메모·요청사항의 전화번호·이메일은 가려서 보냄. 같은 데이터는 10분 동안 지난 결과 재사용, 플래너당 LLM 호출 시간당 20번. LLM 키 없음·실패·쓸 만한 답 없음·호출 한도 초과면 목적과 장소 분류로 대신 추천. 권역 안·확인한 장소가 먼저 오도록 결과를 다시 정렬하고, 권역 밖은 `outsideRegion=true`, 미확인·30일 지난 장소는 `needsCheck=true`. 권역 밖도 빼지는 않음(장소함이 권역 밖뿐인 현지도 추천을 받도록). 영업시간은 저장하지 않아 방문 시각과의 비교는 하지 않음. 열람·마감으로 고칠 수 없는 제안서는 빈 배열 |
| POST | `/api/planner/me/proposals/route` | `route` | `RouteResult[]` | 저장하지 않음. `legs[i]`는 i번째 칸 → i+1번째 칸. LLM 없이 좌표로 추정: 직선거리 × 1.3, 1.2km 이하는 도보, 더 멀면 자차·대중교통·렌터카·택시 중 의뢰서에서 빼지 않은 수단을 이 순서로(자차를 뺀 여행자는 차를 가져오지 않는다고 보고 렌터카보다 대중교통을 먼저). 탈것을 모두 뺀 1.2km 초과 구간은 `이동수단 확인 필요 · 거리`. 검증과 같은 이유로 고칠 수 없는 제안서는 409 |
| POST | `/api/planner/me/proposals` | `submit` | `{ proposalId: string }` | `validate`의 `canSubmit=false`면 422 `VALIDATION_FAILED`(message는 `problems` 첫 번째). 열람 전이면 다시 제출해 같은 `proposalId`의 칸을 교체. AI 의미 검증은 잠금 밖에서 먼저 받아 두고 제출 트랜잭션은 그 결과만 씀(잠금 안에서 LLM을 기다리지 않음) |
| GET | `/api/planner/me/proposals` | `myProposals` | `MyProposalRow[]` | 제출한 제안서만 최근 제출 순. `unlockCount`는 그 제안서를 연 여행자 수(전체·칸 열기 구분 없이 중복 제외, `countUnlocks` Port로 한 번에 조회) |
| GET | `/api/planner/me/proposals/drafts` | `myDrafts` | `MyProposalRow[]` | 한 번도 제출하지 않은 작업본만 최근 저장 순. 행 모양은 `myProposals`와 같고 `unlockCount`는 항상 0. 의뢰서가 마감됐으면 `editState=LOCKED_EXPIRED`. 이어 쓰기는 `GET …/draft?requestId=` |
| GET | `/api/planner/me/proposals/{proposalId}` | `submittedProposal` | `ProposalDraft` | 게스트에게 보이는 제출본(제출 때 확정한 칸 행)을 작업본 모양으로, 항상 `locked=true`. 제출 뒤 임시저장한 내용은 들어가지 않음. 칸 `id`는 제출본 칸 ID라 작업본 칸 `id`와 다르고 `placeToken`은 null. 내 제안서가 아니거나 아직 제출 안 했으면 404 |
| POST | `/api/planner/me/subscription` | `startPremium` | `PlannerMe` | 결제 시각부터 다음 달 같은 날짜·시각까지(말일 보정), 자동 갱신 켬. 체험 잔여 기간은 이어 붙이지 않음. MVP는 실제 PG 결제 없이 seed 상품으로 시작 |
| PATCH | `/api/planner/me/subscription` | `setAutoRenew` | `PlannerMe` | 체험: 종료 후 프리미엄 자동 전환 여부. 프리미엄: 끄면 `CANCELED`(기간 끝까지 유지), 기간 안에 켜면 `ACTIVE` |
| GET | `/api/planner/me/settlements?month=YYYY-MM` | `settlements` | `Settlement` | month 없으면 이번 달, 형식 오류 400 `BAD_REQUEST`. 매일 00:30 배치가 어제까지(최근 3일 재확인, 완료 기록이 없는 날은 최대 31일 전부터 따라잡음) 정산원천 Port를 읽어 원천당 1행으로 저장하므로 오늘 열람은 다음 날부터 보임. `feeRatePercent`는 소수 가능(bps/100). `rows`는 날짜·요금제·수수료율별, 최근 날짜부터. 수수료 = 매출 × 열람 시점 수수료율(1원 미만 버림), 되돌림은 음수로 상쇄하고 `unlocks`에서 뺌. `months`는 내역 있는 달(없으면 이번 달). 지급 기능 전까지 `paid=false` |

Guest `feed()`·`ledger()`의 배열 응답은 cursor envelope로 바뀌고 Planner `FeedSummary`에는 `nextCursor`가 추가됩니다. 두 프론트의 `src/api`, `types.ts`, Mock 서버는 연결된 프론트 PR에서 함께 변경해야 합니다.
