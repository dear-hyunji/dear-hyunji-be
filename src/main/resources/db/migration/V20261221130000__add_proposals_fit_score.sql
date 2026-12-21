-- 받은 제안서 맞춤순 점수(0~100). 제출(다시 제출 포함) 때 매긴다.
-- 이 컬럼이 생기기 전에 제출한 제안서는 NULL이고, 여행자가 받은 제안서 목록을 처음 볼 때 코드 점수로 채운다.
ALTER TABLE proposals
    ADD COLUMN fit_score INT NULL;
