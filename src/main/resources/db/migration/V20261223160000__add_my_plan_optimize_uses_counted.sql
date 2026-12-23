-- 세지 않는 동선 최적화 응답(AI를 못 쓴 정렬·AI가 같은 순서를 돌려줌·캐시·칸 2개 미만)도 같은 Idempotency-Key 재요청에
-- 처음 응답을 돌려주도록 남긴다. 무료 횟수는 counted = TRUE만 센다. 기존 행은 모두 AI가 순서를 바꿔 짠 기록이라 TRUE.
ALTER TABLE my_plan_optimize_uses
    ADD COLUMN counted BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE my_plan_optimize_uses
    ADD CONSTRAINT chk_my_plan_optimize_uses_counted CHECK (counted = TRUE OR stamps = 0);
