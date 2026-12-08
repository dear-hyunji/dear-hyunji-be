# 미결정 사항

2026-12-01 기준으로 초기 세팅과 Region 구현 준비 과정에서 발견한 MVP 차단 정책은 모두 확정했습니다.

- 역할·도메인 소유권과 작업 범위: `decisions/0002-team-ownership-and-work-scope.md`
- 공통 인프라 Owner와 초기 정책 10건: `decisions/0003-common-infrastructure-and-foundational-policies.md`

## 현재 활성 미결정

### PlaceLibrary 영업 확인 공공데이터 공급자와 매칭 기준

- 결정 항목: 식당·카페뿐 아니라 숙소·볼거리·즐길거리·쇼핑까지 정상 영업·폐업을 판별할 공공데이터 공급자와 카카오 장소 매칭 기준
- 확정된 경계: 유효한 카카오 장소는 공공데이터 미매칭·장애여도 `KAKAO_ONLY`로 PlaceLibrary에 등록. 정상 사업장 매칭은 `PUBLIC_DATA_VERIFIED`, 명시적 폐업은 신규 등록 시 422 `PLACE_CLOSED`, 기존 장소의 폐업 의심은 `SUSPECT_CLOSED`, 명확한 폐업은 `CLOSED`
- 선택 시 확인할 것: 지원 업종 범위, 갱신 주기, 사업장 식별자, 도로명·지번 주소와 상호명 정규화, 복수 후보 처리, 호출 쿼터·이용 조건
- Owner / Reviewer: 홍정현 / 조석래
- 영향: `BusinessStatusVerifier` 구현체, 운영 환경변수, 외부 장애 테스트, 폐업 재검증 배치
- 제안: `decisions/0006-public-business-status-source-and-matching.md` (2026-12-08, 행정안전부 지방행정 인허가데이터 로컬 적재 + 상호·도로명 주소·거리 매칭). Reviewer 승인 시 이 항목을 닫고 ADR 상태를 확정으로 바꿈
- 상태: 공급자와 매칭 기준 확정 전에는 공공데이터 보강·폐업 재검증 구현만 시작하지 않음. 카카오 검색·`KAKAO_ONLY` PlaceLibrary와 플래너 운영 정보 확인 흐름은 진행 가능. 휴무일은 카카오맵을 크롤링하지 않고 `place_url`을 확인 링크로 제공하며, TourAPI·Google Places 연동은 첫 구현 범위에서 제외. PlaceLibrary 계약은 `decisions/0005-place-library-storage-and-boundaries.md`를 따름

Region은 공식 시·군·구가 아닌 서비스 여행권역과 ID 기반 선택 계약을 사용하며 `decisions/0004-service-travel-region-policy.md`에 확정했습니다.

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
