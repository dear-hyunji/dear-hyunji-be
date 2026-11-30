# 로그인 방식 [초안]

> 원본은 백엔드 레포 `docs/auth.md`. 프론트 레포의 같은 파일은 사본이에요.

## 결정 (제안)

**서버 세션 쿠키 + Spring Security OAuth2 Login.** JWT는 쓰지 않아요.

- 이유: 두 프론트가 같은 백엔드를 같은 도메인(`/api` 프록시)으로 불러요. 토큰을 브라우저 저장소에 둘 필요가 없고, 로그아웃·강제 만료가 세션 삭제 한 번으로 끝나요. 프론트 `http.ts`는 이미 `credentials: 'include'`로 쿠키를 보내요.
- 세션 저장소: 처음엔 서버 메모리(인스턴스 1대). 2대 이상이 되면 Spring Session JDBC(MySQL)로 바꿔요. Redis는 기획서 6장 조건 전까지 안 써요.

## 흐름

```
프론트 [구글로 계속하기]
  → GET /oauth2/authorization/{google|naver}?redirect=/requests/r1   (state 생성·세션 저장)
  → 제공자 로그인
  → GET /login/oauth2/code/{provider}?code=…&state=…                (state 검증, 실패 시 OAUTH_STATE_INVALID)
  → 계정 찾기: (provider, provider_id). 이메일로 합치지 않음
  → 세션 발급 → 302 프론트 redirect (허용 목록에 있는 경로만)
프론트 → GET /api/me 또는 /api/planner/me 로 상태 확인
```

- 로컬·테스트 프로필에서만 `POST /api/auth/{provider}/mock-login`을 열어요(시연·E2E용). 운영 프로필에서는 404.
- 로그아웃: `POST /api/auth/logout` → 세션 무효화, 쿠키 삭제.

## 쿠키

| 항목 | 값 |
|---|---|
| 이름 | `JSESSIONID` (기본) |
| 속성 | `HttpOnly`, `Secure`(운영), `SameSite=Lax`, `Path=/` |
| 만료 | 미사용 30분 [추정] |

## CSRF

세션 쿠키를 쓰므로 CSRF를 켜요. `CookieCsrfTokenRepository`로 `XSRF-TOKEN` 쿠키를 내려 주고, 프론트는 POST·PUT·PATCH·DELETE에 `X-XSRF-TOKEN` 헤더로 돌려보내요.
- **프론트 할 일:** `http.ts`에 헤더 추가 (목업 모드에서는 필요 없음). 아직 안 했어요.

## 권한

| 주소 | 필요한 것 |
|---|---|
| `GET /api/trip-requests`, `GET /api/regions`, `GET /api/charge-packages` | 없음 (둘러보기) |
| 그 밖의 `/api/**` | 로그인 |
| `/api/planner/me/**` | 로그인 + 현지 첫 진입 완료. 모든 쿼리에 `planner_id = 로그인 사용자` |
| `GET /api/proposals/{id}` | 의뢰서 주인 또는 제안서 작성자. 항상 가린 버전 |
| `GET /api/proposals/{id}/slots/{slotId}/content` | 원장에 그 칸의 열람 기록이 있을 때만 |

- 계정 하나로 두 사이트를 다 쓸 수 있어요. 유빈이 정보(`guest_profile`)와 현지 정보(`planner_profile`)는 따로 만들어요. 현지 첫 진입을 안 했으면 `/api/planner/me`가 `onboarded: false`를 돌려줘요.
- 무료 체험 이력은 `sha256(provider + ':' + provider_id + pepper)`로 남겨서 탈퇴 후에도 다시 못 받게 해요.
