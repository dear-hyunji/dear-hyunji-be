## 작업 정보

- 관련 화면·기능 ID:
- 우선순위: MUST / SHOULD / LATER
- 사이트/API Owner:
- Aggregate Owner/Provider:
- Consumer 및 내부 Port:
- 대상 브랜치:
  - [ ] `develop` (일반 작업)
  - [ ] `main` (배포용 `develop → main`만)

## 역할 영역

- [ ] 현지에게(Guest) — 조석래
- [ ] 유빈이에게(Planner) — 홍정현
- [ ] 공통/인프라 — 상대 팀원 사전 공유 완료

## 변경 내용

<!-- 무엇을 왜 변경했는지 작성해 주세요. -->

## 영향 범위

- API/DTO:
- DB/Flyway:
- 인증/권한:
- 상태 전이/동시성:
- 내부 Service/Port:
- 프론트 계약:
- 연결된 프론트 PR:

## 검증

- [ ] `./gradlew check` 통과
- [ ] 정상·실패·경계·인증·소유권 테스트 검토
- [ ] 교차 도메인 접점 계약 테스트 추가 또는 영향 없음 확인
- [ ] 관련 `docs`와 프론트 타입 동기화
- [ ] DB 변경 시 새 Flyway 파일과 제약·인덱스·보정 방법 설명
- [ ] 비밀값·개인정보·IDE 파일 미포함
- [ ] WBS 상태·PR 링크·남은 가정 갱신

## 병합 전

- [ ] 상대 팀원 1명 승인
- [ ] `Backend CI / check` 통과
- [ ] Squash merge 사용
