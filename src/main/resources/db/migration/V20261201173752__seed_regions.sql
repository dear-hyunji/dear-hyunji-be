-- Source: Ministry of the Interior and Safety, Standard Code Management System
-- https://www.code.go.kr/stdcode/regCodeL.do
-- Retrieved: 2026-12-01 (active legal-dong SIDO/SGG codes)
-- Changes to official codes must be applied through a new migration.

INSERT INTO regions (code, type, name, active, display_order)
VALUES
    ('5100000000', 'SIDO', '강원특별자치도', TRUE, 1),
    ('4100000000', 'SIDO', '경기도', TRUE, 2),
    ('4800000000', 'SIDO', '경상남도', TRUE, 3),
    ('4700000000', 'SIDO', '경상북도', TRUE, 4),
    ('2900000000', 'SIDO', '광주광역시', TRUE, 5),
    ('2700000000', 'SIDO', '대구광역시', TRUE, 6),
    ('3000000000', 'SIDO', '대전광역시', TRUE, 7),
    ('2600000000', 'SIDO', '부산광역시', TRUE, 8),
    ('1100000000', 'SIDO', '서울특별시', TRUE, 9),
    ('3600000000', 'SIDO', '세종특별자치시', TRUE, 10),
    ('3100000000', 'SIDO', '울산광역시', TRUE, 11),
    ('2800000000', 'SIDO', '인천광역시', TRUE, 12),
    ('1200000000', 'SIDO', '전남광주통합특별시', TRUE, 13),
    ('4600000000', 'SIDO', '전라남도', TRUE, 14),
    ('5200000000', 'SIDO', '전북특별자치도', TRUE, 15),
    ('5000000000', 'SIDO', '제주특별자치도', TRUE, 16),
    ('4400000000', 'SIDO', '충청남도', TRUE, 17),
    ('4300000000', 'SIDO', '충청북도', TRUE, 18);

INSERT INTO regions (code, type, name, parent_id, active, display_order)
SELECT seed.code,
       'SIGUNGU',
       seed.name,
       parent.id,
       TRUE,
       seed.display_order
FROM (
    SELECT '5115000000' AS code, '강릉시' AS name, '5100000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '5182000000' AS code, '고성군' AS name, '5100000000' AS parent_code, 2 AS display_order
    UNION ALL
    SELECT '5117000000' AS code, '동해시' AS name, '5100000000' AS parent_code, 3 AS display_order
    UNION ALL
    SELECT '5123000000' AS code, '삼척시' AS name, '5100000000' AS parent_code, 4 AS display_order
    UNION ALL
    SELECT '5121000000' AS code, '속초시' AS name, '5100000000' AS parent_code, 5 AS display_order
    UNION ALL
    SELECT '5180000000' AS code, '양구군' AS name, '5100000000' AS parent_code, 6 AS display_order
    UNION ALL
    SELECT '5183000000' AS code, '양양군' AS name, '5100000000' AS parent_code, 7 AS display_order
    UNION ALL
    SELECT '5175000000' AS code, '영월군' AS name, '5100000000' AS parent_code, 8 AS display_order
    UNION ALL
    SELECT '5113000000' AS code, '원주시' AS name, '5100000000' AS parent_code, 9 AS display_order
    UNION ALL
    SELECT '5181000000' AS code, '인제군' AS name, '5100000000' AS parent_code, 10 AS display_order
    UNION ALL
    SELECT '5177000000' AS code, '정선군' AS name, '5100000000' AS parent_code, 11 AS display_order
    UNION ALL
    SELECT '5178000000' AS code, '철원군' AS name, '5100000000' AS parent_code, 12 AS display_order
    UNION ALL
    SELECT '5111000000' AS code, '춘천시' AS name, '5100000000' AS parent_code, 13 AS display_order
    UNION ALL
    SELECT '5119000000' AS code, '태백시' AS name, '5100000000' AS parent_code, 14 AS display_order
    UNION ALL
    SELECT '5176000000' AS code, '평창군' AS name, '5100000000' AS parent_code, 15 AS display_order
    UNION ALL
    SELECT '5172000000' AS code, '홍천군' AS name, '5100000000' AS parent_code, 16 AS display_order
    UNION ALL
    SELECT '5179000000' AS code, '화천군' AS name, '5100000000' AS parent_code, 17 AS display_order
    UNION ALL
    SELECT '5173000000' AS code, '횡성군' AS name, '5100000000' AS parent_code, 18 AS display_order
    UNION ALL
    SELECT '4182000000' AS code, '가평군' AS name, '4100000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '4128000000' AS code, '고양시' AS name, '4100000000' AS parent_code, 2 AS display_order
    UNION ALL
    SELECT '4128100000' AS code, '고양시 덕양구' AS name, '4100000000' AS parent_code, 3 AS display_order
    UNION ALL
    SELECT '4128500000' AS code, '고양시 일산동구' AS name, '4100000000' AS parent_code, 4 AS display_order
    UNION ALL
    SELECT '4128700000' AS code, '고양시 일산서구' AS name, '4100000000' AS parent_code, 5 AS display_order
    UNION ALL
    SELECT '4129000000' AS code, '과천시' AS name, '4100000000' AS parent_code, 6 AS display_order
    UNION ALL
    SELECT '4121000000' AS code, '광명시' AS name, '4100000000' AS parent_code, 7 AS display_order
    UNION ALL
    SELECT '4161000000' AS code, '광주시' AS name, '4100000000' AS parent_code, 8 AS display_order
    UNION ALL
    SELECT '4131000000' AS code, '구리시' AS name, '4100000000' AS parent_code, 9 AS display_order
    UNION ALL
    SELECT '4141000000' AS code, '군포시' AS name, '4100000000' AS parent_code, 10 AS display_order
    UNION ALL
    SELECT '4157000000' AS code, '김포시' AS name, '4100000000' AS parent_code, 11 AS display_order
    UNION ALL
    SELECT '4136000000' AS code, '남양주시' AS name, '4100000000' AS parent_code, 12 AS display_order
    UNION ALL
    SELECT '4125000000' AS code, '동두천시' AS name, '4100000000' AS parent_code, 13 AS display_order
    UNION ALL
    SELECT '4119000000' AS code, '부천시' AS name, '4100000000' AS parent_code, 14 AS display_order
    UNION ALL
    SELECT '4119400000' AS code, '부천시 소사구' AS name, '4100000000' AS parent_code, 15 AS display_order
    UNION ALL
    SELECT '4119600000' AS code, '부천시 오정구' AS name, '4100000000' AS parent_code, 16 AS display_order
    UNION ALL
    SELECT '4119200000' AS code, '부천시 원미구' AS name, '4100000000' AS parent_code, 17 AS display_order
    UNION ALL
    SELECT '4113000000' AS code, '성남시' AS name, '4100000000' AS parent_code, 18 AS display_order
    UNION ALL
    SELECT '4113500000' AS code, '성남시 분당구' AS name, '4100000000' AS parent_code, 19 AS display_order
    UNION ALL
    SELECT '4113100000' AS code, '성남시 수정구' AS name, '4100000000' AS parent_code, 20 AS display_order
    UNION ALL
    SELECT '4113300000' AS code, '성남시 중원구' AS name, '4100000000' AS parent_code, 21 AS display_order
    UNION ALL
    SELECT '4111000000' AS code, '수원시' AS name, '4100000000' AS parent_code, 22 AS display_order
    UNION ALL
    SELECT '4111300000' AS code, '수원시 권선구' AS name, '4100000000' AS parent_code, 23 AS display_order
    UNION ALL
    SELECT '4111700000' AS code, '수원시 영통구' AS name, '4100000000' AS parent_code, 24 AS display_order
    UNION ALL
    SELECT '4111100000' AS code, '수원시 장안구' AS name, '4100000000' AS parent_code, 25 AS display_order
    UNION ALL
    SELECT '4111500000' AS code, '수원시 팔달구' AS name, '4100000000' AS parent_code, 26 AS display_order
    UNION ALL
    SELECT '4139000000' AS code, '시흥시' AS name, '4100000000' AS parent_code, 27 AS display_order
    UNION ALL
    SELECT '4127000000' AS code, '안산시' AS name, '4100000000' AS parent_code, 28 AS display_order
    UNION ALL
    SELECT '4127300000' AS code, '안산시 단원구' AS name, '4100000000' AS parent_code, 29 AS display_order
    UNION ALL
    SELECT '4127100000' AS code, '안산시 상록구' AS name, '4100000000' AS parent_code, 30 AS display_order
    UNION ALL
    SELECT '4155000000' AS code, '안성시' AS name, '4100000000' AS parent_code, 31 AS display_order
    UNION ALL
    SELECT '4117000000' AS code, '안양시' AS name, '4100000000' AS parent_code, 32 AS display_order
    UNION ALL
    SELECT '4117300000' AS code, '안양시 동안구' AS name, '4100000000' AS parent_code, 33 AS display_order
    UNION ALL
    SELECT '4117100000' AS code, '안양시 만안구' AS name, '4100000000' AS parent_code, 34 AS display_order
    UNION ALL
    SELECT '4163000000' AS code, '양주시' AS name, '4100000000' AS parent_code, 35 AS display_order
    UNION ALL
    SELECT '4183000000' AS code, '양평군' AS name, '4100000000' AS parent_code, 36 AS display_order
    UNION ALL
    SELECT '4167000000' AS code, '여주시' AS name, '4100000000' AS parent_code, 37 AS display_order
    UNION ALL
    SELECT '4180000000' AS code, '연천군' AS name, '4100000000' AS parent_code, 38 AS display_order
    UNION ALL
    SELECT '4137000000' AS code, '오산시' AS name, '4100000000' AS parent_code, 39 AS display_order
    UNION ALL
    SELECT '4146000000' AS code, '용인시' AS name, '4100000000' AS parent_code, 40 AS display_order
    UNION ALL
    SELECT '4146300000' AS code, '용인시 기흥구' AS name, '4100000000' AS parent_code, 41 AS display_order
    UNION ALL
    SELECT '4146500000' AS code, '용인시 수지구' AS name, '4100000000' AS parent_code, 42 AS display_order
    UNION ALL
    SELECT '4146100000' AS code, '용인시 처인구' AS name, '4100000000' AS parent_code, 43 AS display_order
    UNION ALL
    SELECT '4143000000' AS code, '의왕시' AS name, '4100000000' AS parent_code, 44 AS display_order
    UNION ALL
    SELECT '4115000000' AS code, '의정부시' AS name, '4100000000' AS parent_code, 45 AS display_order
    UNION ALL
    SELECT '4150000000' AS code, '이천시' AS name, '4100000000' AS parent_code, 46 AS display_order
    UNION ALL
    SELECT '4148000000' AS code, '파주시' AS name, '4100000000' AS parent_code, 47 AS display_order
    UNION ALL
    SELECT '4122000000' AS code, '평택시' AS name, '4100000000' AS parent_code, 48 AS display_order
    UNION ALL
    SELECT '4165000000' AS code, '포천시' AS name, '4100000000' AS parent_code, 49 AS display_order
    UNION ALL
    SELECT '4145000000' AS code, '하남시' AS name, '4100000000' AS parent_code, 50 AS display_order
    UNION ALL
    SELECT '4159000000' AS code, '화성시' AS name, '4100000000' AS parent_code, 51 AS display_order
    UNION ALL
    SELECT '4159700000' AS code, '화성시 동탄구' AS name, '4100000000' AS parent_code, 52 AS display_order
    UNION ALL
    SELECT '4159100000' AS code, '화성시 만세구' AS name, '4100000000' AS parent_code, 53 AS display_order
    UNION ALL
    SELECT '4159500000' AS code, '화성시 병점구' AS name, '4100000000' AS parent_code, 54 AS display_order
    UNION ALL
    SELECT '4159300000' AS code, '화성시 효행구' AS name, '4100000000' AS parent_code, 55 AS display_order
    UNION ALL
    SELECT '4831000000' AS code, '거제시' AS name, '4800000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '4888000000' AS code, '거창군' AS name, '4800000000' AS parent_code, 2 AS display_order
    UNION ALL
    SELECT '4882000000' AS code, '고성군' AS name, '4800000000' AS parent_code, 3 AS display_order
    UNION ALL
    SELECT '4825000000' AS code, '김해시' AS name, '4800000000' AS parent_code, 4 AS display_order
    UNION ALL
    SELECT '4884000000' AS code, '남해군' AS name, '4800000000' AS parent_code, 5 AS display_order
    UNION ALL
    SELECT '4827000000' AS code, '밀양시' AS name, '4800000000' AS parent_code, 6 AS display_order
    UNION ALL
    SELECT '4824000000' AS code, '사천시' AS name, '4800000000' AS parent_code, 7 AS display_order
    UNION ALL
    SELECT '4886000000' AS code, '산청군' AS name, '4800000000' AS parent_code, 8 AS display_order
    UNION ALL
    SELECT '4833000000' AS code, '양산시' AS name, '4800000000' AS parent_code, 9 AS display_order
    UNION ALL
    SELECT '4872000000' AS code, '의령군' AS name, '4800000000' AS parent_code, 10 AS display_order
    UNION ALL
    SELECT '4817000000' AS code, '진주시' AS name, '4800000000' AS parent_code, 11 AS display_order
    UNION ALL
    SELECT '4874000000' AS code, '창녕군' AS name, '4800000000' AS parent_code, 12 AS display_order
    UNION ALL
    SELECT '4812000000' AS code, '창원시' AS name, '4800000000' AS parent_code, 13 AS display_order
    UNION ALL
    SELECT '4812500000' AS code, '창원시 마산합포구' AS name, '4800000000' AS parent_code, 14 AS display_order
    UNION ALL
    SELECT '4812700000' AS code, '창원시 마산회원구' AS name, '4800000000' AS parent_code, 15 AS display_order
    UNION ALL
    SELECT '4812300000' AS code, '창원시 성산구' AS name, '4800000000' AS parent_code, 16 AS display_order
    UNION ALL
    SELECT '4812100000' AS code, '창원시 의창구' AS name, '4800000000' AS parent_code, 17 AS display_order
    UNION ALL
    SELECT '4812900000' AS code, '창원시 진해구' AS name, '4800000000' AS parent_code, 18 AS display_order
    UNION ALL
    SELECT '4822000000' AS code, '통영시' AS name, '4800000000' AS parent_code, 19 AS display_order
    UNION ALL
    SELECT '4885000000' AS code, '하동군' AS name, '4800000000' AS parent_code, 20 AS display_order
    UNION ALL
    SELECT '4873000000' AS code, '함안군' AS name, '4800000000' AS parent_code, 21 AS display_order
    UNION ALL
    SELECT '4887000000' AS code, '함양군' AS name, '4800000000' AS parent_code, 22 AS display_order
    UNION ALL
    SELECT '4889000000' AS code, '합천군' AS name, '4800000000' AS parent_code, 23 AS display_order
    UNION ALL
    SELECT '4729000000' AS code, '경산시' AS name, '4700000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '4713000000' AS code, '경주시' AS name, '4700000000' AS parent_code, 2 AS display_order
    UNION ALL
    SELECT '4783000000' AS code, '고령군' AS name, '4700000000' AS parent_code, 3 AS display_order
    UNION ALL
    SELECT '4719000000' AS code, '구미시' AS name, '4700000000' AS parent_code, 4 AS display_order
    UNION ALL
    SELECT '4715000000' AS code, '김천시' AS name, '4700000000' AS parent_code, 5 AS display_order
    UNION ALL
    SELECT '4728000000' AS code, '문경시' AS name, '4700000000' AS parent_code, 6 AS display_order
    UNION ALL
    SELECT '4792000000' AS code, '봉화군' AS name, '4700000000' AS parent_code, 7 AS display_order
    UNION ALL
    SELECT '4725000000' AS code, '상주시' AS name, '4700000000' AS parent_code, 8 AS display_order
    UNION ALL
    SELECT '4784000000' AS code, '성주군' AS name, '4700000000' AS parent_code, 9 AS display_order
    UNION ALL
    SELECT '4717000000' AS code, '안동시' AS name, '4700000000' AS parent_code, 10 AS display_order
    UNION ALL
    SELECT '4777000000' AS code, '영덕군' AS name, '4700000000' AS parent_code, 11 AS display_order
    UNION ALL
    SELECT '4776000000' AS code, '영양군' AS name, '4700000000' AS parent_code, 12 AS display_order
    UNION ALL
    SELECT '4721000000' AS code, '영주시' AS name, '4700000000' AS parent_code, 13 AS display_order
    UNION ALL
    SELECT '4723000000' AS code, '영천시' AS name, '4700000000' AS parent_code, 14 AS display_order
    UNION ALL
    SELECT '4790000000' AS code, '예천군' AS name, '4700000000' AS parent_code, 15 AS display_order
    UNION ALL
    SELECT '4794000000' AS code, '울릉군' AS name, '4700000000' AS parent_code, 16 AS display_order
    UNION ALL
    SELECT '4793000000' AS code, '울진군' AS name, '4700000000' AS parent_code, 17 AS display_order
    UNION ALL
    SELECT '4773000000' AS code, '의성군' AS name, '4700000000' AS parent_code, 18 AS display_order
    UNION ALL
    SELECT '4782000000' AS code, '청도군' AS name, '4700000000' AS parent_code, 19 AS display_order
    UNION ALL
    SELECT '4775000000' AS code, '청송군' AS name, '4700000000' AS parent_code, 20 AS display_order
    UNION ALL
    SELECT '4785000000' AS code, '칠곡군' AS name, '4700000000' AS parent_code, 21 AS display_order
    UNION ALL
    SELECT '4711000000' AS code, '포항시' AS name, '4700000000' AS parent_code, 22 AS display_order
    UNION ALL
    SELECT '4711100000' AS code, '포항시 남구' AS name, '4700000000' AS parent_code, 23 AS display_order
    UNION ALL
    SELECT '4711300000' AS code, '포항시 북구' AS name, '4700000000' AS parent_code, 24 AS display_order
    UNION ALL
    SELECT '2920000000' AS code, '광산구' AS name, '2900000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '2915500000' AS code, '남구' AS name, '2900000000' AS parent_code, 2 AS display_order
    UNION ALL
    SELECT '2911000000' AS code, '동구' AS name, '2900000000' AS parent_code, 3 AS display_order
    UNION ALL
    SELECT '2917000000' AS code, '북구' AS name, '2900000000' AS parent_code, 4 AS display_order
    UNION ALL
    SELECT '2914000000' AS code, '서구' AS name, '2900000000' AS parent_code, 5 AS display_order
    UNION ALL
    SELECT '2772000000' AS code, '군위군' AS name, '2700000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '2720000000' AS code, '남구' AS name, '2700000000' AS parent_code, 2 AS display_order
    UNION ALL
    SELECT '2729000000' AS code, '달서구' AS name, '2700000000' AS parent_code, 3 AS display_order
    UNION ALL
    SELECT '2771000000' AS code, '달성군' AS name, '2700000000' AS parent_code, 4 AS display_order
    UNION ALL
    SELECT '2714000000' AS code, '동구' AS name, '2700000000' AS parent_code, 5 AS display_order
    UNION ALL
    SELECT '2723000000' AS code, '북구' AS name, '2700000000' AS parent_code, 6 AS display_order
    UNION ALL
    SELECT '2717000000' AS code, '서구' AS name, '2700000000' AS parent_code, 7 AS display_order
    UNION ALL
    SELECT '2726000000' AS code, '수성구' AS name, '2700000000' AS parent_code, 8 AS display_order
    UNION ALL
    SELECT '2711000000' AS code, '중구' AS name, '2700000000' AS parent_code, 9 AS display_order
    UNION ALL
    SELECT '3023000000' AS code, '대덕구' AS name, '3000000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '3011000000' AS code, '동구' AS name, '3000000000' AS parent_code, 2 AS display_order
    UNION ALL
    SELECT '3017000000' AS code, '서구' AS name, '3000000000' AS parent_code, 3 AS display_order
    UNION ALL
    SELECT '3020000000' AS code, '유성구' AS name, '3000000000' AS parent_code, 4 AS display_order
    UNION ALL
    SELECT '3014000000' AS code, '중구' AS name, '3000000000' AS parent_code, 5 AS display_order
    UNION ALL
    SELECT '2644000000' AS code, '강서구' AS name, '2600000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '2641000000' AS code, '금정구' AS name, '2600000000' AS parent_code, 2 AS display_order
    UNION ALL
    SELECT '2671000000' AS code, '기장군' AS name, '2600000000' AS parent_code, 3 AS display_order
    UNION ALL
    SELECT '2629000000' AS code, '남구' AS name, '2600000000' AS parent_code, 4 AS display_order
    UNION ALL
    SELECT '2617000000' AS code, '동구' AS name, '2600000000' AS parent_code, 5 AS display_order
    UNION ALL
    SELECT '2626000000' AS code, '동래구' AS name, '2600000000' AS parent_code, 6 AS display_order
    UNION ALL
    SELECT '2623000000' AS code, '부산진구' AS name, '2600000000' AS parent_code, 7 AS display_order
    UNION ALL
    SELECT '2632000000' AS code, '북구' AS name, '2600000000' AS parent_code, 8 AS display_order
    UNION ALL
    SELECT '2653000000' AS code, '사상구' AS name, '2600000000' AS parent_code, 9 AS display_order
    UNION ALL
    SELECT '2638000000' AS code, '사하구' AS name, '2600000000' AS parent_code, 10 AS display_order
    UNION ALL
    SELECT '2614000000' AS code, '서구' AS name, '2600000000' AS parent_code, 11 AS display_order
    UNION ALL
    SELECT '2650000000' AS code, '수영구' AS name, '2600000000' AS parent_code, 12 AS display_order
    UNION ALL
    SELECT '2647000000' AS code, '연제구' AS name, '2600000000' AS parent_code, 13 AS display_order
    UNION ALL
    SELECT '2620000000' AS code, '영도구' AS name, '2600000000' AS parent_code, 14 AS display_order
    UNION ALL
    SELECT '2611000000' AS code, '중구' AS name, '2600000000' AS parent_code, 15 AS display_order
    UNION ALL
    SELECT '2635000000' AS code, '해운대구' AS name, '2600000000' AS parent_code, 16 AS display_order
    UNION ALL
    SELECT '1168000000' AS code, '강남구' AS name, '1100000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '1174000000' AS code, '강동구' AS name, '1100000000' AS parent_code, 2 AS display_order
    UNION ALL
    SELECT '1130500000' AS code, '강북구' AS name, '1100000000' AS parent_code, 3 AS display_order
    UNION ALL
    SELECT '1150000000' AS code, '강서구' AS name, '1100000000' AS parent_code, 4 AS display_order
    UNION ALL
    SELECT '1162000000' AS code, '관악구' AS name, '1100000000' AS parent_code, 5 AS display_order
    UNION ALL
    SELECT '1121500000' AS code, '광진구' AS name, '1100000000' AS parent_code, 6 AS display_order
    UNION ALL
    SELECT '1153000000' AS code, '구로구' AS name, '1100000000' AS parent_code, 7 AS display_order
    UNION ALL
    SELECT '1154500000' AS code, '금천구' AS name, '1100000000' AS parent_code, 8 AS display_order
    UNION ALL
    SELECT '1135000000' AS code, '노원구' AS name, '1100000000' AS parent_code, 9 AS display_order
    UNION ALL
    SELECT '1132000000' AS code, '도봉구' AS name, '1100000000' AS parent_code, 10 AS display_order
    UNION ALL
    SELECT '1123000000' AS code, '동대문구' AS name, '1100000000' AS parent_code, 11 AS display_order
    UNION ALL
    SELECT '1159000000' AS code, '동작구' AS name, '1100000000' AS parent_code, 12 AS display_order
    UNION ALL
    SELECT '1144000000' AS code, '마포구' AS name, '1100000000' AS parent_code, 13 AS display_order
    UNION ALL
    SELECT '1141000000' AS code, '서대문구' AS name, '1100000000' AS parent_code, 14 AS display_order
    UNION ALL
    SELECT '1165000000' AS code, '서초구' AS name, '1100000000' AS parent_code, 15 AS display_order
    UNION ALL
    SELECT '1120000000' AS code, '성동구' AS name, '1100000000' AS parent_code, 16 AS display_order
    UNION ALL
    SELECT '1129000000' AS code, '성북구' AS name, '1100000000' AS parent_code, 17 AS display_order
    UNION ALL
    SELECT '1171000000' AS code, '송파구' AS name, '1100000000' AS parent_code, 18 AS display_order
    UNION ALL
    SELECT '1147000000' AS code, '양천구' AS name, '1100000000' AS parent_code, 19 AS display_order
    UNION ALL
    SELECT '1156000000' AS code, '영등포구' AS name, '1100000000' AS parent_code, 20 AS display_order
    UNION ALL
    SELECT '1117000000' AS code, '용산구' AS name, '1100000000' AS parent_code, 21 AS display_order
    UNION ALL
    SELECT '1138000000' AS code, '은평구' AS name, '1100000000' AS parent_code, 22 AS display_order
    UNION ALL
    SELECT '1111000000' AS code, '종로구' AS name, '1100000000' AS parent_code, 23 AS display_order
    UNION ALL
    SELECT '1114000000' AS code, '중구' AS name, '1100000000' AS parent_code, 24 AS display_order
    UNION ALL
    SELECT '1126000000' AS code, '중랑구' AS name, '1100000000' AS parent_code, 25 AS display_order
    UNION ALL
    SELECT '3611000000' AS code, '세종특별자치시' AS name, '3600000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '3114000000' AS code, '남구' AS name, '3100000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '3117000000' AS code, '동구' AS name, '3100000000' AS parent_code, 2 AS display_order
    UNION ALL
    SELECT '3120000000' AS code, '북구' AS name, '3100000000' AS parent_code, 3 AS display_order
    UNION ALL
    SELECT '3171000000' AS code, '울주군' AS name, '3100000000' AS parent_code, 4 AS display_order
    UNION ALL
    SELECT '3111000000' AS code, '중구' AS name, '3100000000' AS parent_code, 5 AS display_order
    UNION ALL
    SELECT '2871000000' AS code, '강화군' AS name, '2800000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '2829000000' AS code, '검단구' AS name, '2800000000' AS parent_code, 2 AS display_order
    UNION ALL
    SELECT '2824500000' AS code, '계양구' AS name, '2800000000' AS parent_code, 3 AS display_order
    UNION ALL
    SELECT '2820000000' AS code, '남동구' AS name, '2800000000' AS parent_code, 4 AS display_order
    UNION ALL
    SELECT '2814000000' AS code, '동구' AS name, '2800000000' AS parent_code, 5 AS display_order
    UNION ALL
    SELECT '2817700000' AS code, '미추홀구' AS name, '2800000000' AS parent_code, 6 AS display_order
    UNION ALL
    SELECT '2823700000' AS code, '부평구' AS name, '2800000000' AS parent_code, 7 AS display_order
    UNION ALL
    SELECT '2826000000' AS code, '서구' AS name, '2800000000' AS parent_code, 8 AS display_order
    UNION ALL
    SELECT '2827500000' AS code, '서해구' AS name, '2800000000' AS parent_code, 9 AS display_order
    UNION ALL
    SELECT '2818500000' AS code, '연수구' AS name, '2800000000' AS parent_code, 10 AS display_order
    UNION ALL
    SELECT '2815500000' AS code, '영종구' AS name, '2800000000' AS parent_code, 11 AS display_order
    UNION ALL
    SELECT '2872000000' AS code, '옹진군' AS name, '2800000000' AS parent_code, 12 AS display_order
    UNION ALL
    SELECT '2812500000' AS code, '제물포구' AS name, '2800000000' AS parent_code, 13 AS display_order
    UNION ALL
    SELECT '2811000000' AS code, '중구' AS name, '2800000000' AS parent_code, 14 AS display_order
    UNION ALL
    SELECT '1278000000' AS code, '강진군' AS name, '1200000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '1274000000' AS code, '고흥군' AS name, '1200000000' AS parent_code, 2 AS display_order
    UNION ALL
    SELECT '1272000000' AS code, '곡성군' AS name, '1200000000' AS parent_code, 3 AS display_order
    UNION ALL
    SELECT '1233000000' AS code, '광산구' AS name, '1200000000' AS parent_code, 4 AS display_order
    UNION ALL
    SELECT '1219000000' AS code, '광양시' AS name, '1200000000' AS parent_code, 5 AS display_order
    UNION ALL
    SELECT '1273000000' AS code, '구례군' AS name, '1200000000' AS parent_code, 6 AS display_order
    UNION ALL
    SELECT '1217000000' AS code, '나주시' AS name, '1200000000' AS parent_code, 7 AS display_order
    UNION ALL
    SELECT '1227000000' AS code, '남구' AS name, '1200000000' AS parent_code, 8 AS display_order
    UNION ALL
    SELECT '1271000000' AS code, '담양군' AS name, '1200000000' AS parent_code, 9 AS display_order
    UNION ALL
    SELECT '1221000000' AS code, '동구' AS name, '1200000000' AS parent_code, 10 AS display_order
    UNION ALL
    SELECT '1211000000' AS code, '목포시' AS name, '1200000000' AS parent_code, 11 AS display_order
    UNION ALL
    SELECT '1281000000' AS code, '무안군' AS name, '1200000000' AS parent_code, 12 AS display_order
    UNION ALL
    SELECT '1275000000' AS code, '보성군' AS name, '1200000000' AS parent_code, 13 AS display_order
    UNION ALL
    SELECT '1230000000' AS code, '북구' AS name, '1200000000' AS parent_code, 14 AS display_order
    UNION ALL
    SELECT '1224000000' AS code, '서구' AS name, '1200000000' AS parent_code, 15 AS display_order
    UNION ALL
    SELECT '1215000000' AS code, '순천시' AS name, '1200000000' AS parent_code, 16 AS display_order
    UNION ALL
    SELECT '1287000000' AS code, '신안군' AS name, '1200000000' AS parent_code, 17 AS display_order
    UNION ALL
    SELECT '1213000000' AS code, '여수시' AS name, '1200000000' AS parent_code, 18 AS display_order
    UNION ALL
    SELECT '1283000000' AS code, '영광군' AS name, '1200000000' AS parent_code, 19 AS display_order
    UNION ALL
    SELECT '1280000000' AS code, '영암군' AS name, '1200000000' AS parent_code, 20 AS display_order
    UNION ALL
    SELECT '1285000000' AS code, '완도군' AS name, '1200000000' AS parent_code, 21 AS display_order
    UNION ALL
    SELECT '1284000000' AS code, '장성군' AS name, '1200000000' AS parent_code, 22 AS display_order
    UNION ALL
    SELECT '1277000000' AS code, '장흥군' AS name, '1200000000' AS parent_code, 23 AS display_order
    UNION ALL
    SELECT '1286000000' AS code, '진도군' AS name, '1200000000' AS parent_code, 24 AS display_order
    UNION ALL
    SELECT '1282000000' AS code, '함평군' AS name, '1200000000' AS parent_code, 25 AS display_order
    UNION ALL
    SELECT '1279000000' AS code, '해남군' AS name, '1200000000' AS parent_code, 26 AS display_order
    UNION ALL
    SELECT '1276000000' AS code, '화순군' AS name, '1200000000' AS parent_code, 27 AS display_order
    UNION ALL
    SELECT '4681000000' AS code, '강진군' AS name, '4600000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '4677000000' AS code, '고흥군' AS name, '4600000000' AS parent_code, 2 AS display_order
    UNION ALL
    SELECT '4672000000' AS code, '곡성군' AS name, '4600000000' AS parent_code, 3 AS display_order
    UNION ALL
    SELECT '4623000000' AS code, '광양시' AS name, '4600000000' AS parent_code, 4 AS display_order
    UNION ALL
    SELECT '4673000000' AS code, '구례군' AS name, '4600000000' AS parent_code, 5 AS display_order
    UNION ALL
    SELECT '4617000000' AS code, '나주시' AS name, '4600000000' AS parent_code, 6 AS display_order
    UNION ALL
    SELECT '4671000000' AS code, '담양군' AS name, '4600000000' AS parent_code, 7 AS display_order
    UNION ALL
    SELECT '4611000000' AS code, '목포시' AS name, '4600000000' AS parent_code, 8 AS display_order
    UNION ALL
    SELECT '4684000000' AS code, '무안군' AS name, '4600000000' AS parent_code, 9 AS display_order
    UNION ALL
    SELECT '4678000000' AS code, '보성군' AS name, '4600000000' AS parent_code, 10 AS display_order
    UNION ALL
    SELECT '4615000000' AS code, '순천시' AS name, '4600000000' AS parent_code, 11 AS display_order
    UNION ALL
    SELECT '4691000000' AS code, '신안군' AS name, '4600000000' AS parent_code, 12 AS display_order
    UNION ALL
    SELECT '4613000000' AS code, '여수시' AS name, '4600000000' AS parent_code, 13 AS display_order
    UNION ALL
    SELECT '4687000000' AS code, '영광군' AS name, '4600000000' AS parent_code, 14 AS display_order
    UNION ALL
    SELECT '4683000000' AS code, '영암군' AS name, '4600000000' AS parent_code, 15 AS display_order
    UNION ALL
    SELECT '4689000000' AS code, '완도군' AS name, '4600000000' AS parent_code, 16 AS display_order
    UNION ALL
    SELECT '4688000000' AS code, '장성군' AS name, '4600000000' AS parent_code, 17 AS display_order
    UNION ALL
    SELECT '4680000000' AS code, '장흥군' AS name, '4600000000' AS parent_code, 18 AS display_order
    UNION ALL
    SELECT '4690000000' AS code, '진도군' AS name, '4600000000' AS parent_code, 19 AS display_order
    UNION ALL
    SELECT '4686000000' AS code, '함평군' AS name, '4600000000' AS parent_code, 20 AS display_order
    UNION ALL
    SELECT '4682000000' AS code, '해남군' AS name, '4600000000' AS parent_code, 21 AS display_order
    UNION ALL
    SELECT '4679000000' AS code, '화순군' AS name, '4600000000' AS parent_code, 22 AS display_order
    UNION ALL
    SELECT '5279000000' AS code, '고창군' AS name, '5200000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '5213000000' AS code, '군산시' AS name, '5200000000' AS parent_code, 2 AS display_order
    UNION ALL
    SELECT '5221000000' AS code, '김제시' AS name, '5200000000' AS parent_code, 3 AS display_order
    UNION ALL
    SELECT '5219000000' AS code, '남원시' AS name, '5200000000' AS parent_code, 4 AS display_order
    UNION ALL
    SELECT '5273000000' AS code, '무주군' AS name, '5200000000' AS parent_code, 5 AS display_order
    UNION ALL
    SELECT '5280000000' AS code, '부안군' AS name, '5200000000' AS parent_code, 6 AS display_order
    UNION ALL
    SELECT '5277000000' AS code, '순창군' AS name, '5200000000' AS parent_code, 7 AS display_order
    UNION ALL
    SELECT '5271000000' AS code, '완주군' AS name, '5200000000' AS parent_code, 8 AS display_order
    UNION ALL
    SELECT '5214000000' AS code, '익산시' AS name, '5200000000' AS parent_code, 9 AS display_order
    UNION ALL
    SELECT '5275000000' AS code, '임실군' AS name, '5200000000' AS parent_code, 10 AS display_order
    UNION ALL
    SELECT '5274000000' AS code, '장수군' AS name, '5200000000' AS parent_code, 11 AS display_order
    UNION ALL
    SELECT '5211000000' AS code, '전주시' AS name, '5200000000' AS parent_code, 12 AS display_order
    UNION ALL
    SELECT '5211300000' AS code, '전주시 덕진구' AS name, '5200000000' AS parent_code, 13 AS display_order
    UNION ALL
    SELECT '5211100000' AS code, '전주시 완산구' AS name, '5200000000' AS parent_code, 14 AS display_order
    UNION ALL
    SELECT '5218000000' AS code, '정읍시' AS name, '5200000000' AS parent_code, 15 AS display_order
    UNION ALL
    SELECT '5272000000' AS code, '진안군' AS name, '5200000000' AS parent_code, 16 AS display_order
    UNION ALL
    SELECT '5013000000' AS code, '서귀포시' AS name, '5000000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '5011000000' AS code, '제주시' AS name, '5000000000' AS parent_code, 2 AS display_order
    UNION ALL
    SELECT '4425000000' AS code, '계룡시' AS name, '4400000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '4415000000' AS code, '공주시' AS name, '4400000000' AS parent_code, 2 AS display_order
    UNION ALL
    SELECT '4471000000' AS code, '금산군' AS name, '4400000000' AS parent_code, 3 AS display_order
    UNION ALL
    SELECT '4423000000' AS code, '논산시' AS name, '4400000000' AS parent_code, 4 AS display_order
    UNION ALL
    SELECT '4427000000' AS code, '당진시' AS name, '4400000000' AS parent_code, 5 AS display_order
    UNION ALL
    SELECT '4418000000' AS code, '보령시' AS name, '4400000000' AS parent_code, 6 AS display_order
    UNION ALL
    SELECT '4476000000' AS code, '부여군' AS name, '4400000000' AS parent_code, 7 AS display_order
    UNION ALL
    SELECT '4421000000' AS code, '서산시' AS name, '4400000000' AS parent_code, 8 AS display_order
    UNION ALL
    SELECT '4477000000' AS code, '서천군' AS name, '4400000000' AS parent_code, 9 AS display_order
    UNION ALL
    SELECT '4420000000' AS code, '아산시' AS name, '4400000000' AS parent_code, 10 AS display_order
    UNION ALL
    SELECT '4481000000' AS code, '예산군' AS name, '4400000000' AS parent_code, 11 AS display_order
    UNION ALL
    SELECT '4413000000' AS code, '천안시' AS name, '4400000000' AS parent_code, 12 AS display_order
    UNION ALL
    SELECT '4413100000' AS code, '천안시 동남구' AS name, '4400000000' AS parent_code, 13 AS display_order
    UNION ALL
    SELECT '4413300000' AS code, '천안시 서북구' AS name, '4400000000' AS parent_code, 14 AS display_order
    UNION ALL
    SELECT '4479000000' AS code, '청양군' AS name, '4400000000' AS parent_code, 15 AS display_order
    UNION ALL
    SELECT '4482500000' AS code, '태안군' AS name, '4400000000' AS parent_code, 16 AS display_order
    UNION ALL
    SELECT '4480000000' AS code, '홍성군' AS name, '4400000000' AS parent_code, 17 AS display_order
    UNION ALL
    SELECT '4376000000' AS code, '괴산군' AS name, '4300000000' AS parent_code, 1 AS display_order
    UNION ALL
    SELECT '4380000000' AS code, '단양군' AS name, '4300000000' AS parent_code, 2 AS display_order
    UNION ALL
    SELECT '4372000000' AS code, '보은군' AS name, '4300000000' AS parent_code, 3 AS display_order
    UNION ALL
    SELECT '4374000000' AS code, '영동군' AS name, '4300000000' AS parent_code, 4 AS display_order
    UNION ALL
    SELECT '4373000000' AS code, '옥천군' AS name, '4300000000' AS parent_code, 5 AS display_order
    UNION ALL
    SELECT '4377000000' AS code, '음성군' AS name, '4300000000' AS parent_code, 6 AS display_order
    UNION ALL
    SELECT '4315000000' AS code, '제천시' AS name, '4300000000' AS parent_code, 7 AS display_order
    UNION ALL
    SELECT '4374500000' AS code, '증평군' AS name, '4300000000' AS parent_code, 8 AS display_order
    UNION ALL
    SELECT '4375000000' AS code, '진천군' AS name, '4300000000' AS parent_code, 9 AS display_order
    UNION ALL
    SELECT '4371000000' AS code, '청원군' AS name, '4300000000' AS parent_code, 10 AS display_order
    UNION ALL
    SELECT '4311000000' AS code, '청주시' AS name, '4300000000' AS parent_code, 11 AS display_order
    UNION ALL
    SELECT '4311100000' AS code, '청주시 상당구' AS name, '4300000000' AS parent_code, 12 AS display_order
    UNION ALL
    SELECT '4311200000' AS code, '청주시 서원구' AS name, '4300000000' AS parent_code, 13 AS display_order
    UNION ALL
    SELECT '4311400000' AS code, '청주시 청원구' AS name, '4300000000' AS parent_code, 14 AS display_order
    UNION ALL
    SELECT '4311300000' AS code, '청주시 흥덕구' AS name, '4300000000' AS parent_code, 15 AS display_order
    UNION ALL
    SELECT '4313000000' AS code, '충주시' AS name, '4300000000' AS parent_code, 16 AS display_order
) AS seed
JOIN regions AS parent
  ON parent.code = seed.parent_code
 AND parent.type = 'SIDO';
