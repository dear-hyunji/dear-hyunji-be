# 백엔드 문서 안내

이 디렉터리의 문서가 백엔드 계약 원본입니다. 초기 세팅 시 프론트 저장소의 사본을 그대로 가져왔으며, 이후 계약 변경은 백엔드 문서를 먼저 갱신하고 Guest·Planner 프론트의 `src/api`와 문서 사본을 같은 PR 또는 연결된 PR에서 동기화합니다.

| 문서 | 역할 |
|---|---|
| `backend-ai-project-context.md` | 서비스와 권장 패키지 구조 |
| `backend-ai-development-rules.md` | 개발·보안·DB·테스트 규칙 |
| `api.md` | 프론트 기준 REST API 목록 |
| `dto.md` | 요청·응답 계약 |
| `errors.md` | 오류 응답과 코드 |
| `states.md` | 상태값과 전이 |
| `auth.md` | 세션·OAuth2·CSRF·권한 |
| `open-questions.md` | 구현 전에 합의할 충돌·미정 정책 |
| `decisions/` | 기술 결정 기록(ADR) |

문서에 `[추정]`, `미정`, 충돌로 표시된 항목은 코드나 스키마로 먼저 확정하지 않습니다.
