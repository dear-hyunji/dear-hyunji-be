# Region 도메인과 조회 계약 설계안

- 상태: 기능 브랜치 구현 완료, Consumer 확인 대기
- 날짜: 2026-12-01
- Owner: 홍정현 / Region
- Consumer: 조석래 / GuestProfile·TripRequest, 홍정현 / PlannerProfile

## 배경

Guest 거주 지역, TripRequest 여행 지역, Planner 활동 지역은 같은 지역 기준정보를 사용합니다. 현재 공개 계약은 `GET /api/regions`가 `Record<string, string[]>`를 반환하고 쓰기 요청은 `{ sido, sigungu }` 이름을 받지만, 내부 계약은 `getRegion(regionId)`를 전제로 합니다. 이름을 식별자로 사용하면 행정구역 명칭 변경, 동명 지역, 오탈자 때문에 FK와 검증 기준이 흔들릴 수 있으므로 구현 전에 저장·조회 기준을 맞춥니다.

이 문서는 설계 제안입니다. Region Owner의 기능 브랜치에서는 이 권장안을 기준으로 구현하되, 공개 DTO 변경은 영향받는 Consumer 확인을 받고 `develop`에 병합합니다.

## 소유권과 패키지

- Region Aggregate Owner인 홍정현이 Entity, Repository, 도메인 Flyway, 조회 Service와 내부 Port를 소유합니다.
- `GET /api/regions`는 특정 사이트가 아닌 Guest·Planner 공용 기준정보 API이므로 Region Owner가 `RegionController`와 공개 조회 DTO를 소유합니다.
- GuestProfile·TripRequest·PlannerProfile은 Region Entity나 Repository를 직접 참조하지 않고 Region이 제공하는 Port를 사용합니다.
- 예상 패키지는 다음과 같습니다.

```text
region/
├── controller/RegionController.java
├── dto/RegionGroupResponse.java, RegionOptionResponse.java
├── service/RegionQueryService.java
├── service/port/RegionReader.java, RegionSnapshot.java
├── domain/Region.java, RegionType.java
└── repository/RegionRepository.java
```

## Entity 설계

`Region`은 화면 문자열이 아니라 안정적인 지역 식별자와 계층을 관리하는 기준정보 Aggregate입니다.

| 필드 | 타입/제약 | 용도 |
|---|---|---|
| `id` | `BIGINT`, PK, 자동 증가 | 내부 FK. 공개 JSON에서는 문자열로 변환 |
| `code` | `VARCHAR(20)`, NOT NULL, UNIQUE | 외부 행정구역 기준과 연결하는 안정 코드 |
| `type` | 문자열 Enum `SIDO`, `SIGUNGU` | 지역 계층 구분 |
| `name` | `VARCHAR(100)`, NOT NULL | 현재 표시 이름 |
| `parent_id` | 자기 참조 FK, nullable | `SIGUNGU`의 상위 `SIDO` |
| `active` | boolean, NOT NULL | 신규 선택 가능 여부 |
| `display_order` | integer, NOT NULL | 두 프론트에서 동일한 노출 순서 보장 |
| `created_at`, `updated_at` | `DATETIME(6)`, NOT NULL | 공통 변경 이력 기준 |

불변식은 다음과 같습니다.

- `SIDO`는 `parent_id`가 없고 `SIGUNGU`는 반드시 상위 Region을 가집니다.
- `SIGUNGU`의 상위 Region은 `SIDO`여야 합니다. 자기 행의 CHECK만으로 상위 행의 타입을 검증할 수 없으므로 생성 Service와 계약 테스트에서도 검증합니다.
- `code`는 전역에서 유일하고, 같은 상위 지역 아래의 `name`은 유일합니다.
- 참조 중인 지역은 삭제하거나 코드를 재사용하지 않고 `active=false`로 전환합니다. 비활성 지역은 기존 데이터 표시에 사용할 수 있지만 신규 선택에는 사용할 수 없습니다.
- JPA 연관은 `parent` 단방향 `LAZY`를 기본으로 하고 자식 컬렉션은 Entity에 두지 않습니다. 목록은 조회 projection으로 평탄하게 읽어 Service에서 묶어 N+1을 피합니다.
- 현재 제품의 `SIGUNGU`는 시·군·구 선택 단계를 뜻하는 논리 이름입니다. 행정 체계상 예외가 있어도 프론트 계약의 2단계 선택 구조는 유지합니다.

GuestProfile, TripRequest, PlannerProfile은 선택한 하위 Region의 `region_id`를 FK로 저장하는 것을 원칙으로 합니다. 화면 표시용 `sido`, `sigungu` 이름은 Region 조회 결과로 만들며 식별자나 정합성 기준으로 사용하지 않습니다.

## Flyway 설계

Region 최초 도입 PR에는 같은 스키마 목적의 마이그레이션 두 개를 순서대로 추가합니다.

1. `VyyyyMMddHHmmss__create_regions.sql`: `regions` 테이블, 자기 참조 FK, UNIQUE, CHECK, 조회 인덱스를 생성합니다.
2. 그보다 뒤 버전의 `VyyyyMMddHHmmss__seed_regions.sql`: 시·도와 시·군·구 기준 데이터를 넣습니다.

실제 타임스탬프는 구현 시점에 정하며 미리 예약하지 않습니다. seed는 공식 행정구역 코드 자료를 사용하고 SQL 상단에 출처와 기준일을 기록합니다. 데이터 변경도 기존 migration 수정 대신 새 migration으로 반영합니다.

DB 제약과 인덱스 기준은 다음과 같습니다.

- `UNIQUE (code)`
- `UNIQUE (parent_id, name)`
- `CHECK (type IN ('SIDO', 'SIGUNGU'))`
- `CHECK ((type = 'SIDO' AND parent_id IS NULL) OR (type = 'SIGUNGU' AND parent_id IS NOT NULL))`
- `INDEX (type, active, display_order, code)`
- `INDEX (parent_id, active, display_order, code)`

Hibernate는 기존대로 모든 프로필에서 `ddl-auto=validate`, `generate-ddl=false`를 유지합니다. MySQL 8.4의 자기 참조 FK와 CHECK 동작은 MySQL 통합 테스트 또는 로컬 Compose DB로 확인합니다.

## 공개 API 설계

### 조회

```http
GET /api/regions
```

- 로그인 전 최초 설정 화면에서도 필요하므로 인증 없이 읽을 수 있는 공개 GET으로 둡니다.
- 활성 지역만 반환하며 페이지네이션은 사용하지 않습니다. 국내 지역 기준정보는 크기가 제한적이고 한 번에 2단계 선택지를 구성해야 하기 때문입니다.
- 정렬은 `displayOrder`, `code` 순으로 고정합니다.
- 결과가 없으면 `200 []`를 반환합니다.

권장 응답은 이름 배열 대신 선택에 사용할 하위 Region ID를 포함하는 트리입니다.

```json
[
  {
    "id": "1",
    "code": "11",
    "name": "서울특별시",
    "sigungu": [
      {
        "id": "2",
        "code": "11680",
        "name": "강남구"
      }
    ]
  }
]
```

```text
RegionGroupResponse(id, code, name, sigungu: List<RegionOptionResponse>)
RegionOptionResponse(id, code, name)
```

공개 JSON의 모든 ID는 기존 규칙대로 문자열입니다. 기존 표시 응답의 `Region { sido, sigungu }`는 그대로 사용할 수 있지만, 지역을 변경하거나 생성하는 요청은 이름 객체 대신 `{ regionId: string }`를 보내는 방식을 권장합니다. 이에 따라 `api.md`, `dto.md`, 두 프론트의 API 타입과 지역 선택 컴포넌트를 연결된 PR에서 함께 갱신해야 합니다.

## 내부 Port 설계

내부 Consumer에는 Entity 대신 Region 소유의 불변 snapshot을 반환합니다.

```java
public interface RegionReader {
    RegionSnapshot getRegion(long regionId);
    RegionSnapshot getSelectableRegion(long regionId);
}

public record RegionSnapshot(
        long id,
        String code,
        String name,
        RegionType type,
        Long parentId,
        String parentCode,
        String parentName,
        boolean active
) {}
```

- `getRegion(regionId)`는 비활성 지역을 포함해 기존 데이터 표시와 조회에 사용합니다. 존재하지 않으면 Region의 not-found 예외를 발생시킵니다.
- `getSelectableRegion(regionId)`는 신규 등록·변경에 사용하며 `active=true`, `type=SIGUNGU`, 유효한 상위 `SIDO`를 모두 검증합니다.
- 두 메서드는 read-only 트랜잭션으로 실행하고 Entity, JPA proxy, Repository를 Consumer에 노출하지 않습니다.
- Consumer는 반환 snapshot에서 이름을 읽을 수 있지만 자기 테이블의 지역 정합성은 `regionId`로 유지합니다.
- 공개 요청의 미선택은 기존 `REGION_REQUIRED`를 사용합니다. 존재하지 않거나 비활성·잘못된 단계의 ID에는 새 `REGION_INVALID`(400)를 추가하는 것을 권장합니다.

기존 내부 계약 표의 `getRegion(regionId)`는 위 첫 메서드를 뜻하며, 쓰기 검증용 `getSelectableRegion(regionId)`는 Consumer 승인 후 표에 추가합니다.

## 트랜잭션과 조회 위험

- 지역 목록은 한 번의 flat projection 조회로 가져와 Service에서 시·도별로 그룹화합니다. 시·도마다 자식 컬렉션을 지연 조회하지 않습니다.
- Region 조회 중 GuestProfile·TripRequest·PlannerProfile을 역참조하지 않아 순환 의존을 만들지 않습니다.
- 다른 Aggregate의 저장 트랜잭션은 먼저 `getSelectableRegion`으로 검증한 뒤 자기 FK를 저장합니다. Region Port는 읽기만 하므로 교차 Aggregate 변경 트랜잭션이 생기지 않습니다.
- Region 비활성화와 신규 선택이 동시에 발생할 가능성은 낮지만, 선택 가능 여부는 화면 데이터가 아니라 저장 요청 시 서버에서 다시 확인합니다.

## 구현 전 승인할 계약 변경

조석래 Consumer 확인 후 다음 항목을 함께 승인합니다.

1. `GET /api/regions`를 `Record<string, string[]>`에서 ID·code를 포함한 트리 배열로 변경합니다.
2. GuestProfile·TripRequest의 지역 쓰기 요청을 `{ sido, sigungu }`에서 `{ regionId }`로 변경합니다.
3. 내부 계약에 `getSelectableRegion(regionId)`와 `REGION_INVALID` 오류를 추가합니다.

승인되면 병합 시점의 다음 ADR 번호를 배정하고 `api.md`, `dto.md`, `errors.md`, `backend-ai-project-context.md`와 두 프론트 계약을 동기화합니다. 번호는 다른 작업과 충돌하지 않도록 미리 예약하지 않습니다. Consumer 확인 전에는 이 기능 브랜치를 `develop`에 병합하지 않습니다.

## 테스트 계획

- Entity/도메인: 계층 불변식, 비활성 전환, 잘못된 parent 거부
- Repository: 활성 지역만 조회, 고정 정렬, flat projection 한 번 조회
- Port: 존재/미존재, 비활성, `SIDO` 선택 거부, snapshot 매핑
- Controller: 비로그인 `200`, 정확한 트리 DTO, 빈 결과 `[]`, Entity 비노출
- Migration: MySQL 8.4에서 Flyway 적용, Hibernate validate, FK·UNIQUE·CHECK·인덱스 확인
- Consumer 계약: GuestProfile·TripRequest·PlannerProfile이 Region Repository를 직접 참조하지 않고 Port로 검증

## 이번 설계에서 제외한 항목

- 행정구역 자동 동기화 배치와 외부 API 연동
- 위치 좌표와 지도 경계 데이터
- 다국어 지역명
- 운영자용 지역 관리 API
