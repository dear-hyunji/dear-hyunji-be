-- Dear Hyunji service travel regions, approved for the MVP on 2026-12-01.
-- These are product-owned travel catchments, not official administrative districts.
-- Split or merge regions through a new migration after this baseline is shared.

INSERT INTO regions (code, type, name, active, display_order)
VALUES
    ('SEOUL', 'REGION_GROUP', '서울', TRUE, 1),
    ('INCHEON', 'REGION_GROUP', '인천', TRUE, 2),
    ('GYEONGGI', 'REGION_GROUP', '경기', TRUE, 3),
    ('GANGWON', 'REGION_GROUP', '강원', TRUE, 4),
    ('DAEJEON_SEJONG_CHUNGNAM', 'REGION_GROUP', '대전·세종·충남', TRUE, 5),
    ('CHUNGBUK', 'REGION_GROUP', '충북', TRUE, 6),
    ('BUSAN', 'REGION_GROUP', '부산', TRUE, 7),
    ('DAEGU_GYEONGBUK', 'REGION_GROUP', '대구·경북', TRUE, 8),
    ('ULSAN', 'REGION_GROUP', '울산', TRUE, 9),
    ('GYEONGNAM', 'REGION_GROUP', '경남', TRUE, 10),
    ('GWANGJU_JEONNAM', 'REGION_GROUP', '광주·전남', TRUE, 11),
    ('JEONBUK', 'REGION_GROUP', '전북', TRUE, 12),
    ('JEJU', 'REGION_GROUP', '제주', TRUE, 13);

INSERT INTO regions (code, type, name, parent_id, active, display_order)
SELECT seed.code,
       'TRAVEL_ZONE',
       seed.name,
       parent.id,
       TRUE,
       seed.display_order
FROM (
    SELECT 'SEOUL_CENTRAL_NW' AS code, '도심·서북권 (종로·용산·마포)' AS name, 'SEOUL' AS parent_code, 1 AS display_order
    UNION ALL SELECT 'SEOUL_NE', '동북권 (성수·건대·북한산)', 'SEOUL', 2
    UNION ALL SELECT 'SEOUL_SW', '서남권 (여의도·마곡·관악)', 'SEOUL', 3
    UNION ALL SELECT 'SEOUL_SE', '동남권 (강남·잠실·강동)', 'SEOUL', 4
    UNION ALL SELECT 'INCHEON_ALL', '인천 전역 (도심·송도·강화·옹진)', 'INCHEON', 1
    UNION ALL SELECT 'GYEONGGI_NORTH', '경기 북부 (고양·파주·의정부·포천)', 'GYEONGGI', 1
    UNION ALL SELECT 'GYEONGGI_EAST', '경기 동부 (남양주·가평·양평·광주)', 'GYEONGGI', 2
    UNION ALL SELECT 'GYEONGGI_SOUTHWEST', '경기 서남부 (부천·안양·안산·시흥)', 'GYEONGGI', 3
    UNION ALL SELECT 'GYEONGGI_SOUTH', '경기 남부 (수원·용인·화성·평택)', 'GYEONGGI', 4
    UNION ALL SELECT 'GANGWON_CHUNCHEON', '춘천·홍천권', 'GANGWON', 1
    UNION ALL SELECT 'GANGWON_WONJU', '원주·평창·정선·영월권', 'GANGWON', 2
    UNION ALL SELECT 'GANGWON_SOKCHO', '속초·고성·양양권', 'GANGWON', 3
    UNION ALL SELECT 'GANGWON_GANGNEUNG', '강릉·동해·삼척·태백권', 'GANGWON', 4
    UNION ALL SELECT 'CHUNGNAM_CENTRAL', '대전·세종·공주권', 'DAEJEON_SEJONG_CHUNGNAM', 1
    UNION ALL SELECT 'CHUNGNAM_NORTH', '천안·아산·당진권', 'DAEJEON_SEJONG_CHUNGNAM', 2
    UNION ALL SELECT 'CHUNGNAM_WEST_COAST', '부여·보령·서산·태안권', 'DAEJEON_SEJONG_CHUNGNAM', 3
    UNION ALL SELECT 'CHUNGBUK_CHEONGJU', '청주·중부권', 'CHUNGBUK', 1
    UNION ALL SELECT 'CHUNGBUK_NORTHEAST', '충주·제천·단양권', 'CHUNGBUK', 2
    UNION ALL SELECT 'BUSAN_ALL', '부산 전역', 'BUSAN', 1
    UNION ALL SELECT 'DAEGU_NEARBY', '대구·경산·청도권', 'DAEGU_GYEONGBUK', 1
    UNION ALL SELECT 'GYEONGBUK_EAST_COAST', '경주·포항·동해안·울릉권', 'DAEGU_GYEONGBUK', 2
    UNION ALL SELECT 'GYEONGBUK_NORTH', '안동·영주·문경권', 'DAEGU_GYEONGBUK', 3
    UNION ALL SELECT 'GYEONGBUK_WEST', '구미·김천·상주권', 'DAEGU_GYEONGBUK', 4
    UNION ALL SELECT 'ULSAN_ALL', '울산 전역', 'ULSAN', 1
    UNION ALL SELECT 'GYEONGNAM_EAST', '창원·김해·양산권', 'GYEONGNAM', 1
    UNION ALL SELECT 'GYEONGNAM_SOUTH_COAST', '통영·거제·고성권', 'GYEONGNAM', 2
    UNION ALL SELECT 'GYEONGNAM_WEST', '진주·사천·남해·지리산권', 'GYEONGNAM', 3
    UNION ALL SELECT 'GWANGJU_NEARBY', '광주·나주·담양권', 'GWANGJU_JEONNAM', 1
    UNION ALL SELECT 'JEONNAM_EAST', '여수·순천·광양·보성권', 'GWANGJU_JEONNAM', 2
    UNION ALL SELECT 'JEONNAM_SOUTHWEST', '목포·해남·강진·완도·진도권', 'GWANGJU_JEONNAM', 3
    UNION ALL SELECT 'JEONBUK_JEONJU', '전주·완주·익산권', 'JEONBUK', 1
    UNION ALL SELECT 'JEONBUK_WEST_COAST', '군산·김제·부안·고창권', 'JEONBUK', 2
    UNION ALL SELECT 'JEONBUK_EAST', '남원·무주·진안·내륙권', 'JEONBUK', 3
    UNION ALL SELECT 'JEJU_NORTH', '제주시권', 'JEJU', 1
    UNION ALL SELECT 'JEJU_SOUTH', '서귀포권', 'JEJU', 2
) AS seed
JOIN regions AS parent
  ON parent.code = seed.parent_code
 AND parent.type = 'REGION_GROUP';
