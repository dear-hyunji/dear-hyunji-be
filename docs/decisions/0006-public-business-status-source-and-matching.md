# ADR-0006: 영업 상태 공공데이터 공급자와 카카오 장소 매칭 기준

- 상태: 확정 (#25 Reviewer 승인, 2026-12-09) · 2026-12-21 보완: 전국 파일 초기 적재와 폐업 보관 기간
- 날짜: 2026-12-08
- Owner: 홍정현 / PlaceLibrary·BusinessStatus
- 필수 Reviewer: 조석래 / Guest API·Unlock·MyPlan
- 관련: ADR-0005 3절·8절, WBS F-VER-02·F-LIB-02·F-LIB-03, `open-questions.md` "PlaceLibrary 영업 확인 공공데이터 공급자와 매칭 기준"

## 배경

ADR-0005는 장소 등록 때 공공데이터로 정상 영업·폐업을 확인하되, 공급자와 매칭 알고리즘은 `BusinessStatusVerifier` Port 뒤에 숨기고 결정 전에는 구현을 시작하지 않기로 했습니다.

2026년 행정안전부 지방행정 인허가데이터(구 LOCALDATA)는 공공데이터포털로 통합됐고, 구 개방 시스템은 2026-04-16에 폐쇄됐습니다. 인허가 195종 전부를 Open API(`apis.data.go.kr/1741000/...`)로 제공하며 일간 갱신, 무료, 이용허락 제한 없음입니다. 폐업한 사업장도 영업상태와 함께 남아 있어 "폐업 확인"에 쓸 수 있는 거의 유일한 전국 데이터입니다.

다른 후보와 비교한 결과는 다음과 같습니다.

| 후보 | 판단 |
|---|---|
| 행정안전부 지방행정 인허가데이터 (공공데이터포털) | **채택.** 업종별 영업/휴업/폐업 상태, 관리번호, 도로명 주소, 좌표, 데이터 갱신 시점 제공. 일간 갱신(약 2일 지연) |
| 소상공인시장진흥공단 상가(상권)정보 | 영업 중 업소만 제공해 폐업을 판별할 수 없고 분기 갱신. 제외 |
| 국세청 사업자등록 상태조회 | 사업자등록번호가 필요한데 카카오 장소에는 없음. 제외 |
| 한국관광공사 TourAPI, Google Places | ADR-0005에서 첫 범위 제외 유지 |

## 결정

### 1. 공급자와 대상 업종

공급자는 행정안전부 지방행정 인허가데이터 Open API입니다. 서비스 카테고리별 조회 대상은 다음과 같습니다.

| 서비스 카테고리 | 인허가 업종 (source 값) |
|---|---|
| `RESTAURANT`, `CAFE` | 음식 업종 4개를 함께 후보로 찾음: 일반음식점 (`LOCALDATA_GENERAL_RESTAURANT`), 관광식당 (`LOCALDATA_TOURIST_RESTAURANT`), 휴게음식점 (`LOCALDATA_REST_RESTAURANT`), 제과점영업 (`LOCALDATA_BAKERY`) |
| `ACCOMMODATION` | 숙박업 (`LOCALDATA_LODGING`), 관광숙박업 (`LOCALDATA_TOURIST_LODGING`), 외국인관광도시민박업 (`LOCALDATA_FOREIGN_HOMESTAY`) |
| `ATTRACTION`, `ACTIVITY`, `SHOPPING` | 대상 아님. 조회하지 않고 `NO_MATCH` → `KAKAO_ONLY` |

- 식당·카페를 업종으로 나누지 않습니다. 술을 팔려고 일반음식점으로 등록한 카페, 카카오에서 음식점으로 분류된 빵집이 흔해서 나누면 `NO_MATCH`가 많아집니다.

- source 값은 `place_library_items.public_data_source`에, 인허가 관리번호는 `public_data_id`에 저장합니다.
- 대상 업종 추가는 source 값과 API 경로를 설정에 더하는 것으로 끝나야 하며, PlaceLibrary 코드와 공개 API는 바뀌지 않습니다.

### 2. 실시간 호출이 아니라 로컬 적재

장소 등록 때마다 Open API를 호출하지 않고, 인허가 데이터를 서비스 DB에 적재한 뒤 로컬에서 매칭합니다.

- 이유:
  - API는 상호 `LIKE`·도로명 주소 `LIKE` 조건만 있고 좌표 반경 조회가 없어 후보를 충분히 찾기 어렵습니다.
  - 한 페이지 최대 100건, 개발계정 일 10,000건 트래픽으로는 등록 요청마다 여러 업종을 조회하기 부족합니다.
  - 등록 응답 시간이 외부 API에 묶이지 않고, 외부 장애가 등록에 영향을 주지 않습니다.
  - 폐업 재검증 배치(F-LIB-03)도 같은 테이블을 읽으면 됩니다.
- 적재 범위: MVP는 시연 권역의 개방자치단체코드 목록(설정값 `public-business.sync.local-government-codes`)만 적재합니다. 전국 적재는 운영계정 트래픽 증설 또는 파일 데이터 초기 적재 후 결정합니다.
- 초기 적재: 대상 업종 × 개방자치단체코드별로 현행 데이터를 전부 페이지 순회합니다. 폐업 사업장도 포함합니다.
- 일간 동기화: 다른 배치와 같이 `app.scheduling.enabled`를 따르므로 테스트에서는 돌지 않습니다. 매일 04:10 (Asia/Seoul) 업종별로 `DAT_UPDT_PNT >= 마지막 성공 시점 - 3일`을 조회해 관리번호 기준 upsert합니다. 원천이 약 2일 늦게 반영되므로 3일을 겹쳐 읽습니다.
- 동기화 상태는 업종별 마지막 성공 시점을 저장합니다. 한 업종이 실패해도 시점을 올리지 않으므로 다음 실행에서 다시 읽습니다. 다른 업종은 계속 진행합니다.
- 서비스 키는 운영 환경변수 `PUBLIC_DATA_SERVICE_KEY`로 주입하고 저장소에 커밋하지 않습니다. 키가 없으면 동기화 배치는 실행하지 않고 경고 로그만 남기며, 매칭은 적재된 데이터만으로 동작합니다(비어 있으면 모두 `NO_MATCH`).

### 3. 적재 테이블

`public_business_licenses`

| 컬럼 | 타입 | 규칙 |
|---|---|---|
| `id` | `BIGINT` | PK |
| `source` | `VARCHAR(50)` | 업종 source 값, NOT NULL |
| `management_no` | `VARCHAR(100)` | 인허가 관리번호, NOT NULL |
| `local_government_code` | `VARCHAR(10)` | 개방자치단체코드, NOT NULL |
| `business_name` | `VARCHAR(200)` | 원문 사업장명, NOT NULL |
| `normalized_name` | `VARCHAR(200)` | 4절 정규화 결과, NOT NULL |
| `road_address` | `VARCHAR(300)` | NULL 허용 |
| `normalized_road_address` | `VARCHAR(200)` | 도로명 + 건물번호, NULL 허용 |
| `jibun_address` | `VARCHAR(300)` | NULL 허용 |
| `status` | `VARCHAR(20)` | `OPEN`, `SUSPENDED`, `CLOSED`, `OTHER` CHECK |
| `status_code` | `VARCHAR(10)` | 원천 영업상태코드 원문 |
| `closed_date` | `DATE` | NULL 허용 |
| `latitude` | `DECIMAL(10,8)` | WGS84 변환값, 좌표 없으면 NULL |
| `longitude` | `DECIMAL(11,8)` | WGS84 변환값, 좌표 없으면 NULL |
| `source_updated_at` | `DATETIME(6)` | 원천 데이터갱신시점 |
| `synced_at` | `DATETIME(6)` | 마지막 적재 시각 |

- `UNIQUE (source, management_no)`
- `(normalized_road_address)`, `(latitude, longitude)`, `(normalized_name)` 인덱스
- `public_business_sync_states (source PK, last_success_point DATETIME(6), last_run_at, last_error VARCHAR(500))`
- 원천 영업상태는 상태명(`SALS_STTS_NM`) 기준으로 묶습니다: 폐업 → `CLOSED`, 휴업 → `SUSPENDED`, 영업/정상 → `OPEN`, 취소·말소·만료·정지 등 나머지 → `OTHER`. 실제 값은 아래 "실제 호출로 확인한 것"에 있습니다.
- 원천 좌표는 보정계수 미적용 Bessel 중부원점TM(EPSG:5174)입니다(실제 지점으로 확인, 아래 참고). 적재할 때 `proj4j`로 WGS84로 바꿔 저장합니다.
- 이 테이블은 BusinessStatus 모듈 소유입니다. PlaceLibrary는 Entity·Repository를 직접 참조하지 않고 `BusinessStatusVerifier` Port만 씁니다.

### 4. 매칭 기준

입력은 `KakaoPlaceSnapshot`(장소명, 서비스 카테고리, 도로명·지번 주소, 좌표)입니다.

**정규화**
- 상호: 공백·괄호와 괄호 안 내용·특수문자 제거, 영문 소문자화, `(주)`·`주식회사` 제거.
- 도로명 주소: 시·도·시군구를 떼고 `도로명 + 건물번호`만 남김(`로`/`길` + 본번-부번). 층·호·괄호 참고항목 제거.

**후보 찾기**: 1절에서 카테고리에 해당하는 업종 중, 정규화 도로명 주소가 같거나 좌표가 반경 100m 안인 행.

**후보 판정**
- 강한 일치: 정규화 상호가 같고, 도로명 주소가 같거나 거리 30m 이내.
- 약한 일치: 한쪽 정규화 상호가 다른 쪽을 포함(2자 이상)하고, 거리 50m 이내.

**결과** (ADR-0005의 `BusinessStatusVerifier` 결과값을 그대로 씀)

위에서부터 처음 맞는 줄을 씁니다.

| 순서 | 조건 | 결과 | 장소함 처리 |
|---|---|---|---|
| 1 | 적재 데이터 조회 실패 | `UNAVAILABLE` | `KAKAO_ONLY` |
| 2 | 카테고리가 대상 아님, 후보 없음, 또는 후보는 있지만 강한·약한 일치가 하나도 없음(100m 안에 있어도 상호가 안 맞음) | `NO_MATCH` | `KAKAO_ONLY` |
| 3 | 강한 일치 중 `OPEN`이 하나라도 있음 | `VERIFIED_OPEN` | `PUBLIC_DATA_VERIFIED`, 가장 가까운 `OPEN` 행의 관리번호 저장 |
| 4 | (3번이 아니고) 약한 일치 중 `OPEN`이 있음 | 1건이면 `VERIFIED_OPEN`(`PUBLIC_DATA_VERIFIED`), 2건 이상이면 `AMBIGUOUS`(`KAKAO_ONLY`) | 강한 일치가 폐업이어도 거절하지 않음 |
| 5 | 강한 일치가 모두 `CLOSED` (`SUSPENDED`·`OTHER` 없음) | `CLOSED` | 신규 등록 422 `PLACE_CLOSED` |
| 6 | 강한 일치에 `SUSPENDED` 또는 `OTHER`가 있음 (`OTHER`만, `CLOSED`와 섞임 포함) | `AMBIGUOUS` | `KAKAO_ONLY` |
| 7 | 약한 일치만 있고 `OPEN`이 없음 (`CLOSED`·`SUSPENDED`·`OTHER`) | `AMBIGUOUS` | `KAKAO_ONLY` |

- 같은 자리에서 폐업 후 같은 상호로 새로 인허가를 받는 경우가 흔하므로, `OPEN`이 하나라도 강하게 일치하면 폐업 이력은 무시합니다(3번).
- "카페A"가 폐업하고 같은 자리에 "카페A 본점"으로 다시 연 경우처럼, 강한 일치가 폐업이어도 약한 일치에 영업 중인 곳이 있으면 거절하지 않습니다(4번).
- 신규 등록 거절(`CLOSED`)은 강한 일치가 모두 폐업이고 영업 중인 후보가 하나도 없을 때만 합니다(5번). 약한 일치로는 절대 등록을 막지 않습니다.
- `OTHER`(취소·말소·만료 등)는 폐업과 같은 뜻인지 원천마다 달라 등록을 막지 않고 `AMBIGUOUS`로 둡니다(6번).
- `AMBIGUOUS`는 판정 결과일 뿐 따로 저장하지 않습니다. 장소함에는 `NO_MATCH`와 같이 `KAKAO_ONLY`로 남아 화면에도 "카카오 정보만"으로 보이며, 플래너는 운영 정보를 직접 확인하면 제출할 수 있습니다.
- 거리 기준(30m·50m·100m)은 설정값으로 두고, 시연 권역 실제 장소 표본으로 조정합니다.

### 5. 재검증 (F-LIB-03에서 구현)

- `PUBLIC_DATA_VERIFIED` 장소는 저장된 `(public_data_source, public_data_id)` 행을 읽어 `CLOSED`면 `CLOSED`, `SUSPENDED`면 `SUSPECT_CLOSED`로 바꿉니다.
- `KAKAO_ONLY` 장소는 4절 매칭을 다시 돌려 `VERIFIED_OPEN`이면 승격, `CLOSED`(4절 표 5번)이면 `SUSPECT_CLOSED`로 바꿉니다(등록 후에는 바로 `CLOSED`로 확정하지 않음).
- 적재 행이 사라졌거나 조회 실패면 상태를 바꾸지 않습니다(ADR-0005: 단순 미매칭·장애만으로 상태 변경 금지).
- 대상은 `(status, public_data_checked_at, id)` 인덱스로 오래 확인하지 않은 장소부터 고릅니다.

## 결과

- 장소 등록은 외부 API 호출 없이 로컬 DB 조회로 영업 상태를 확인합니다. 외부 장애는 동기화 지연으로만 나타나고 등록을 막지 않습니다.
- PlaceLibrary 공개 API·DTO·오류 코드는 바뀌지 않습니다. 새 Flyway 테이블 2개와 운영 환경변수 `PUBLIC_DATA_SERVICE_KEY`, 시연 권역 코드 설정이 추가됩니다.
- 볼거리·즐길거리·쇼핑은 영업 확인 대상이 아니며 계속 `KAKAO_ONLY`입니다. 화면에서는 "공공데이터 확인" 배지만 다르게 보입니다.
- Guest 쪽 코드는 바뀌지 않습니다. 열람 뒤 재검증으로 `SUSPECT_CLOSED`가 된 장소를 내 일정(MyPlan)에서 경고로 보여 줄지는 MyPlan Owner(조석래)가 정하며, MVP에서는 보여 주지 않습니다.
- 원천이 약 2일 늦게 반영되므로 최근 2~3일 안에 폐업한 곳은 정상으로 보일 수 있습니다. 제출 검증의 플래너 운영 정보 확인(30일)이 이 틈을 보완합니다.

## 실제 호출로 확인한 것 (2026-12-09, 일반음식점)

공식 문서에 응답 필드 목록이 없어 개발계정 키로 직접 호출해 확인했습니다.

- 호출 주소는 `https://apis.data.go.kr/1741000/general_restaurants/info`입니다. 문서의 기본 주소 끝에 `/info`가 필요하며, 없으면 `NO_OPENAPI_SERVICE_ERROR`입니다. 요청: `serviceKey`, `pageNo`, `numOfRows`(최대 100), `returnType=json`, 조건 `cond[필드::EQ|GTE|LT|LIKE]`.
- 응답 필드(`response.body.items.item[]`):

| 필드 | 뜻 | 적재 컬럼 |
|---|---|---|
| `MNG_NO` | 관리번호 (예 `5730000-101-2026-00486`) | `management_no` |
| `OPN_ATMY_GRP_CD` | 개방자치단체코드 | `local_government_code` |
| `BPLC_NM` | 사업장명 | `business_name` |
| `ROAD_NM_ADDR`, `LOTNO_ADDR` | 도로명·지번 주소 | `road_address`, `jibun_address` |
| `SALS_STTS_CD`, `SALS_STTS_NM` | 영업상태 `01` 영업/정상, `03` 폐업 | `status_code`, `status` |
| `DTL_SALS_STTS_CD`, `DTL_SALS_STTS_NM` | 상세 영업상태 (`01` 영업, `02` 폐업) | 적재 안 함 |
| `CLSBIZ_YMD` | 폐업일자 `YYYY-MM-DD`, 영업 중이면 빈 문자열 | `closed_date` |
| `CRD_INFO_X`, `CRD_INFO_Y` | 중부원점TM 좌표, 없으면 빈 문자열 | `longitude`, `latitude` (WGS84 변환) |
| `DAT_UPDT_PNT` | 데이터갱신시점 `YYYY-MM-DD HH:mm:ss` | `source_updated_at` |

- 좌표계는 **EPSG:5174로 확정**했습니다. 신세계백화점 본점(서울 중구 소공로 63) 입점 업소 좌표를 5174로 바꾸면 실제 위치와 약 15m, 2097로 바꾸면 약 250m 서쪽으로 어긋납니다. 이 지점을 `TmCoordinateConverterTest`에 고정했습니다.
- 응답이 매우 느립니다. 100건 한 페이지에 약 40초가 걸리고, `LIKE` 조건을 넣으면 시간 초과로 `HTTP_ERROR`(04)가 납니다. 등록 때 실시간 호출하지 않고 적재하는 2절 결정이 맞으며, 동기화는 `EQ`·`GTE` 조건만 씁니다.
- 일반음식점 전국 약 231만 건 중 폐업이 약 164만 건입니다.

## 다음 단계에서 확인할 것

- ~~일반음식점 외 업종의 API 경로와 필드 차이~~ → 2026-12-21 보완에서 확인
- 휴업·취소 등 `01`·`03` 밖의 영업상태 코드 값
- 응답 속도를 고려한 시연 권역 초기 적재 호출 수와 일간 동기화 소요 시간

## 2026-12-21 보완: 전국 파일 초기 적재와 폐업 보관 기간

### 배경

적재 테이블과 매칭은 #29에서 구현했지만 데이터를 넣는 코드가 없어, 배포 서버에서 모든 장소가 `KAKAO_ONLY`("카카오 정보만")로 보였습니다. 시연 권역만 API로 적재하면 다른 권역 장소는 계속 확인되지 않고, 전국을 API로 받으면 개발계정 하루 10,000회·100건/페이지(약 40초)로 며칠이 걸립니다.

### 결정

- 2절 "적재 범위"를 바꿉니다. 전국을 대상으로 하되 **초기 적재는 공공데이터포털 업종별 전국 파일(CSV)**로 하고, **일간 동기화만 API**로 합니다. 개방자치단체코드 목록 설정은 쓰지 않습니다.
- 초기 적재는 `license-import` 프로필로 한 번 실행하는 명령입니다(웹 서버·스케줄러 끔). 열 이름이 API 필드명이든 예전 LOCALDATA 한글 열 이름이든 API 필드명으로 맞춰 API와 같은 매퍼·upsert를 씁니다. UTF-8과 MS949를 앞부분으로 구분합니다. 쓰지 않고 건수·열 매핑만 보는 `dry-run`이 있습니다.
- 초기 적재가 끝나면 업종의 `last_success_point`를 파일에서 가장 늦은 `DAT_UPDT_PNT`로 맞춥니다. 일간 동기화는 기록이 없는 업종을 건너뜁니다(API로 전국을 읽지 않음).
- upsert는 `(source, management_no)` 기준이며 **원천 갱신 시점이 저장된 값보다 새로울 때만** 덮어씁니다. 파일과 API가 겹치거나 순서가 섞여도 옛 값이 새 값을 덮지 않습니다. 수백만 행을 넣으므로 JPA 대신 JDBC 일괄 쓰기(1,000건씩, 묶음마다 커밋)를 씁니다.
- **폐업일이 3년(`closed-retention-years`)보다 오래된 사업장은 적재하지 않습니다.** 일반음식점 231만 건 중 164만 건이 폐업이고, 오래전 폐업한 곳은 카카오 지도에도 거의 없어 매칭에 쓰이지 않습니다. 폐업일이 없는 폐업 행은 남깁니다. 서버(t3.small, 디스크 20GB) 용량을 지키기 위한 기준입니다.
- 일간 동기화는 스케줄러 스레드(매분 도는 구독 갱신·의뢰서 마감과 공유)를 잡지 않도록 전용 스레드에서 돕니다. 업종마다 페이지 한도(`max-pages-per-source`, 기본 2,000)를 넘으면 실패로 보고 기준 시점을 올리지 않습니다.
- API 오류 메시지·`last_error`에는 요청 주소를 남기지 않습니다(주소에 서비스 키가 들어 있음).
- 업종별 API 경로는 설정값입니다. 7개 업종 모두 실제 호출로 확인한 경로를 채웁니다(빈 업종은 동기화하지 않음).

### 결과

- 배포 서버에서 파일을 한 번 적재하면 식당·카페·숙소가 전국에서 `PUBLIC_DATA_VERIFIED`·`PLACE_CLOSED`로 판정됩니다. 절차는 `deploy/README.md` 8번입니다.
- 새 Flyway 파일은 없습니다(#29의 두 테이블을 그대로 씀). 운영 환경변수 `PUBLIC_DATA_SERVICE_KEY`를 백엔드 컨테이너에 넘깁니다.
- 일반음식점 전국 파일(2026-12-21 내려받음, 703MB, MS949, 한글 열 39개)로 dry-run: 2,317,293행 중 읽지 못한 행 0, 3년보다 오래전 폐업 1,417,893, 적재 899,400(39%), 가장 늦은 갱신 시점 2026-12-20 22:52, 27초. 열 이름은 `데이터갱신시점`·`좌표정보(X)` 등이고 날짜는 `yyyy-MM-dd`·`yyyy-MM-dd HH:mm:ss`라 매핑을 고칠 것이 없었습니다.
- 장소는 등록·복원 때만 확인하므로 적재 전에 등록한 장소는 계속 `KAKAO_ONLY`입니다. 초기 적재 명령에 `recheck-library` 옵션을 두어 보관 안 한 장소를 한 번 다시 매칭하고, `VERIFIED_OPEN`인 장소만 `PUBLIC_DATA_VERIFIED`로 올립니다. 미매칭·폐업·조회 실패로는 아무것도 바꾸지 않습니다(5절의 승격 부분만, `SUSPECT_CLOSED` 처리는 F-LIB-03).

### 실제 호출로 확인한 것 (2026-12-21)

| 업종 | 경로 | 전국 건수 |
|---|---|---|
| 일반음식점 | `general_restaurants` | 2,317,293 (영업 670,484) |
| 휴게음식점 | `rest_cafes` | 657,070 |
| 제과점영업 | `bakeries` | 71,590 |
| 관광식당 | `tourist_restaurants` | 535 |
| 숙박업 | `lodgings` | 59,219 |
| 관광숙박업 | `tourist_accommodations` | 4,638 |
| 외국인관광도시민박업 | `foreigner_city_homestays` | 15,991 |

- 7개 업종 모두 매퍼가 쓰는 필드(`MNG_NO`, `OPN_ATMY_GRP_CD`, `BPLC_NM`, `ROAD_NM_ADDR`, `LOTNO_ADDR`, `SALS_STTS_CD`·`NM`, `CLSBIZ_YMD`, `CRD_INFO_X`·`Y`, `DAT_UPDT_PNT`)가 같은 이름으로 있습니다.
- **갱신 시점 조건 값은 숫자만 붙여 씁니다**(`cond[DAT_UPDT_PNT::GTE]=20261218000000`). 응답 형식인 `2026-12-18 00:00:00`으로 보내면 날짜와 상관없이 1,409,568건이 와서 걸러지지 않습니다.
- 변경량: 일반음식점 12/1 이후 15,970건(하루 약 800건), 12/18 이후 2,416건, 숙박업·제과점은 3일에 100여 건. 12/21 이후는 0건으로 원천 반영이 1~2일 늦습니다. 일간 동기화는 하루 수십 번 호출이면 됩니다.
- 응답 속도는 12/09보다 빨라 1건 조회는 1~5초, 조건 조회는 15~20초였습니다.
