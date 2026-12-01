# 미결정 사항

2026-12-01 기준으로 초기 세팅에서 발견한 MVP 차단 정책은 모두 확정했습니다. Region 구현 준비 과정에서 공개 계약 변경 제안 1건이 추가되었습니다.

- 역할·도메인 소유권과 작업 범위: `decisions/0002-team-ownership-and-work-scope.md`
- 공통 인프라 Owner와 초기 정책 10건: `decisions/0003-common-infrastructure-and-foundational-policies.md`

## 현재 활성 미결정

### Region 선택 계약을 ID 기반으로 변경할지

- 현재 상태: `feature/region`에 권장안을 구현했으며 `develop` 병합 전 Consumer 확인이 필요합니다.
- 제안: `GET /api/regions`를 `Record<string, string[]>`에서 ID·code를 포함한 2단계 트리로 바꾸고, 지역 쓰기 요청은 `{ regionId }`를 사용합니다.
- 대안: 기존 이름 기반 계약을 유지하고 백엔드가 `{ sido, sigungu }`를 매번 해석합니다.
- 권장안: ID 기반 계약. 이름 변경·동명 지역·오탈자와 FK 불일치를 피할 수 있습니다.
- 영향: Region Owner 홍정현, GuestProfile·TripRequest Consumer 및 Guest 사이트/API Owner 조석래, PlannerProfile·Planner 사이트/API Owner 홍정현
- 변경 범위: `api.md`, `dto.md`, `errors.md`, 내부 Port 표, Region Flyway, 두 프론트의 API 타입과 지역 선택 컴포넌트
- 결정 기한: Region 구현 시작 전
- 상세 설계: `design/region-domain-and-api-design.md`

PREMIUM 9,900원은 확정된 **MVP 시연용 seed 값**입니다. 실제 PG 결제 가격은 MVP 범위에 포함하지 않으며, 실결제 연동 PR 전에 팀 승인과 새 ADR이 필요합니다.

## 새 쟁점 기록 방법

새로운 미결정 사항이 생기면 다음 내용을 기록하고 관련 기능 구현을 멈춥니다.

- 결정 항목과 선택지
- 영향을 받는 Aggregate Owner, 사이트/API Owner, Consumer
- API·DTO·상태·오류·Flyway·프론트 영향
- 결정 기한과 담당자
- 확정 후 갱신할 계약 문서와 ADR

## 초기 인프라 재검토

초기 로컬 DB는 MySQL 8.4 LTS입니다. 첫 운영 마이그레이션 전 DB 선택을 바꾸려면 ADR-0001, Compose, 프로필, 의존성을 함께 수정하고 두 팀원의 승인을 받습니다.
