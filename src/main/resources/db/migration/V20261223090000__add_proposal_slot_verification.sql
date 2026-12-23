-- 제출 때 칸 장소의 공공데이터(인허가) 확인 상태를 남긴다. 받은 제안서 상세에서 배지 출처와 따로 "카카오맵 / 영업신고" 확인 여부를 보여 준다.
-- 기존 제출본: 공공데이터 배지(PUBLIC_DATA)는 제출 때 확인된 것이고, 그 밖은 장소함의 지금 값으로 채운다. 장소함에 없는 칸(카카오 직접)은 KAKAO_ONLY.
ALTER TABLE proposal_slots
    ADD COLUMN verification VARCHAR(30) NOT NULL DEFAULT 'KAKAO_ONLY';
ALTER TABLE proposal_slots
    ADD CONSTRAINT chk_proposal_slots_verification CHECK (verification IN ('KAKAO_ONLY', 'PUBLIC_DATA_VERIFIED'));

UPDATE proposal_slots
SET verification = 'PUBLIC_DATA_VERIFIED'
WHERE badge_source = 'PUBLIC_DATA'
   OR library_place_id IN (SELECT id FROM place_library_items WHERE verification_status = 'PUBLIC_DATA_VERIFIED');
