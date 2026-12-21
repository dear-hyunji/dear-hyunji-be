# PG 테스트 모드 사전 확인

- 작성일: 2026-12-01
- 담당: 조석래 (Payment Aggregate Owner)
- 관련 기능: F-CRD-01 충전·결제 멱등성 (12/5~12/7), S-07 크레딧 충전
- 상태: 확인 결과 초안. PG 선택과 결제 API 계약 변경은 팀 합의가 필요합니다.

## 결론

1. **토스페이먼츠 테스트 키**를 1안으로 제안합니다. 개발자센터에 회원가입만 하면 사업자 등록·계약 없이 "개발자용 테스트상점" 테스트 키가 발급되고, 실제 출금 없이 결제 승인 API까지 호출할 수 있습니다.
2. 현재 계약 `POST /api/payments { packageId }` → 즉시 `CONFIRMED`는 실제 PG 흐름과 맞지 않습니다. 결제창 인증 후 서버가 승인하는 **2단계(주문 생성 → 승인)** 로 바꿔야 합니다. 아래 "계약 영향"을 확정한 뒤 F-CRD-01을 시작합니다.
3. 포트원 V2는 2안입니다. 여러 PG를 하나의 API로 감싸는 장점이 있지만, 이번 MVP는 PG 하나의 테스트 모드만 쓰므로 추상화 이점이 적습니다. 어차피 `PaymentGateway` 포트 뒤에 두므로 나중에 교체할 수 있습니다.

## 토스페이먼츠 테스트 모드 확인 항목

| 항목 | 확인 내용 | 근거 |
|---|---|---|
| 키 발급 | 회원가입만으로 테스트 클라이언트 키·시크릿 키 발급, 테스트 상점에는 테스트 키만 존재 | 토스페이먼츠 블로그 "개발 연동을 위한 API 키 확인하기" |
| 실결제 여부 | 테스트 키는 실제 결제가 일어나지 않고 개발자센터 "테스트 결제내역"에서 확인 | 같은 글 |
| 키 짝 | 클라이언트 키와 시크릿 키는 한 세트로 사용, 짝이 다르거나 테스트·라이브 키를 섞으면 `INVALID_API_KEY` | 같은 글 |
| 승인 기한 | 결제창 인증 후 successUrl로 돌아온 뒤 **10분 안에** 승인 API를 호출해야 하며 넘기면 만료 | 토스페이먼츠 샌드박스 안내 글 |
| 샌드박스 | 코드 없이 결제 흐름과 승인 응답을 확인할 수 있는 웹 샌드박스 제공 | 토스페이먼츠 블로그 "샌드박스 사용법" |
| 에러 재현 | 테스트 환경에서 HTTP 헤더로 승인 실패 응답을 재현 가능 | 토스페이먼츠 블로그 "HTTP 헤더로 에러 테스트하기" |

### 연동 전에 공식 문서로 다시 확인할 것

검색 결과만으로는 아래 세부 스펙을 확정하지 못했습니다. 구현 PR에서 공식 API 문서 기준으로 채웁니다.

- 승인 API 경로·본문(`paymentKey`, `orderId`, `amount`)과 인증 방식(시크릿 키 Basic 인증)
- 결제 단건 조회 API(paymentKey·orderId 기준)와 응답의 금액·상태 필드
- 승인 API의 멱등 키 헤더 지원 여부와 유효 기간
- 웹훅 이벤트 종류와 서명 검증 방법(MVP는 웹훅을 믿지 않고 서버 조회로 확정)
- `orderId` 허용 문자·길이

## 계약 영향 (합의 필요)

현재 `docs/states.md`의 `REQUESTED → CONFIRMED`("PG 서버 조회로 금액·상태 확인 후 원장 기록")는 그대로 유지할 수 있지만, 공개 API는 다음처럼 둘로 나뉘어야 합니다.

```text
1. POST /api/payments            { packageId } + Idempotency-Key
   → 201 { paymentId, orderId, amountWon, orderName }   # Payment REQUESTED, 금액은 서버가 상품에서 읽음
2. 프론트가 PG 결제창 호출 (clientKey, orderId, amountWon)
3. PG가 successUrl로 paymentKey, orderId, amount 전달
4. POST /api/payments/{paymentId}/confirm   { paymentKey } + Idempotency-Key
   → 서버가 저장된 금액으로 PG 승인 호출 → 승인 응답 금액·상태 대조
   → 같은 트랜잭션에서 Payment CONFIRMED + 원장 CHARGE(+BONUS)
   → 200 PaymentResult
```

- 금액은 클라이언트가 보낸 `amount`를 쓰지 않고 서버에 저장한 주문 금액만 사용합니다(기획서 위협 #8, #19).
- 승인 기한 10분을 넘긴 `REQUESTED`는 `FAILED`로 정리하는 배치 또는 조회 시 만료 처리가 필요합니다.
- 승인 호출 성공 후 DB 커밋 실패에 대비해 같은 `paymentKey`의 재승인 요청은 PG 조회로 복구합니다.
- 바뀌는 문서: `docs/api.md`, `docs/dto.md`, `docs/states.md`, `docs/errors.md`(`PAYMENT_EXPIRED` 후보), Guest 프론트 `src/api` 타입·Mock.
- Planner 구독 결제(F-SUB-02, 홍정현)도 같은 PG와 `PaymentGateway` 포트를 쓸지 함께 정합니다.

## 비밀값 관리

- 시크릿 키는 `PG_SECRET_KEY` 환경 변수로만 주입하고 코드·로그·PR에 남기지 않습니다.
- 클라이언트 키는 프론트 환경 변수로 둡니다. 테스트 키라도 저장소에 커밋하지 않습니다.

## 참고

- [개발 연동을 위한 API 키 확인하기](https://www.tosspayments.com/blog/articles/29831)
- [토스페이먼츠 샌드박스 사용법](https://www.tosspayments.com/blog/articles/54513)
- [HTTP 헤더로 에러 테스트하기](https://www.tosspayments.com/blog/articles/dev-7)
- [PortOne REST API V2](https://developers.portone.io/api/rest-v2/payment)
