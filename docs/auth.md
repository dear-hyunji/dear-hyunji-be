# 로그인·세션·CSRF 방식

> 원본은 백엔드 레포 `docs/auth.md`입니다. 프론트 레포의 같은 파일은 사본이며 변경 시 두 프론트의 HTTP 래퍼와 함께 동기화합니다.

## 인증 결정

서버 세션 쿠키와 Spring Security OAuth2 Login을 사용하며 JWT는 사용하지 않습니다.

- 두 프론트는 같은 백엔드를 호출하고 `credentials: 'include'`로 쿠키를 전송합니다.
- 세션 저장소는 초기 단일 인스턴스의 서버 메모리입니다. 인스턴스가 2대 이상이면 Spring Session JDBC(MySQL)로 전환합니다.
- 계정은 이메일이 아니라 `(provider, provider_id)`로 식별합니다.

## OAuth2 흐름

```text
프론트 [로그인]
  → GET http://localhost:8080/oauth2/authorization/{google|naver}?redirect={허용된 프론트 경로}
  → 제공자 로그인
  → GET http://localhost:8080/login/oauth2/code/{provider}?code=…&state=…
  → state 검증 및 (provider, provider_id) 계정 조회
  → 세션 발급
  → 302 http://localhost:{5173|5174}/{허용된 경로}
```

- 로컬 OAuth provider의 canonical callback은 `http://localhost:8080/login/oauth2/code/{provider}`입니다.
- 성공 후 목적지는 세션/state에 저장하고 Guest `5173`, Planner `5174`의 서버 허용 목록에 있는 경로로만 이동합니다.
- 운영 callback과 프론트 origin은 환경 설정으로 분리하고 동일한 allowlist 검증을 적용합니다.
- `redirect`는 절대 URL이어야 하며 scheme·host·port가 `app.auth.allowed-redirect-origins`(`AUTH_ALLOWED_REDIRECT_ORIGINS`)와 같을 때만 그대로 씁니다. userinfo·fragment가 있거나 허용 목록 밖이면 첫 번째 origin의 `/`로 이동합니다.
- 로그인 실패는 같은 origin의 `/login?error={code}`로 이동합니다. state가 없거나 맞지 않으면 `OAUTH_STATE_INVALID`, 그 밖의 실패는 `OAUTH_LOGIN_FAILED`입니다.
- 제공자 계정 ID는 Google `sub`, Naver `response.id`만 사용하고 이메일·이름·프로필 사진은 저장하지 않습니다.
- 로그인 사용자 권한은 `ROLE_USER` 하나입니다. Guest·Planner 구분은 권한이 아니라 각 프로필 존재 여부로 판단하며 관리자 권한은 MVP에 없습니다.
- 로컬·테스트 프로필에서만 `POST /api/auth/{provider}/mock-login`을 열고 운영에서는 404로 처리합니다. `?user=`로 테스트 사용자를 나눌 수 있으며 기본값은 `mock-user`입니다. CSRF 헤더가 필요합니다. 응답은 `204 No Content`이며 프로필을 반환하지 않습니다. 실제 OAuth 로그인처럼 CSRF 토큰을 비우므로, 프론트는 로그인 직후 `GET /api/csrf`를 다시 호출한 뒤 Guest는 `GET /api/me`, Planner는 `GET /api/planner/me`로 프로필을 조회합니다.
- 로그아웃은 `POST /api/auth/logout`으로 세션과 쿠키를 무효화합니다.

## 쿠키와 세션

| 항목 | 값 |
|---|---|
| 세션 쿠키 | `JSESSIONID` |
| 세션 쿠키 속성 | `HttpOnly`, `Secure`(운영), `SameSite=Lax`, `Path=/` |
| 미사용 만료 | 기본 30분, `SESSION_TIMEOUT`으로 환경별 조정 |

정상 요청 활동이 있으면 세션의 미사용 만료 시간이 갱신됩니다.

## CSRF

세션 쿠키를 사용하므로 CSRF를 활성화합니다.

1. `GET /api/csrf`는 인증·온보딩 없이 호출할 수 있습니다.
2. 서버는 CSRF token을 강제로 생성하고 `CookieCsrfTokenRepository`로 `XSRF-TOKEN` 쿠키를 발급합니다.
3. `XSRF-TOKEN`은 프론트가 읽어야 하므로 `HttpOnly=false`입니다. 세션 쿠키 `JSESSIONID`는 계속 `HttpOnly=true`입니다.
4. 두 프론트는 `credentials: 'include'`를 유지하고 POST·PUT·PATCH·DELETE 요청에 `X-XSRF-TOKEN` 헤더를 보냅니다.
5. 로그인과 로그아웃으로 세션이 바뀐 뒤에는 `GET /api/csrf`를 다시 호출합니다.

`GET /api/csrf`의 응답은 `204 No Content`이며 token은 쿠키로 전달합니다. 서버는 Spring Security의 SPA CSRF 처리(`csrf.spa()`)를 사용하므로 프론트는 쿠키 값을 그대로 `X-XSRF-TOKEN` 헤더에 넣으면 됩니다.

## CORS

- 로컬에서는 Guest `http://localhost:5173`, Planner `http://localhost:5174`만 허용합니다.
- 운영 허용 Origin은 `CORS_ALLOWED_ORIGINS` 환경 변수에 쉼표로 구분하여 주입하며 코드에 운영 주소를 고정하지 않습니다.
- 쿠키 세션을 사용하므로 credentials를 허용하고 wildcard Origin은 사용하지 않습니다.
- 허용 메서드는 `GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `OPTIONS`입니다.
- 허용 요청 헤더는 `Content-Type`, `X-XSRF-TOKEN`, `Idempotency-Key`입니다.

## 보안 실패 응답

Security 필터에서 막힌 요청도 공통 `ErrorResponse` JSON(`{code, message}`)으로 응답하며 로그인 페이지로 리다이렉트하지 않습니다.

| 상황 | 상태 | `code` |
|---|---|---|
| 로그인 안 됨·세션 만료 | 401 | `LOGIN_REQUIRED` |
| CSRF token 없음·불일치 | 403 | `CSRF_INVALID` |
| 그 밖의 권한 없음 | 403 | `FORBIDDEN` |

`/api/**`가 아닌 경로는 `/error`, OAuth 경로를 제외하고 모두 거부합니다. Spring 기본 로그인 페이지(`/login`)는 제공하지 않습니다. 예외 두 경로를 제외한 `/api/planner/**`는 Planner 온보딩 완료를 요구합니다.

## 권한

| 주소 | 필요한 것 |
|---|---|
| `GET /api/csrf`, `GET /api/me`, `GET /api/trip-requests`, `GET /api/regions`, `GET /api/charge-packages` | 없음 |
| `/oauth2/authorization/{provider}`, `/login/oauth2/code/{provider}`, `POST /api/auth/{provider}/mock-login`(local·test) | 없음 |
| `GET /api/planner/me`, `POST /api/planner/me/onboarding` | 로그인 |
| 그 밖의 `/api/planner/**` | 로그인 + Planner 온보딩 완료 |
| 그 밖의 `/api/**` | 로그인 |
| `GET /api/proposals/{id}` | 의뢰서 주인(작성자는 `/api/planner/me/proposals`로 봄). 열람 기록이 없는 가린 칸은 서버가 가림 |
| `GET /api/proposals/{id}/slots/{slotId}/content` | 원장에 해당 칸의 열람 기록 존재(구현 보류) |

- 비로그인 `GET /api/me`는 401이 아니라 `200 { loggedIn: false, … }`를 반환합니다(Guest는 로그인 없이 둘러보기 가능).
- 미온보딩 Planner의 `GET /api/planner/me`는 `onboarded: false`를 반환합니다.
- Planner 온보딩은 같은 Account의 Guest 최초 설정을 먼저 요구하며, 닉네임은 GuestProfile에서 조회합니다.
- 모든 Planner 소유 데이터 쿼리에 `planner_id = 로그인 사용자` 조건을 포함합니다.
- 계정 하나가 GuestProfile과 PlannerProfile을 각각 가질 수 있으며 두 프로필을 합치지 않습니다.
- 무료 체험 이력은 `sha256(provider + ':' + provider_id + pepper)`로 보관하여 탈퇴 후 재사용을 막습니다.
- MVP에서는 Account당 OAuthIdentity 하나를 전제로 가장 먼저 연결된 identity로 체험 키를 만듭니다. 계정 연동으로 여러 provider를 지원할 때는 연결된 모든 identity의 해시를 조회하고, 하나라도 체험 이력이 있으면 재사용을 거절하도록 확장해야 합니다.
