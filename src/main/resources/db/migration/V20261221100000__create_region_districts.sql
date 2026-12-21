-- 여행권역마다 들어가는 시·군·구. 권역 이름의 대표 지명만으로는 포함 여부를 알 수 없어서(#67) 추가한다.
-- 서울은 서울시 생활권 계획(도심·서북/동북/서남/동남)을 따르고, 그 밖은 권역 이름의 대표 지명과 가까운 곳으로 묶었다.
-- sido는 짧은 이름(서울·경기·강원·충남…), sigungu가 NULL이면 그 시·도 전체다(인천·부산·대구·울산·대전·세종·광주).
-- 구가 있는 시(수원시·청주시 등)는 시 단위로 넣는다. 한 시·군·구는 한 권역에만 속한다.
CREATE TABLE region_districts
(
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    region_id     BIGINT      NOT NULL,
    sido          VARCHAR(10) NOT NULL,
    sigungu       VARCHAR(20) NULL,
    display_order INT         NOT NULL,
    CONSTRAINT pk_region_districts PRIMARY KEY (id),
    CONSTRAINT uk_region_districts_sido_sigungu UNIQUE (sido, sigungu),
    CONSTRAINT uk_region_districts_region_order UNIQUE (region_id, display_order),
    CONSTRAINT fk_region_districts_region FOREIGN KEY (region_id) REFERENCES regions (id)
);

INSERT INTO region_districts (region_id, sido, sigungu, display_order)
SELECT zone.id,
       seed.sido,
       seed.sigungu,
       seed.display_order
FROM (
    SELECT 'SEOUL_CENTRAL_NW' AS code, '서울' AS sido, '종로구' AS sigungu, 1 AS display_order
    UNION ALL SELECT 'SEOUL_CENTRAL_NW', '서울', '중구', 2
    UNION ALL SELECT 'SEOUL_CENTRAL_NW', '서울', '용산구', 3
    UNION ALL SELECT 'SEOUL_CENTRAL_NW', '서울', '은평구', 4
    UNION ALL SELECT 'SEOUL_CENTRAL_NW', '서울', '서대문구', 5
    UNION ALL SELECT 'SEOUL_CENTRAL_NW', '서울', '마포구', 6
    UNION ALL SELECT 'SEOUL_NE', '서울', '성동구', 1
    UNION ALL SELECT 'SEOUL_NE', '서울', '광진구', 2
    UNION ALL SELECT 'SEOUL_NE', '서울', '동대문구', 3
    UNION ALL SELECT 'SEOUL_NE', '서울', '중랑구', 4
    UNION ALL SELECT 'SEOUL_NE', '서울', '성북구', 5
    UNION ALL SELECT 'SEOUL_NE', '서울', '강북구', 6
    UNION ALL SELECT 'SEOUL_NE', '서울', '도봉구', 7
    UNION ALL SELECT 'SEOUL_NE', '서울', '노원구', 8
    UNION ALL SELECT 'SEOUL_SW', '서울', '양천구', 1
    UNION ALL SELECT 'SEOUL_SW', '서울', '강서구', 2
    UNION ALL SELECT 'SEOUL_SW', '서울', '구로구', 3
    UNION ALL SELECT 'SEOUL_SW', '서울', '금천구', 4
    UNION ALL SELECT 'SEOUL_SW', '서울', '영등포구', 5
    UNION ALL SELECT 'SEOUL_SW', '서울', '동작구', 6
    UNION ALL SELECT 'SEOUL_SW', '서울', '관악구', 7
    UNION ALL SELECT 'SEOUL_SE', '서울', '서초구', 1
    UNION ALL SELECT 'SEOUL_SE', '서울', '강남구', 2
    UNION ALL SELECT 'SEOUL_SE', '서울', '송파구', 3
    UNION ALL SELECT 'SEOUL_SE', '서울', '강동구', 4
    UNION ALL SELECT 'INCHEON_ALL', '인천', NULL, 1
    UNION ALL SELECT 'GYEONGGI_NORTH', '경기', '고양시', 1
    UNION ALL SELECT 'GYEONGGI_NORTH', '경기', '파주시', 2
    UNION ALL SELECT 'GYEONGGI_NORTH', '경기', '의정부시', 3
    UNION ALL SELECT 'GYEONGGI_NORTH', '경기', '포천시', 4
    UNION ALL SELECT 'GYEONGGI_NORTH', '경기', '양주시', 5
    UNION ALL SELECT 'GYEONGGI_NORTH', '경기', '동두천시', 6
    UNION ALL SELECT 'GYEONGGI_NORTH', '경기', '연천군', 7
    UNION ALL SELECT 'GYEONGGI_NORTH', '경기', '김포시', 8
    UNION ALL SELECT 'GYEONGGI_EAST', '경기', '남양주시', 1
    UNION ALL SELECT 'GYEONGGI_EAST', '경기', '구리시', 2
    UNION ALL SELECT 'GYEONGGI_EAST', '경기', '하남시', 3
    UNION ALL SELECT 'GYEONGGI_EAST', '경기', '광주시', 4
    UNION ALL SELECT 'GYEONGGI_EAST', '경기', '가평군', 5
    UNION ALL SELECT 'GYEONGGI_EAST', '경기', '양평군', 6
    UNION ALL SELECT 'GYEONGGI_EAST', '경기', '이천시', 7
    UNION ALL SELECT 'GYEONGGI_EAST', '경기', '여주시', 8
    UNION ALL SELECT 'GYEONGGI_SOUTHWEST', '경기', '부천시', 1
    UNION ALL SELECT 'GYEONGGI_SOUTHWEST', '경기', '안양시', 2
    UNION ALL SELECT 'GYEONGGI_SOUTHWEST', '경기', '안산시', 3
    UNION ALL SELECT 'GYEONGGI_SOUTHWEST', '경기', '시흥시', 4
    UNION ALL SELECT 'GYEONGGI_SOUTHWEST', '경기', '광명시', 5
    UNION ALL SELECT 'GYEONGGI_SOUTHWEST', '경기', '군포시', 6
    UNION ALL SELECT 'GYEONGGI_SOUTHWEST', '경기', '의왕시', 7
    UNION ALL SELECT 'GYEONGGI_SOUTHWEST', '경기', '과천시', 8
    UNION ALL SELECT 'GYEONGGI_SOUTH', '경기', '수원시', 1
    UNION ALL SELECT 'GYEONGGI_SOUTH', '경기', '용인시', 2
    UNION ALL SELECT 'GYEONGGI_SOUTH', '경기', '화성시', 3
    UNION ALL SELECT 'GYEONGGI_SOUTH', '경기', '평택시', 4
    UNION ALL SELECT 'GYEONGGI_SOUTH', '경기', '오산시', 5
    UNION ALL SELECT 'GYEONGGI_SOUTH', '경기', '안성시', 6
    UNION ALL SELECT 'GYEONGGI_SOUTH', '경기', '성남시', 7
    UNION ALL SELECT 'GANGWON_CHUNCHEON', '강원', '춘천시', 1
    UNION ALL SELECT 'GANGWON_CHUNCHEON', '강원', '홍천군', 2
    UNION ALL SELECT 'GANGWON_CHUNCHEON', '강원', '화천군', 3
    UNION ALL SELECT 'GANGWON_CHUNCHEON', '강원', '양구군', 4
    UNION ALL SELECT 'GANGWON_CHUNCHEON', '강원', '철원군', 5
    UNION ALL SELECT 'GANGWON_CHUNCHEON', '강원', '인제군', 6
    UNION ALL SELECT 'GANGWON_WONJU', '강원', '원주시', 1
    UNION ALL SELECT 'GANGWON_WONJU', '강원', '횡성군', 2
    UNION ALL SELECT 'GANGWON_WONJU', '강원', '평창군', 3
    UNION ALL SELECT 'GANGWON_WONJU', '강원', '정선군', 4
    UNION ALL SELECT 'GANGWON_WONJU', '강원', '영월군', 5
    UNION ALL SELECT 'GANGWON_SOKCHO', '강원', '속초시', 1
    UNION ALL SELECT 'GANGWON_SOKCHO', '강원', '고성군', 2
    UNION ALL SELECT 'GANGWON_SOKCHO', '강원', '양양군', 3
    UNION ALL SELECT 'GANGWON_GANGNEUNG', '강원', '강릉시', 1
    UNION ALL SELECT 'GANGWON_GANGNEUNG', '강원', '동해시', 2
    UNION ALL SELECT 'GANGWON_GANGNEUNG', '강원', '삼척시', 3
    UNION ALL SELECT 'GANGWON_GANGNEUNG', '강원', '태백시', 4
    UNION ALL SELECT 'CHUNGNAM_CENTRAL', '대전', NULL, 1
    UNION ALL SELECT 'CHUNGNAM_CENTRAL', '세종', NULL, 2
    UNION ALL SELECT 'CHUNGNAM_CENTRAL', '충남', '공주시', 3
    UNION ALL SELECT 'CHUNGNAM_CENTRAL', '충남', '논산시', 4
    UNION ALL SELECT 'CHUNGNAM_CENTRAL', '충남', '계룡시', 5
    UNION ALL SELECT 'CHUNGNAM_CENTRAL', '충남', '금산군', 6
    UNION ALL SELECT 'CHUNGNAM_NORTH', '충남', '천안시', 1
    UNION ALL SELECT 'CHUNGNAM_NORTH', '충남', '아산시', 2
    UNION ALL SELECT 'CHUNGNAM_NORTH', '충남', '당진시', 3
    UNION ALL SELECT 'CHUNGNAM_NORTH', '충남', '예산군', 4
    UNION ALL SELECT 'CHUNGNAM_WEST_COAST', '충남', '부여군', 1
    UNION ALL SELECT 'CHUNGNAM_WEST_COAST', '충남', '보령시', 2
    UNION ALL SELECT 'CHUNGNAM_WEST_COAST', '충남', '서산시', 3
    UNION ALL SELECT 'CHUNGNAM_WEST_COAST', '충남', '태안군', 4
    UNION ALL SELECT 'CHUNGNAM_WEST_COAST', '충남', '서천군', 5
    UNION ALL SELECT 'CHUNGNAM_WEST_COAST', '충남', '청양군', 6
    UNION ALL SELECT 'CHUNGNAM_WEST_COAST', '충남', '홍성군', 7
    UNION ALL SELECT 'CHUNGBUK_CHEONGJU', '충북', '청주시', 1
    UNION ALL SELECT 'CHUNGBUK_CHEONGJU', '충북', '보은군', 2
    UNION ALL SELECT 'CHUNGBUK_CHEONGJU', '충북', '옥천군', 3
    UNION ALL SELECT 'CHUNGBUK_CHEONGJU', '충북', '영동군', 4
    UNION ALL SELECT 'CHUNGBUK_CHEONGJU', '충북', '증평군', 5
    UNION ALL SELECT 'CHUNGBUK_CHEONGJU', '충북', '진천군', 6
    UNION ALL SELECT 'CHUNGBUK_CHEONGJU', '충북', '괴산군', 7
    UNION ALL SELECT 'CHUNGBUK_CHEONGJU', '충북', '음성군', 8
    UNION ALL SELECT 'CHUNGBUK_NORTHEAST', '충북', '충주시', 1
    UNION ALL SELECT 'CHUNGBUK_NORTHEAST', '충북', '제천시', 2
    UNION ALL SELECT 'CHUNGBUK_NORTHEAST', '충북', '단양군', 3
    UNION ALL SELECT 'BUSAN_ALL', '부산', NULL, 1
    UNION ALL SELECT 'DAEGU_NEARBY', '대구', NULL, 1
    UNION ALL SELECT 'DAEGU_NEARBY', '경북', '경산시', 2
    UNION ALL SELECT 'DAEGU_NEARBY', '경북', '청도군', 3
    UNION ALL SELECT 'DAEGU_NEARBY', '경북', '영천시', 4
    UNION ALL SELECT 'DAEGU_NEARBY', '경북', '고령군', 5
    UNION ALL SELECT 'DAEGU_NEARBY', '경북', '성주군', 6
    UNION ALL SELECT 'GYEONGBUK_EAST_COAST', '경북', '경주시', 1
    UNION ALL SELECT 'GYEONGBUK_EAST_COAST', '경북', '포항시', 2
    UNION ALL SELECT 'GYEONGBUK_EAST_COAST', '경북', '영덕군', 3
    UNION ALL SELECT 'GYEONGBUK_EAST_COAST', '경북', '울진군', 4
    UNION ALL SELECT 'GYEONGBUK_EAST_COAST', '경북', '울릉군', 5
    UNION ALL SELECT 'GYEONGBUK_NORTH', '경북', '안동시', 1
    UNION ALL SELECT 'GYEONGBUK_NORTH', '경북', '영주시', 2
    UNION ALL SELECT 'GYEONGBUK_NORTH', '경북', '문경시', 3
    UNION ALL SELECT 'GYEONGBUK_NORTH', '경북', '예천군', 4
    UNION ALL SELECT 'GYEONGBUK_NORTH', '경북', '봉화군', 5
    UNION ALL SELECT 'GYEONGBUK_NORTH', '경북', '의성군', 6
    UNION ALL SELECT 'GYEONGBUK_NORTH', '경북', '청송군', 7
    UNION ALL SELECT 'GYEONGBUK_NORTH', '경북', '영양군', 8
    UNION ALL SELECT 'GYEONGBUK_WEST', '경북', '구미시', 1
    UNION ALL SELECT 'GYEONGBUK_WEST', '경북', '김천시', 2
    UNION ALL SELECT 'GYEONGBUK_WEST', '경북', '상주시', 3
    UNION ALL SELECT 'GYEONGBUK_WEST', '경북', '칠곡군', 4
    UNION ALL SELECT 'ULSAN_ALL', '울산', NULL, 1
    UNION ALL SELECT 'GYEONGNAM_EAST', '경남', '창원시', 1
    UNION ALL SELECT 'GYEONGNAM_EAST', '경남', '김해시', 2
    UNION ALL SELECT 'GYEONGNAM_EAST', '경남', '양산시', 3
    UNION ALL SELECT 'GYEONGNAM_EAST', '경남', '밀양시', 4
    UNION ALL SELECT 'GYEONGNAM_EAST', '경남', '함안군', 5
    UNION ALL SELECT 'GYEONGNAM_EAST', '경남', '창녕군', 6
    UNION ALL SELECT 'GYEONGNAM_EAST', '경남', '의령군', 7
    UNION ALL SELECT 'GYEONGNAM_SOUTH_COAST', '경남', '통영시', 1
    UNION ALL SELECT 'GYEONGNAM_SOUTH_COAST', '경남', '거제시', 2
    UNION ALL SELECT 'GYEONGNAM_SOUTH_COAST', '경남', '고성군', 3
    UNION ALL SELECT 'GYEONGNAM_WEST', '경남', '진주시', 1
    UNION ALL SELECT 'GYEONGNAM_WEST', '경남', '사천시', 2
    UNION ALL SELECT 'GYEONGNAM_WEST', '경남', '남해군', 3
    UNION ALL SELECT 'GYEONGNAM_WEST', '경남', '하동군', 4
    UNION ALL SELECT 'GYEONGNAM_WEST', '경남', '산청군', 5
    UNION ALL SELECT 'GYEONGNAM_WEST', '경남', '함양군', 6
    UNION ALL SELECT 'GYEONGNAM_WEST', '경남', '거창군', 7
    UNION ALL SELECT 'GYEONGNAM_WEST', '경남', '합천군', 8
    UNION ALL SELECT 'GWANGJU_NEARBY', '광주', NULL, 1
    UNION ALL SELECT 'GWANGJU_NEARBY', '전남', '나주시', 2
    UNION ALL SELECT 'GWANGJU_NEARBY', '전남', '담양군', 3
    UNION ALL SELECT 'GWANGJU_NEARBY', '전남', '화순군', 4
    UNION ALL SELECT 'GWANGJU_NEARBY', '전남', '장성군', 5
    UNION ALL SELECT 'GWANGJU_NEARBY', '전남', '함평군', 6
    UNION ALL SELECT 'GWANGJU_NEARBY', '전남', '영광군', 7
    UNION ALL SELECT 'GWANGJU_NEARBY', '전남', '곡성군', 8
    UNION ALL SELECT 'JEONNAM_EAST', '전남', '여수시', 1
    UNION ALL SELECT 'JEONNAM_EAST', '전남', '순천시', 2
    UNION ALL SELECT 'JEONNAM_EAST', '전남', '광양시', 3
    UNION ALL SELECT 'JEONNAM_EAST', '전남', '보성군', 4
    UNION ALL SELECT 'JEONNAM_EAST', '전남', '고흥군', 5
    UNION ALL SELECT 'JEONNAM_EAST', '전남', '구례군', 6
    UNION ALL SELECT 'JEONNAM_SOUTHWEST', '전남', '목포시', 1
    UNION ALL SELECT 'JEONNAM_SOUTHWEST', '전남', '해남군', 2
    UNION ALL SELECT 'JEONNAM_SOUTHWEST', '전남', '강진군', 3
    UNION ALL SELECT 'JEONNAM_SOUTHWEST', '전남', '완도군', 4
    UNION ALL SELECT 'JEONNAM_SOUTHWEST', '전남', '진도군', 5
    UNION ALL SELECT 'JEONNAM_SOUTHWEST', '전남', '무안군', 6
    UNION ALL SELECT 'JEONNAM_SOUTHWEST', '전남', '신안군', 7
    UNION ALL SELECT 'JEONNAM_SOUTHWEST', '전남', '영암군', 8
    UNION ALL SELECT 'JEONNAM_SOUTHWEST', '전남', '장흥군', 9
    UNION ALL SELECT 'JEONBUK_JEONJU', '전북', '전주시', 1
    UNION ALL SELECT 'JEONBUK_JEONJU', '전북', '완주군', 2
    UNION ALL SELECT 'JEONBUK_JEONJU', '전북', '익산시', 3
    UNION ALL SELECT 'JEONBUK_WEST_COAST', '전북', '군산시', 1
    UNION ALL SELECT 'JEONBUK_WEST_COAST', '전북', '김제시', 2
    UNION ALL SELECT 'JEONBUK_WEST_COAST', '전북', '부안군', 3
    UNION ALL SELECT 'JEONBUK_WEST_COAST', '전북', '고창군', 4
    UNION ALL SELECT 'JEONBUK_WEST_COAST', '전북', '정읍시', 5
    UNION ALL SELECT 'JEONBUK_EAST', '전북', '남원시', 1
    UNION ALL SELECT 'JEONBUK_EAST', '전북', '무주군', 2
    UNION ALL SELECT 'JEONBUK_EAST', '전북', '진안군', 3
    UNION ALL SELECT 'JEONBUK_EAST', '전북', '장수군', 4
    UNION ALL SELECT 'JEONBUK_EAST', '전북', '임실군', 5
    UNION ALL SELECT 'JEONBUK_EAST', '전북', '순창군', 6
    UNION ALL SELECT 'JEJU_NORTH', '제주', '제주시', 1
    UNION ALL SELECT 'JEJU_SOUTH', '제주', '서귀포시', 1
) AS seed
JOIN regions AS zone
  ON zone.code = seed.code
 AND zone.type = 'TRAVEL_ZONE';
