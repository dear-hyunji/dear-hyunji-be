-- 요청 반영도 목적 점수에 목적 순위 비중을 반영하면서(1순위를 빼도 만점이던 문제) 옛 계산식으로 매긴 점수를 비운다.
-- 비운 점수는 받은 제안서 목록을 처음 볼 때 새 코드 점수 + AI 자리 중간값 20으로 채운다(ReceivedProposalQueryService).
-- 다시 제출하면 AI 점수까지 새로 매긴다.
UPDATE proposals
SET fit_score = NULL
WHERE fit_score IS NOT NULL;
