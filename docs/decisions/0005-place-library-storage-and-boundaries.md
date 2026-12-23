# ADR 0005: PlaceLibrary 저장 정책과 장소 데이터 경계

- 상태: 확정
- 결정일: 2026-12-04
- Owner: 홍정현 / PlaceLibrary·Proposal
- 필수 Reviewer: 조석래 / Guest API·Unlock·MyPlan

## 배경

플래너는 카카오 장소를 검색해 개인 장소 라이브러리에 보관하거나 제안서에서 한 번만 사용할 수 있습니다. Guest는 카카오 장소를 직접 검색하지 않고, Proposal에서 공개되었거나 Unlock으로 연 장소를 조회하고 MyPlan에 조합합니다.

카카오 장소 검색 결과를 프론트가 다시 보내게 하면 장소명·주소·좌표를 변조할 수 있습니다. 또한 카카오 장소 검색은 키워드 검색이며 `kakaoPlaceId` 하나만으로 장소 전체를 다시 조회하는 단건 API를 전제로 할 수 없습니다. 따라서 백엔드가 확인한 검색 결과임을 증명하는 서명 토큰이 필요합니다.

## 결정

### 1. 장소 선택 토큰

- 백엔드가 카카오 장소를 검색하고 각 결과에 HMAC-SHA256 서명 `placeToken`을 발급합니다.
- 토큰은 opaque 문자열이며 유효기간은 10분입니다.
- 서명 비밀값은 32바이트 이상의 운영 환경변수 `PLACE_TOKEN_SECRET`로 주입하고 저장소에 커밋하지 않습니다.
- 토큰에는 버전, 카카오 장소 ID, 장소명, 서비스·카카오 카테고리, 주소, 전화번호, 좌표, 카카오맵 URL, 발급·만료 시각을 포함합니다.
- 프론트는 토큰을 해석하지 않고 PlaceLibrary 등록 또는 Proposal의 `KAKAO_DIRECT` 장소 추가 요청에 그대로 반환합니다.
- 토큰 원문이나 카카오 원본 JSON은 DB에 임시 저장하지 않습니다.
- 지도 검색 결과나 장소함 장소를 선택하지 않아 `placeToken`과 장소함 `placeId`가 모두 없으면 400 `MAP_PLACE_REQUIRED`입니다.
- `placeToken`은 전달됐지만 형식·서명·내용이 잘못됐으면 400 `INVALID_PLACE_TOKEN`, 유효한 형식이지만 10분이 지났으면 400 `PLACE_TOKEN_EXPIRED`입니다.

### 2. 카카오 검색과 저장 범위

- 카카오 장소 검색은 Planner API에서만 제공합니다. Guest는 ProposalSlot에 저장된 장소만 사용합니다.
- 검색 주소는 `GET /api/planner/places/search`입니다.
- PlaceLibrary에는 서비스에 필요한 정규화 스냅샷만 저장하며 카카오 원본 응답 전체는 저장하지 않습니다.
- 서비스 카테고리는 `RESTAURANT`, `CAFE`, `ACCOMMODATION`, `ATTRACTION`, `ACTIVITY`, `SHOPPING`입니다.
- 분류할 수 없는 장소는 422 `UNSUPPORTED_PLACE_CATEGORY`로 등록을 거절합니다.

### 3. 폐점 상태 확인

- 유효한 카카오 장소는 공공데이터 미매칭·복수 후보·외부 장애여도 PlaceLibrary에 등록합니다.
- 미매칭·외부 장애 장소는 `KAKAO_ONLY`, 정상 영업 사업장과 매칭되면 `PUBLIC_DATA_VERIFIED`입니다.
- 공공데이터에서 이미 폐업한 장소로 명확히 확인되면 신규 등록은 422 `PLACE_CLOSED`로 거절합니다.
- 공원·해변·산책로처럼 사업장이 아닌 장소가 공공데이터에 없는 것은 정상이며 `KAKAO_ONLY`로 저장합니다.
- 등록 뒤 폐업이 명확히 확인되면 `CLOSED`, 폐업이 의심되지만 확정할 수 없으면 `SUSPECT_CLOSED`로 바꾸되 자동 삭제하지 않습니다. 단순 미매칭이나 외부 장애만으로 상태를 바꾸지 않습니다.

공공데이터 공급자와 매칭 알고리즘은 `BusinessStatusVerifier` Port 뒤에 격리합니다. 공급자가 바뀌어도 PlaceLibrary Domain Service와 공개 API 계약은 유지합니다.

### 4. 메모·휴무일·삭제

- `memo`는 플래너 내부 메모이며 최대 1000자입니다. Proposal의 Guest 공개 추천 문구로 자동 복사하지 않습니다.
- 카카오 공개 장소 검색 API에는 영업시간·휴무일 필드가 없으므로 카카오맵 장소 페이지를 크롤링하지 않습니다. 검색 결과의 `place_url`을 `카카오맵에서 확인` 링크로 제공합니다.
- 장소함 등록은 운영 정보 미확인 상태도 허용합니다. 이때 `closed_days_source=UNCONFIRMED`, `closed_days_checked_at=NULL`이며 정기 휴무 요일을 확정값으로 저장하지 않습니다.
- 플래너가 카카오맵 장소 페이지, 매장 공식 홈페이지·SNS 또는 전화 등에서 최신 운영 정보를 확인하고 확인 완료를 표시하면 `closed_days_source=PLANNER_CONFIRMED`, `closed_days_checked_at=확인 시각`으로 저장합니다.
- 정기 휴무는 월~일 Enum을 `place_library_closed_days` 자식 테이블에 저장합니다. `PLANNER_CONFIRMED`이면서 자식 행이 없으면 플래너가 `정기 휴무 없음`을 확인한 것입니다.
- Proposal 제출 검증은 방문 날짜가 `closedDays`와 겹치거나, 운영 정보가 미확인이거나, 마지막 확인 후 30일이 지났거나, 장소 상태가 `SUSPECT_CLOSED`·`CLOSED`이면 `VIOLATION`으로 제출을 막습니다. 플래너가 다시 확인해 PATCH하면 확인 시각이 갱신됩니다.
- API가 임시휴무와 향후 예외 운영을 완전히 보장하지 않으므로 Guest에게 필요한 경우 `방문 전 운영시간 확인` 안내를 표시할 수 있습니다.
- 한국관광공사 TourAPI 연동은 첫 구현 범위에서 제외합니다. 이후 관광지 휴무 문구를 추천값으로 제공할 수 있지만 플래너 최종 확인을 대체하지 않습니다. Google Places는 과금·저장·표시 정책 검토 전에는 연동하지 않습니다.
- 장소함 제거는 물리 삭제 대신 `archived_at`을 기록합니다. 기존 ProposalSlot은 영향을 받지 않습니다.
- 같은 카카오 장소를 다시 등록하면 기존 archived 항목을 검증 후 복원합니다. 복원도 활성 장소 수를 증가시키므로 신규 등록과 동일한 용량 잠금을 거칩니다.

### 5. 중복·용량·경합

- 플래너별 같은 카카오 장소는 하나만 유지하며 `UNIQUE (planner_id, kakao_place_id)`를 적용합니다.
- 활성 장소는 플래너당 최대 300개입니다.
- PlaceLibrary가 PlannerProfile Repository를 직접 참조하지 않도록 `lockForLibraryRegistration(plannerId)` Port를 사용합니다.
- 신규 등록과 archived 항목 복원 트랜잭션 모두 위 Port로 PlannerProfile 행을 `PESSIMISTIC_WRITE` 잠근 뒤 활성 개수를 확인하여 동시 요청에도 300개를 넘지 않게 합니다. 활성 장소가 이미 300개이면 복원도 409 `LIBRARY_FULL`로 실패합니다.
- 카카오·공공데이터 외부 호출은 DB 트랜잭션과 행 잠금을 시작하기 전에 끝냅니다. 공공데이터 실패는 등록 실패가 아니라 `KAKAO_ONLY`로 대체합니다.
- 장소 수정에는 낙관적 버전(`version`)을 사용합니다.

### 6. Entity와 Flyway

`place_library_items`의 확정 컬럼은 다음과 같습니다.

| 컬럼 | 타입 | 규칙 |
|---|---|---|
| `id` | `BIGINT` | PK, AUTO_INCREMENT |
| `planner_id` | `BIGINT` | `planner_profiles.id` FK, NOT NULL |
| `kakao_place_id` | `VARCHAR(50)` | NOT NULL |
| `name` | `VARCHAR(200)` | NOT NULL |
| `category` | `VARCHAR(30)` | 서비스 카테고리 CHECK |
| `kakao_category_name` | `VARCHAR(255)` | NOT NULL |
| `phone` | `VARCHAR(30)` | NULL 허용 |
| `address_name` | `VARCHAR(255)` | NOT NULL |
| `road_address_name` | `VARCHAR(255)` | NULL 허용 |
| `longitude` | `DECIMAL(11,8)` | NOT NULL |
| `latitude` | `DECIMAL(10,8)` | NOT NULL |
| `place_url` | `VARCHAR(500)` | NOT NULL |
| `memo` | `VARCHAR(1000)` | NOT NULL |
| `status` | `VARCHAR(30)` | `OPEN`, `SUSPECT_CLOSED`, `CLOSED` CHECK |
| `verification_status` | `VARCHAR(30)` | `KAKAO_ONLY`, `PUBLIC_DATA_VERIFIED` CHECK |
| `public_data_source` | `VARCHAR(50)` | NULL 허용 |
| `public_data_id` | `VARCHAR(100)` | NULL 허용 |
| `public_data_checked_at` | `DATETIME(6)` | NULL 허용 |
| `closed_days_source` | `VARCHAR(30)` | `UNCONFIRMED`, `PLANNER_CONFIRMED` CHECK, NOT NULL |
| `closed_days_checked_at` | `DATETIME(6)` | 플래너가 운영 정보를 확인한 시각, 미확인은 NULL |
| `kakao_refreshed_at` | `DATETIME(6)` | NOT NULL |
| `archived_at` | `DATETIME(6)` | NULL이면 활성 |
| `created_at`, `updated_at` | `DATETIME(6)` | NOT NULL |
| `version` | `BIGINT` | 낙관적 잠금, 기본 0 |

`place_library_closed_days`는 `(place_library_item_id, day_of_week)` 복합 PK를 사용합니다.

제약과 인덱스는 다음으로 고정합니다.

- `UNIQUE (planner_id, kakao_place_id)`
- `place_library_closed_days.place_library_item_id` → `place_library_items.id` FK
- 모든 FK 삭제 정책은 RESTRICT
- `(planner_id, archived_at, category, id)` 활성 카테고리 조회 인덱스
- `(planner_id, archived_at, status, id)` 활성 상태 조회 인덱스
- `(status, public_data_checked_at, id)` 영업 상태 재검증 인덱스

실제 Flyway 버전은 구현 시작 시 최신 migration을 확인한 후 예약합니다. 이미 적용된 migration은 수정하지 않으며 JPA는 계속 `ddl-auto=validate`를 사용합니다.

### 7. 공개 API

| 메서드 | 주소 | 책임 |
|---|---|---|
| GET | `/api/planner/places/search` | 카카오 검색과 `placeToken` 발급 |
| GET | `/api/planner/me/library-places` | 활성 장소 목록·총 개수·300개 용량 반환 |
| POST | `/api/planner/me/library-places` | 토큰 검증 후 등록 또는 복원. 운영 정보 미확인 등록 허용, 공공데이터 미확인은 `KAKAO_ONLY` |
| PATCH | `/api/planner/me/library-places/{id}` | 메모·정기 휴무·운영 정보 확인 여부 수정 및 확인 시각 갱신 |
| DELETE | `/api/planner/me/library-places/{id}` | 보관 해제 |

모든 API는 로그인·Planner 온보딩 완료가 필요합니다. `plannerId`는 요청에서 받지 않고 세션 Account에서 결정합니다.

### 8. 내부 Port

`PlaceSelectionVerifier.verify(placeToken)`은 서명·만료를 검증하고 정규화한 카카오 장소 snapshot을 반환합니다.

`BusinessStatusVerifier.verify(kakaoPlaceSnapshot)`은 `VERIFIED_OPEN`, `NO_MATCH`, `AMBIGUOUS`, `CLOSED`, `UNAVAILABLE` 중 하나를 반환합니다. `NO_MATCH`, `AMBIGUOUS`, `UNAVAILABLE`은 등록을 막지 않고 `KAKAO_ONLY`로 처리합니다.

`lockForLibraryRegistration(plannerId)`은 PlannerProfile Owner가 제공하며 장소 등록 트랜잭션의 용량 확인을 직렬화합니다. PlaceLibrary는 PlannerProfile Entity·Repository를 직접 참조하지 않습니다.

Proposal은 PlaceLibrary Entity·Repository를 직접 참조하지 않고 다음 Port만 사용합니다.

```text
getOwnedActivePlaces(plannerId, libraryPlaceIds)
```

반환값은 장소함 ID, 카카오 ID, 장소명, 카테고리, 주소, 좌표, 전화번호, 카카오맵 URL, 휴무 요일·출처·확인 시각, 상태, 검증 상태, 공공데이터 확인 시각입니다. 플래너 내부 메모는 반환하지 않습니다. 요청 순서를 보존하고 하나라도 타인 소유·보관 해제·누락이면 전체 요청을 실패시킵니다.

AI 장소 추천(F-LIB-04)은 후보를 다음 Port로 받습니다.

```text
findRecommendablePlaces(plannerId)
```

보관 해제되지 않은 `OPEN` 장소만 최근 등록 순으로 장소함 ID, 장소명, 카테고리, 카카오 분류명, 휴무 요일, 플래너 메모를 반환합니다. 추천 이유는 플래너 본인에게만 보이므로 메모를 포함하며, 이 값은 제안서 칸 snapshot이나 게스트 응답에 넣지 않습니다.

AI 추천은 후보의 장소명·카테고리·카카오 분류명·플래너 메모(200자까지)와 의뢰서의 여행 목적·인원·예산·제외 이동수단·요청사항·여행 날짜를 외부 LLM(OpenAI 호환 API)으로 보냅니다. 여행자 이름·계정·연락처 필드는 보내지 않고, 메모와 요청사항에 적힌 전화번호·이메일은 `[연락처]`로 가린 뒤 보냅니다. 서비스 개인정보 처리방침에 "AI 장소 추천 시 의뢰서 요청사항과 플래너 메모가 외부 AI 서비스로 전송됨"을 적어야 합니다. 같은 데이터는 10분 동안 지난 결과를 다시 쓰고, 플래너마다 LLM 호출을 한 시간에 20번으로 제한하며 넘으면 규칙 추천으로 대신합니다.

AI 의미 검증(F-VER-04)은 제안서 칸의 Day·방문 날짜·시각, 장소명·카테고리·여행자에게 남긴 설명(200자까지), 가린 칸의 힌트(100자까지), 대응 방법(500자까지)과 의뢰서 요청사항·되묻기로 확인한 조건을 외부 LLM으로 보냅니다. 연락처는 같은 방식으로 가리고, 처리방침 문구에 "제안서 검증 시 요청사항과 장소 설명·힌트가 외부 AI 서비스로 전송됨"을 함께 적어야 합니다. 같은 데이터는 1시간 동안 지난 결과를 다시 쓰고 플래너마다 한 시간에 60번으로 제한합니다. 2026-12-23 사용자 확정 정책에 따라 AI가 대응 방법까지 검토한 뒤에도 남은 충돌(CHECK)은 제출·재제출을 막습니다(422 VALIDATION_FAILED). AI 확인 실패·한도 초과만 있는 칸은 미검증 안내 후 제출을 허용하지만, 이미 발견한 충돌은 마지막 성공 판정을 DB에 보존하여 캐시 누락·실패 때도 해결 확인 전까지 유지합니다. AI는 규칙 위반을 뒤집지 못합니다.

Unlock·MyPlan은 열람 가능한 장소 내용을 위해 Proposal Owner의 다음 Port를 사용합니다.

```text
getSlotPlaces(slotIds)
```

요청 순서를 보존하여 `slotId`, `proposalId`, `requestId`, `blind`, `name`, `category`, `addressName`, `roadAddressName`, `latitude`, `longitude`, `phone`, `placeUrl`, Guest 공개 추천 문구 `note`를 제출 당시 ProposalSlot 스냅샷에서 일괄 반환합니다. 제출된 제안서의 슬롯만 허용하며 하나라도 없거나 임시저장 슬롯이면 전체 실패합니다. 플래너 내부 `memo`는 반환하지 않고 칸별 반복 조회를 금지합니다. Unlock·MyPlan Consumer가 공개 슬롯 여부 또는 `getUnlockedSlotIds` 결과로 열람 권한을 확인한 뒤 사용합니다.

### 9. Proposal·Unlock·MyPlan 경계

- Proposal은 라이브러리 장소를 가져오더라도 제출 시 ProposalSlot에 장소 스냅샷을 저장합니다.
- `KAKAO_DIRECT`는 PlaceLibrary를 만들지 않습니다. 초안 슬롯에 넣을 때 `placeToken`을 즉시 검증해 장소 스냅샷과 `closedDays`, `closedDaysSource`, `closedDaysCheckedAt`을 초안에 저장하며, 만료될 토큰 원문을 제출 시까지 보관하지 않습니다.
- `KAKAO_DIRECT`도 장소함 장소와 동일하게 운영 정보 미확인, 확인 후 30일 초과, 방문일과 정기 휴무 중복이면 `VIOLATION`으로 제출을 막습니다. 미확인 상태의 임시저장은 허용하며 슬롯 입력에서 `closedDays`와 `operatingInfoConfirmed`를 받습니다.
- Guest 제안서 조회는 잠긴 장소에 실제 장소명·카카오 ID·정확한 주소·정확한 좌표를 반환하지 않습니다. 잠긴 칸은 기존 Guest DTO 계약대로 Proposal이 생성한 0~100 범위 상대좌표 `mapPos {x, y}`만 반환하며 흐린 위도·경도를 새로 노출하지 않습니다.
- Unlock 이후 또는 공개 슬롯만 `getSlotPlaces`가 제공하는 정확한 장소 내용을 응답에 포함합니다.
- MyPlan은 카카오를 검색하거나 PlaceLibrary를 읽지 않고, 접근 가능한 ProposalSlot ID와 일정 순서만 저장합니다.
- PlaceLibrary 수정·보관 해제는 이미 제출된 Proposal과 저장된 MyPlan을 변경하지 않습니다.

## 결과

- 카카오 검색 결과 변조를 막으면서 별도 임시 검색 캐시를 운영하지 않습니다.
- 외부 장소 데이터, 플래너 내부 데이터, Guest 공개 데이터의 소유 경계가 분리됩니다.
- PlaceLibrary를 먼저 구현해도 Proposal·Unlock·MyPlan의 Entity나 Repository에 직접 의존하지 않습니다.
- 기존 `/api/places/search`와 `kakaoId` 단독 등록 계약이 바뀌므로 Planner 프론트의 API 함수·타입·Mock은 연결된 프론트 PR에서 함께 변경합니다.
