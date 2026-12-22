<div align="center">

<img src="docs/images/logo.png" alt="현지에게" height="56">
&nbsp;&nbsp;&nbsp;
<img src="docs/images/logo-planner.png" alt="유빈이에게" height="56">

### 계획 짤 시간이 없다면, 현지에게 맡겨요

여행자가 의뢰서를 올리면 그 지역에 사는 현지인이 일정을 제안하고,<br>
여행자는 궁금한 칸부터 **도장**으로 열어 봅니다.

[![Java](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)](#기술-스택)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.2-6DB33F?logo=springboot&logoColor=white)](#기술-스택)
[![MySQL](https://img.shields.io/badge/MySQL-8.4-4479A1?logo=mysql&logoColor=white)](#기술-스택)
[![Flyway](https://img.shields.io/badge/Flyway-migration-CC0200?logo=flyway&logoColor=white)](#기술-스택)
[![Docker](https://img.shields.io/badge/Docker%20Compose-EC2-2496ED?logo=docker&logoColor=white)](#아키텍처)
[![Vue](https://img.shields.io/badge/Vue-3-4FC08D?logo=vuedotjs&logoColor=white)](https://github.com/dear-hyunji/dear-hyunji-fe)

**[현지에게 (여행자)](https://guest.13-209-127-233.sslip.io)** · **[유빈이에게 (현지)](https://planner.13-209-127-233.sslip.io)** · [프론트엔드 저장소](https://github.com/dear-hyunji/dear-hyunji-fe)

<sub>시연 서버는 OAuth 테스트 모드라 등록된 계정만 로그인할 수 있습니다.</sub>

<br>

<img src="docs/images/hero.png" alt="현지가 쓰는 제안서 작성 화면(PC)과 여행자가 보는 제안서 화면(모바일)" width="100%">

</div>

<br>

## 목차

- [서비스 소개](#서비스-소개)
- [화면](#화면)
- [거래 한 건의 흐름](#거래-한-건의-흐름)
- [기술적으로 집중한 것](#기술적으로-집중한-것)
- [트러블슈팅](#트러블슈팅)
- [아키텍처](#아키텍처)
- [기술 스택](#기술-스택)
- [구현 현황과 남은 일](#구현-현황과-남은-일)
- [문서](#문서)
- [팀](#팀)

<br>

## 서비스 소개

여행 일정을 짜는 데 시간이 많이 들고, 검색으로 찾은 맛집은 광고와 섞여 있습니다. **현지에게**는 그 지역에 실제로 사는 사람(현지)에게 일정을 맡기는 서비스입니다.

| | 현지에게 | 유빈이에게 |
|---|---|---|
| 쓰는 사람 | 여행자(유빈이) | 그 지역에 사는 현지(플래너) |
| 화면 | 모바일 우선 | PC 우선 |
| 하는 일 | 의뢰서 작성 → 받은 제안서 비교 → 궁금한 칸만 도장으로 열기 → 내 일정 만들기 → 후기 | 장소함에 단골 장소 모으기 → 같은 권역 의뢰서에 제안서 작성 → 열린 만큼 정산 |

- **블라인드 제안서**: 현지는 핵심 장소를 가려서 보낼 수 있습니다. 가린 칸의 장소는 서버가 아예 내려보내지 않습니다.
- **칸 단위 결제**: 한 칸만 열 수도 있고 전체를 열 수도 있습니다. 한 칸씩 연 도장만큼 전체 열기 값이 줄어, 따로 여는 쪽이 더 비싸지지 않습니다.
- **현지력**: 제안서를 열어 본 여행자만 후기를 쓸 수 있고, 그 점수가 현지의 신뢰도(0~100)가 됩니다.
- **AI는 보조만**
  - 여행자: 요청사항에서 애매한 표현을 되묻고(조건 정리), 열어 본 칸만 모아 동선 순서를 정리합니다. 이 내 일정 정리에는 안 연 가린 칸을 보내지 않습니다.
  - 현지: 제안서 제출 전 요청사항과 어긋날 수 있는 칸을 ‘확인 필요’로만 표시하고(제출은 막지 않음), 장소함에서 칸에 맞는 장소를 추천합니다.

<br>

## 화면

### 현지에게 · 여행자 (모바일)

<table>
  <tr>
    <td align="center" width="25%"><img src="docs/images/guest-home.png" alt="홈"></td>
    <td align="center" width="25%"><img src="docs/images/guest-write.png" alt="의뢰서 쓰기"></td>
    <td align="center" width="25%"><img src="docs/images/guest-detail.png" alt="내 의뢰서와 받은 제안서"></td>
    <td align="center" width="25%"><img src="docs/images/guest-proposal.png" alt="제안서 동선"></td>
  </tr>
  <tr>
    <td align="center"><b>홈</b><br><sub>우리 동네로 오는 의뢰서</sub></td>
    <td align="center"><b>의뢰서 쓰기</b><br><sub>애매한 표현은 AI가 되물어요</sub></td>
    <td align="center"><b>받은 제안서</b><br><sub>현지력·검증 결과로 비교</sub></td>
    <td align="center"><b>제안서</b><br><sub>날짜별 동선 개략도</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/guest-proposal-slots.png" alt="가린 칸"></td>
    <td align="center"><img src="docs/images/guest-unlock.png" alt="칸 하나 열기"></td>
    <td align="center"><img src="docs/images/guest-myplan.png" alt="내 일정 만들기"></td>
    <td align="center"><img src="docs/images/guest-wallet.png" alt="내 지갑"></td>
  </tr>
  <tr>
    <td align="center"><b>가린 칸</b><br><sub>장소 대신 힌트와 가격만</sub></td>
    <td align="center"><b>칸 하나 열기</b><br><sub>열면 전체 열기 값이 줄어요</sub></td>
    <td align="center"><b>내 일정 만들기</b><br><sub>열어 본 칸만 골라 AI가 순서 정리</sub></td>
    <td align="center"><b>내 지갑</b><br><sub>충전·보너스 도장과 거래 내역</sub></td>
  </tr>
</table>

### 유빈이에게 · 현지 (PC)

<table>
  <tr>
    <td colspan="2"><img src="docs/images/planner-write.png" alt="제안서 작성"></td>
  </tr>
  <tr>
    <td colspan="2" align="center"><b>제안서 작성</b> · 장소함에서 골라 일정을 짜고, 가릴 칸과 가격을 정합니다. 제출 전에 의뢰서 조건 위반을 검증합니다.</td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/planner-feed.png" alt="의뢰서 피드"></td>
    <td width="50%"><img src="docs/images/planner-settlement.png" alt="정산 내역"></td>
  </tr>
  <tr>
    <td align="center"><b>의뢰서 피드</b><br><sub>내 권역으로 오는 의뢰서</sub></td>
    <td align="center"><b>정산 내역</b><br><sub>열람 매출 − 수수료 = 받을 금액</sub></td>
  </tr>
</table>

<sub>캡처는 프론트의 목 데이터로 찍었습니다. 장소 이름은 예시입니다.</sub>

<br>

## 거래 한 건의 흐름

```mermaid
sequenceDiagram
    autonumber
    actor G as 여행자
    participant S as 서버
    actor P as 현지
    G->>S: 의뢰서 작성 (권역·날짜·조건)
    P->>S: 같은 권역 피드에서 의뢰서 확인
    P->>S: 제안서 제출 (가린 칸·가격, 조건 위반 검증)
    G->>S: 도장 충전 (Idempotency-Key)
    G->>S: 칸 하나 / 전체 열기
    Note over S: 지갑 행 잠금 → 잔액 확인 → 차감 → 원장 기록<br/>→ 정산 원천 기록 (한 트랜잭션)
    S-->>G: 가렸던 장소 공개
    Note over S: 매일 00:30 정산 배치
    S-->>P: 열람 매출 − 수수료 = 정산액
    G->>S: 여행이 끝나면 후기 → 현지력 반영
```

1도장은 100원입니다. 보너스 도장으로 연 금액도 현지 매출에 넣고(보너스는 플랫폼 부담), 수수료율은 열람한 순간의 요금제 값(일반 50%, 체험·프리미엄 0%)을 씁니다.

| 예: 일반 요금제 현지의 제안서를 10도장으로 전체 열기 | 값 | 기록되는 곳 |
|---|---|---|
| 여행자 잔액 | −10도장 | `wallet_ledger_entries` (`UNLOCK_ALL`) |
| 열람 매출 | 1,000원 | `settlement_entries` |
| 수수료 | 500원 | 〃 |
| 현지 정산액 | 500원 | `GET /api/planner/me/settlements` |

<br>

## 기술적으로 집중한 것

돈이 오가는 서비스라 **"한 번 낸 돈은 정확히 한 번만 반영된다"** 를 가장 먼저 지켰습니다.

### 1. 동시에 100번 열어도 차감은 한 번

- 열람은 `지갑 행 잠금(SELECT … FOR UPDATE) → 잔액 확인 → 차감 → 원장 기록`을 한 트랜잭션에서 처리합니다.
- 같은 칸 열람은 `UNIQUE(guest_profile_id, proposal_slot_id)`, 전체 열기는 `UNIQUE(guest_profile_id, proposal_id)`로 DB에서도 한 번 더 막습니다.
- 비관적 락·낙관적 락(CAS 재시도)·조건부 UPDATE 세 방식을 같은 조건(100건 동시 요청, 32 스레드)으로 비교했습니다.

| 잔액이 빠듯할 때 (50도장) | 비관적 락 | 낙관적 락 (CAS 재시도) | 조건부 UPDATE |
|---|---|---|---|
| 100건 처리 시간 (5회 중앙값) | 229ms | 429ms (재시도 436회) | 139ms |
| 이중 차감 | 0 | 0 | 0 |

<sub>개발 컨테이너에서 `LockStrategyComparisonMySqlTest`로 측정했습니다.</sub>

조건부 UPDATE가 가장 빨랐지만, 열람은 "보너스 도장 먼저 → 충전 도장" 순서로 나눠 빼고 같은 잠금 안에서 열람 가능 여부도 확인해야 합니다. 그래서 **운영 코드는 비관적 락을 유지**했습니다.

### 2. 잔액은 원장의 합

- 지갑 원장은 추가만 합니다(append-only). 취소는 행을 지우지 않고 반대 부호의 `REVERSAL` 행으로 남깁니다.
- 합성 데이터 생성기로 거래를 대량으로 만든 뒤 **모든 지갑에서 잔액 = 원장 합계**인지 테스트로 확인합니다.
- 정산 배치는 같은 날을 다시 돌려도 합계가 그대로입니다(`SettlementBatchFailureTest`).

### 3. 결제 응답이 사라져도 이중 결제 없음

- 금액은 클라이언트가 아니라 서버가 상품 id로 정합니다. 승인 금액이 상품 금액과 다르면 실패로 처리합니다.
- 같은 `Idempotency-Key`로 10번 보내도 결제 1건, 적립 1건입니다.
- PG 응답이 유실되면 실패로 단정하지 않고 `UNKNOWN`으로 둡니다. 같은 키로 다시 오면 재승인 대신 PG 조회로 확정합니다.
- 승인 직후 서버가 멈춰 `REQUESTED`로 남은 결제는 1분 뒤 복구 배치가 PG 조회로 확정합니다.

<sub>프로토타입은 외부 PG 대신 `FakePaymentGateway`를 씁니다. 실제 결제창, 환불, 웹훅은 검증 범위 밖입니다([pg-test-mode-check.md](docs/pg-test-mode-check.md)).</sub>

### 4. 가린 칸은 여행자에게 새지 않음

- 가린 칸의 장소 이름·좌표는 응답에서 빠지고 힌트만 내려갑니다. 화면에서 CSS로 가리는 방식이 아닙니다.
- 내 일정 AI 정리는 열람 여부를 먼저 확인하고(안 열었으면 403), **열어 본 칸만** LLM에 보냅니다. 테스트에서 LLM 입력을 가로채 안 연 칸의 이름·힌트가 하나도 없는지 확인합니다.
- LLM이 칸을 빠뜨리거나 실패하면 좌표 기준으로 가까운 곳부터(숙소는 마지막) 대신 정리해서 항상 결과를 돌려줍니다.

### 5. 외부 연동은 Port 뒤로

결제(PG), LLM, 카카오 장소 검색, 공공데이터 영업 확인은 모두 인터페이스(Port) 뒤에 있습니다. 테스트와 프로토타입은 가짜 구현을 쓰고, 실제 연동은 어댑터만 바꿉니다. 여행자 영역과 현지 영역도 서로의 Repository를 직접 부르지 않고 Port로만 주고받습니다.

<br>

## 트러블슈팅

<details>
<summary><b>여행자 사이트에서 다른 계정으로 로그인해 있으면 현지 첫 설정이 막힘</b></summary>
<br>

- **문제**: 배포 후 QA에서, 여행자 사이트에 A 계정이 로그인된 상태로 현지 사이트에 B 계정으로 들어가면 온보딩이 `409 SETUP_REQUIRED`로 멈췄습니다.
- **원인**: 두 사이트는 호스트가 달라 세션 쿠키가 따로입니다. 그런데 "기본 정보 첫 설정" 화면은 여행자 사이트에만 있어서, B 계정은 첫 설정을 할 곳이 없었습니다.
- **해결**: 쿠키 공유나 계정 전환 대신, 현지 온보딩 안에서 같은 `POST /api/me/setup`을 먼저 부르도록 했습니다. 두 사이트에 서로 다른 계정으로 로그인하는 것은 막지 않습니다.

</details>

<details>
<summary><b>DB에 직접 넣은 시각이 9시간 밀림</b></summary>
<br>

- **문제**: DATETIME을 직접 넣는 테스트가 JVM 시간대가 UTC인 환경(CI·컨테이너)에서만 실패했고, 시간대를 맞추지 않은 서버에서는 시각이 9시간 밀려 저장됐습니다.
- **원인**: `hibernate.jdbc.time_zone=Asia/Seoul`인데 JVM 시간대가 UTC면, JPA를 거친 값과 `JdbcTemplate`으로 넣은 값의 기준이 달라집니다.
- **해결**: 테스트에서 DATETIME을 직접 쓸 때는 저장 기준으로 바꾸는 헬퍼(`asStored`)를 거치게 했고, 배포 컨테이너는 `TZ=Asia/Seoul`로 띄웁니다.

</details>

<details>
<summary><b>조회가 계속 실패하는 결제 몇 건이 복구 배치를 막음</b></summary>
<br>

- **문제**: 복구 배치는 한 번에 100건씩 오래된 순서로 처리합니다. 그런데 PG 조회가 계속 실패하는 `UNKNOWN` 행이 맨 앞에 남아, 뒤의 결제가 복구되지 않았습니다.
- **해결**: 조회에 실패해도 `updated_at`을 갱신하고, `updated_at, id` 순서로 가져오도록 바꿔 실패한 행이 뒤로 돌게 했습니다.

</details>

<br>

## 아키텍처

```mermaid
flowchart LR
    subgraph Client
        G["현지에게<br/>guest.*"]
        P["유빈이에게<br/>planner.*"]
    end
    subgraph EC2["AWS EC2 · Docker Compose"]
        C["Caddy<br/>HTTPS · 정적 파일"]
        B["Spring Boot<br/>세션 + OAuth2 + CSRF"]
        M[("MySQL 8.4")]
    end
    G --> C
    P --> C
    C -- "/api, /oauth2, /login/oauth2" --> B
    B --> M
    B -. Port .-> PG["PaymentGateway<br/>(가짜 PG)"]
    B -. Port .-> L["LlmClient"]
    B -. Port .-> K["카카오 장소 검색"]
    B -. Port .-> D["공공데이터<br/>영업 상태"]
    B -. OAuth2 .-> O["Google · Naver"]
```

```text
src/main/java/com/dearhyunji/
├── common/    설정, 예외, 보안, 멱등성, 스케줄링, LLM
├── auth/      OAuth·세션 인증
├── member/    계정 공통 식별 정보
├── region/    지역 기준 정보
├── guest/     여행자: 프로필, 의뢰서, 제안 열람, 지갑, 결제, 후기, 내 일정
└── planner/   현지: 프로필, 피드, 장소함, 제안서, 구독, 정산, 영업 확인
```

- 인증은 JWT 없이 서버 세션 쿠키 + OAuth2(Google·Naver) + CSRF 토큰입니다.
- 마이그레이션은 Flyway, 테스트는 H2와 MySQL Testcontainers를 같이 씁니다. MySQL 전용 쿼리와 동시성 테스트는 MySQL에서 돌립니다.

<br>

## 기술 스택

| 분류 | 사용 |
|---|---|
| Backend | Java 21, Spring Boot 4.2, Spring Data JPA, Spring Security (OAuth2 Client), Flyway, springdoc-openapi |
| Database | MySQL 8.4, H2 (테스트) |
| Test | JUnit 5, Testcontainers (MySQL) |
| Frontend | Vue 3, Vite, TypeScript, Vue Router, axios |
| Infra | AWS EC2, Docker Compose, Caddy (자동 HTTPS) |
| External | Google·Naver OAuth, 카카오 로컬·지도, 공공데이터 사업자 상태, LLM (OpenAI 호환 API) |

<br>

## 구현 현황과 남은 일

| 영역 | 기능 | 상태 |
|---|---|---|
| 공통 | Google·Naver 로그인, CSRF, 지역 조회 | 완료 |
| 여행자 | 의뢰서 작성·수정·삭제·복사·마감, 자동 마감 배치, AI 조건 정리 | 완료 |
| 여행자 | 도장 충전(멱등 키, 승인 불명 복구), 지갑·원장 | 완료 |
| 여행자 | 받은 제안서(서버 마스킹), 칸 하나·전체 열기, 열어 본 제안서 | 완료 |
| 여행자 | 후기·현지력, 내 일정(AI 순서 정리) | 완료 |
| 현지 | 온보딩·체험·구독, 장소함(카카오 검색·영업 확인) | 완료 |
| 현지 | 제안서 작업본·검증·AI 추천·이동 추정·제출, 정산 배치·조회 | 완료 |
| 현지 | 같은 권역 의뢰서 피드(마감순·최신순, 제안한 의뢰서 숨기기, 마감 48시간 이내 표시) | 완료 |
| 개발 | 합성 데이터 생성기, 잠금 방식 비교 측정, EC2 배포 | 완료 |

**12/27 시연 기준**: 새 DB에서 여행자와 현지 두 계정이 화면으로 거래 한 건을 끝내고, 그 거래의 차감액·수수료·정산액이 일치하는 것을 처음 보는 사람이 재현할 수 있어야 합니다.

**시연 전 남은 일**

| 일 | 담당 | 완료 기준 |
|---|---|---|
| 두 계정으로 화면에서 거래 한 건 완주 | 조석래 | 위 기준을 새 DB와 배포 서버에서 확인 |
| 돈 흐름 표를 실제 거래 데이터로 채우기 | 조석래 | 같은 거래의 원장·정산 내역 숫자 일치 |
| 검증 한계 예시 두 개 준비 | 홍정현 | 정기 휴무와 겹쳐 제출이 막히는 예, 공공데이터 미매칭으로 확인 필요가 뜨는 예 |
| 인허가데이터 배포 서버 적재 | 홍정현 | 전국 파일 초기 적재 후 매일 04:10 동기화 확인 ([deploy/README.md](deploy/README.md) 8번) |
| develop → main, README 시연 계정·영상 | 조석래·홍정현 | 기본 브랜치에서 이 README대로 재현 가능 |

**MVP 밖으로 둔 것**: 외부 PG 결제창·환불, 정산금 실제 지급, 예산 초과 차단, 영업시간 기반 방문 시각 검증(장소함은 정기 휴무와 운영 정보 확인 여부만 저장), 후기 보상, 이상거래 탐지 고도화, DB 복제 구성.

<br>

## 문서

| 문서 | 내용 |
|---|---|
| [docs/](docs/README.md) | API·DTO·오류 코드·상태 전이·인증 계약 원본 |
| [docs/decisions/](docs/decisions) | 기술 결정 기록(ADR) |
| [docs/development.md](docs/development.md) | 로컬 실행, 합성 데이터, 테스트, 환경변수 |
| [deploy/README.md](deploy/README.md) | EC2 배포 |
| [CONTRIBUTING.md](CONTRIBUTING.md) | 브랜치·커밋·PR·리뷰 규칙 |

<br>

## 팀

SSAFY 파이널 프로젝트 (2026.11.30 ~ 12.27). 백엔드는 사이트 단위로 나눠 맡았고, 프론트엔드는 두 사이트 모두 조석래가 맡았습니다.

<table>
  <tr>
    <td align="center" width="50%">
      <a href="https://github.com/kjs2h"><img src="https://github.com/kjs2h.png" width="96" alt="조석래"><br><b>조석래</b></a><br>
      <sub>현지에게(여행자)</sub><br>
      <sub>인증·보안 기반, 의뢰서, 결제, 지갑·원장, 열람, 후기, 내 일정<br>프론트엔드 전체(여행자·현지)</sub>
    </td>
    <td align="center" width="50%">
      <a href="https://github.com/swjjeong"><img src="https://github.com/swjjeong.png" width="96" alt="홍정현"><br><b>홍정현</b></a><br>
      <sub>유빈이에게(현지)</sub><br>
      <sub>지역, 현지 프로필·구독, 현지 피드, 장소함·영업 확인, 제안서·검증·AI 추천, 정산<br>빌드·CI</sub>
    </td>
  </tr>
</table>
