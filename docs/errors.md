# 오류 코드 [초안]

> 원본은 백엔드 레포 `docs/errors.md`. 프론트 레포의 같은 파일은 사본이에요.

모든 오류 응답은 같은 모양이에요. 화면은 `code`로만 분기하고, `message`는 그대로 보여 줘요(사용자에게 보여도 되는 문장만 넣기).

```json
{ "code": "INSUFFICIENT_STAMPS", "message": "도장이 3개 모자라요" }
```

## 공통

| HTTP | code | 언제 |
|---|---|---|
| 400 | `BAD_REQUEST` | 형식이 틀린 요청(JSON 파싱 실패, 필수 값 없음) |
| 400 | `INVALID_CURSOR` | cursor 형식·버전·서명 오류 또는 다른 endpoint·사용자·sort·filter에서 재사용 |
| 401 | `LOGIN_REQUIRED` | 로그인 안 됨 / 세션 만료 |
| 403 | `FORBIDDEN` | 내 것이 아님 (남의 의뢰서·제안서·라이브러리) |
| 403 | `CSRF_INVALID` | CSRF 토큰 없음/틀림 [BE 추가] |
| 404 | `NOT_FOUND` | 대상 없음. 남의 것을 숨겨야 할 때도 404를 써요 |
| 405 | `METHOD_NOT_ALLOWED` | 주소는 맞지만 지원하지 않는 HTTP 메서드 [BE 추가] |
| 409 | `INVALID_TRANSITION` | 상태 전이 조건부 업데이트가 0행 |
| 429 | `TOO_MANY_REQUESTS` | 호출 횟수 제한 (되묻기 등) [BE 추가] |
| 500 | `INTERNAL_ERROR` | 그 밖의 서버 오류. 내부 내용은 message에 넣지 않아요 |

## 로그인·계정

| HTTP | code | 언제 |
|---|---|---|
| - | `OAUTH_STATE_INVALID` | OAuth state 검증 실패. JSON이 아니라 프론트 `/login?error=OAUTH_STATE_INVALID` redirect로 전달 [BE 추가] |
| - | `OAUTH_LOGIN_FAILED` | 그 밖의 소셜 로그인 실패(취소, 제공자 오류, 계정 ID 없음). `/login?error=OAUTH_LOGIN_FAILED` redirect [BE 추가] |
| 400 | `INVALID_NICKNAME` | 닉네임 2~12자, 한글·영문·숫자 |
| 400 | `REGION_REQUIRED` | 지역 미선택 |
| 400 | `REQUIRED_TERMS_NOT_AGREED` | 첫 정보 설정에서 만 14세 이상 확인·이용약관·개인정보 동의 중 하나라도 `true`가 아님 [BE 추가] |
| 400 | `REGION_INVALID` | 존재하지 않거나 비활성·상위 그룹 단계라 신규 선택할 수 없는 여행권역 |
| 404 | `REGION_NOT_FOUND` | 기존 데이터가 참조한 지역을 조회할 수 없음 |
| 429 | `REGION_CHANGE_TOO_SOON` | 지역은 30일에 한 번 |
| 409 | `SETUP_ALREADY_DONE` | 첫 정보 설정을 이미 마친 계정이 다시 설정 [BE 추가] |
| 409 | `PAYMENT_IN_PROGRESS` | 끝나지 않은 결제(`REQUESTED`·`UNKNOWN`)가 있는데 탈퇴 [BE 추가] |
| 409 | `PLANNER_PROFILE_EXISTS` | 현지 프로필이 있는 계정이 탈퇴(현지 쪽 정리는 아직 없음) [BE 추가] |
| 409 | `TRIAL_ALREADY_USED` | 무료 체험은 계정(해시)당 1회 |
| 409 | `ALREADY_PREMIUM` | 프리미엄 기간 중(자동 갱신 해지 `CANCELED` 포함)에 다시 프리미엄 시작. 해지 취소는 `PATCH autoRenew=true` [BE 추가] |
| 409 | `SUBSCRIPTION_NOT_IN_PROGRESS` | 진행 중인 체험·프리미엄 없이 자동 갱신 변경 [BE 추가] |
| 409 | `PREMIUM_PRODUCT_UNAVAILABLE` | 판매 중인 프리미엄 상품이 없음 [BE 추가] |
| 400 | `INVALID_SUBSCRIPTION_PLAN` | 프리미엄 시작 요청의 `plan`이 `PREMIUM`이 아님 [BE 추가] |
| 400 | `AUTO_RENEW_REQUIRED` | 자동 갱신 변경 요청에 `autoRenew` 누락 [BE 추가] |
| 409 | `SETUP_REQUIRED` | Guest 최초 설정이 필요한 기능을 설정 전에 요청 [BE 추가] |
| 404 | `PLANNER_PROFILE_NOT_FOUND` | 로그인 계정 또는 ID에 해당하는 플래너 프로필 없음 [BE 추가] |
| 409 | `PLANNER_ALREADY_ONBOARDED` | 이미 플래너 온보딩을 마친 계정이 다시 온보딩 [BE 추가] |

## 의뢰서

| HTTP | code | 언제 |
|---|---|---|
| 400 | `REGION_REQUIRED` | 권역 0개 또는 regionId 빈 값 |
| 400 | `TOO_MANY_REGIONS` | 권역 4개 이상 [BE 추가] |
| 400 | `DUPLICATE_REGION` | 같은 권역 두 번 [BE 추가] |
| 400 | `REGION_INVALID` | 존재하지 않거나 상위 그룹·비활성 권역, 숫자가 아닌 regionId |
| 400 | `INVALID_DATES` | 오는 날 < 가는 날 (권역별) |
| 400 | `OVERLAPPING_REGION_DATES` | 권역끼리 기간이 겹침. 앞 권역 마지막 날 = 뒤 권역 첫날(이동일)과 사이 빈 날은 허용 [BE 추가] |
| 400 | `PAST_DATE` | 첫 권역 시작일이 오늘보다 전. 오늘 출발·여행 중 새 의뢰는 허용 [BE 추가] |
| 400 | `TRIP_TOO_LONG` | 첫 권역 시작일부터 마지막 권역 종료일까지 7일(6박 7일) 초과. 작성·수정·새로 쓰기 같은 기준(`TripRequest.MAX_TRIP_DAYS`) [BE 추가] |
| 400 | `NO_PEOPLE` | 인원 0명 |
| 400 | `NO_PURPOSE` | 여행 목적 0개 |
| 400 | `INVALID_PURPOSE` | 목록에 없는 목적이거나 같은 목적 두 번 [BE 추가] |
| 400 | `INVALID_TRANSPORT` | 목록에 없는 이동수단 [BE 추가] |
| 400 | `ALL_TRANSPORTS_EXCLUDED` | 제외 이동수단이 8개 전부. 최소 1개는 남겨야 함. 작성·수정·새로 쓰기 같은 기준 [BE 추가] |
| 400 | `INVALID_BUDGET` | 인당 경비 없음, 0 미만, 10,000,000원 초과. 소수·int 범위 밖 값은 JSON 단계에서 400 `BAD_REQUEST` [BE 추가] |
| 400 | `NOTES_TOO_LONG` | 요청사항 1000자 초과 [BE 추가] |
| 400 | `INVALID_CLARIFICATION` | AI 되묻기 답이 비었거나 너무 김, 4개 이상 [BE 추가] |
| 409 | `REQUEST_CLOSED` | 마감됐거나 마감 시각이 지난 의뢰서를 수정·삭제 [BE 추가] |
| 409 | `REQUEST_LOCKED` | 제출된 제안을 1건 이상 받은 의뢰서를 수정·삭제. 마감 또는 이 의뢰서로 새로 쓰기만 가능 [BE 추가] |

## 도장·열람·결제 (돈)

| HTTP | code | 언제 |
|---|---|---|
| 400 | `IDEMPOTENCY_KEY_REQUIRED` | 열람·결제에 `Idempotency-Key` 없음, 공백, 100자 초과 |
| 409 | `IDEMPOTENCY_KEY_REUSED` | 같은 키에 다른 요청 내용 |
| 409 | `IDEMPOTENCY_IN_PROGRESS` | 같은 키 요청이 아직 처리 중. 잠시 후 같은 키로 다시 보내면 결과를 받음 [BE 추가] |
| 402 | `INSUFFICIENT_STAMPS` | 잔액 부족. message에 모자란 개수 |
| 409 | `ALREADY_UNLOCKED` | 이미 연 칸 / 이미 전부 엶 |
| 403 | `NOT_UNLOCKED` | 열람 기록 없는 칸의 내용 요청, 열람 안 한 제안서에 후기, 안 연 칸을 내 일정에 담거나 순서 맞추기에 보냄(이 의뢰서 칸이 아닌 ID 포함) |
| 400 | `INVALID_MY_PLAN` | 내 일정 저장·순서 맞추기에서 여행 기간 밖 날짜, 빈 목록(순서 맞추기), 같은 칸 두 번, 하루 20칸 초과, 숫자가 아닌 칸 ID [BE 추가] |
| 409 | `REQUEST_NOT_OPEN_FOR_UNLOCK` | 여행 완료 이후 열람 시도 [BE 추가] |
| 404 | `WALLET_NOT_FOUND` | 첫 정보 설정 전이라 지갑이 없음 [BE 추가] |
| 404 | `LEDGER_ENTRY_NOT_FOUND` | 정정 대상 원장 기록 없음 (내부 정정용) [BE 추가] |
| 409 | `NOT_REVERSIBLE` | 충전·보너스·다른 지갑 기록을 정정하려 함 (내부 정정용) [BE 추가] |
| 409 | `ALREADY_REVERSED` | 이미 역거래한 기록 (내부 정정용) [BE 추가] |
| 400 | `UNKNOWN_PACKAGE` | 없는 충전 상품 또는 판매 중지된 상품 |
| 402 | `PAYMENT_FAILED` | PG 승인 거절 또는 PG 금액 ≠ 상품 금액. 같은 키로 다시 보내도 402, 새 키로 다시 결제 [BE 추가] |
| 409 | `PAYMENT_RESULT_UNKNOWN` | PG 타임아웃·네트워크 오류로 승인 여부 불명. 새 키 말고 같은 키로 다시 보내면 PG 조회로 확정 [BE 추가] |

## 후기

| HTTP | code | 언제 |
|---|---|---|
| 400 | `INVALID_SCORE` | 점수 0~100, 5점 단위 |
| 400 | `REVIEW_TEXT_TOO_LONG` | 후기 글 200자 초과 [BE 추가] |
| 409 | `ALREADY_REVIEWED` | 같은 제안서에 두 번 |
| 409 | `REVIEW_NOT_OPEN` | 여행이 끝나기 전(종료일 당일 포함). 메시지에 쓸 수 있는 날짜("M월 d일부터 후기를 쓸 수 있어요.") [BE 추가] |
| 409 | `REVIEW_CLOSED` | 의뢰서 `ENDED` 이후(종료일 + 14일 지남) [BE 추가] |

## 현지: 라이브러리·제안서·구독

| HTTP | code | 언제 |
|---|---|---|
| 400 | `MAP_PLACE_REQUIRED` | 지도 검색 결과나 장소함 장소를 선택하지 않아 `placeToken`과 장소함 `placeId`가 모두 없음 |
| 400 | `INVALID_PLACE_TOKEN` | 전달된 장소 선택 토큰의 형식·서명·내용이 잘못됨 |
| 400 | `PLACE_TOKEN_EXPIRED` | 장소 선택 토큰의 10분 유효기간 만료 |
| 400 | `INVALID_CLOSED_DAYS` | 정기 휴무 요일 형식 오류 또는 운영 정보 미확인 상태에서 휴무 요일 전달 |
| 400 | `MEMO_TOO_LONG` | 장소 메모 1000자 초과 |
| 404 | `LIBRARY_PLACE_NOT_FOUND` | 현재 플래너가 보유한 활성 장소가 아님 |
| 422 | `PLACE_CLOSED` | 공공데이터에서 이미 폐업한 장소로 확인됨 |
| 422 | `UNSUPPORTED_PLACE_CATEGORY` | 서비스 카테고리로 분류할 수 없는 카카오 장소 |
| 409 | `LIBRARY_FULL` | 신규 등록 또는 archived 장소 복원 시 활성 라이브러리 300곳 초과 |
| 409 | `DUPLICATE_PLACE` | 같은 카카오 장소 중복 등록 [BE 추가] |
| 409 | `PLACE_UPDATE_CONFLICT` | 요청한 `version`이 현재 장소 버전과 다르거나(다른 탭·기기에서 먼저 수정·보관 해제) 같은 장소를 동시에 수정해 버전 충돌 |
| 502 | `KAKAO_PLACE_API_ERROR` | 카카오 장소 API 비정상 응답 |
| 503 | `KAKAO_PLACE_API_UNAVAILABLE` | 카카오 장소 API 사용 불가 |
| 504 | `KAKAO_PLACE_API_TIMEOUT` | 카카오 장소 API 응답 시간 초과 |
| 400 | `INVALID_PROPOSAL_DRAFT` | 제안서 작업본 형식 오류(Day 수·날짜가 의뢰서와 다름, 하루 12곳 초과, 시각 `HH:mm` 아님, 끼니·가격·글자 수 범위 밖, 칸 ID 중복, 주소와 본문의 의뢰서 다름). message는 문제 내용 [BE 추가] |
| 422 | `VALIDATION_FAILED` | 제출·다시 제출 시 코드 검증 위반 또는 미해결 AI 요청사항 충돌 있음. message는 첫 번째 문제. AI 확인 실패만으로는 거절하지 않지만, 이전에 발견한 충돌은 실패·한도 초과·캐시 누락 시에도 해결 확인 전까지 차단 |
| 409 | `PROPOSAL_LOCKED` | 열람된 제안서 수정 |
| 409 | `REQUEST_CLOSED` | 마감됐거나 마감 시각이 지난 의뢰서에 제안서 작성·임시저장·제출 [BE 추가] |
| 403 | `SELF_PROPOSAL` | 플래너가 같은 계정으로 쓴 자기 의뢰서에 제안 [BE 추가] |
| 409 | `ALREADY_PROPOSED` | 같은 플래너가 다른 탭에서 같은 의뢰서 권역 줄에 제안서를 먼저 만듦. 새로고침 후 이어서 작성 [BE 추가] |

`[BE 추가]` 표시는 프론트 목업에는 아직 없는 코드예요. 화면은 모르는 코드가 오면 message만 보여 주므로 지금 그대로도 깨지지 않아요.
