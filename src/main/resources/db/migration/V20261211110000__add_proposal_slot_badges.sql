-- 제출 때 칸별 검증 결과(배지)를 남긴다. 제안서 목록의 검증 통과·확인 필요 수와 상세 칸 배지에 쓴다.
-- 기존 제출본은 위반 없이 제출됐으므로 PASS·RULE(플래너 확인 운영 정보)로 채운다.
ALTER TABLE proposal_slots
    ADD COLUMN badge_kind VARCHAR(20) NOT NULL DEFAULT 'PASS';
ALTER TABLE proposal_slots
    ADD COLUMN badge_source VARCHAR(20) NOT NULL DEFAULT 'RULE';
ALTER TABLE proposal_slots
    ADD CONSTRAINT chk_proposal_slots_badge_kind CHECK (badge_kind IN ('PASS', 'CHECK'));
ALTER TABLE proposal_slots
    ADD CONSTRAINT chk_proposal_slots_badge_source CHECK (badge_source IN ('PUBLIC_DATA', 'AI', 'RULE'));
