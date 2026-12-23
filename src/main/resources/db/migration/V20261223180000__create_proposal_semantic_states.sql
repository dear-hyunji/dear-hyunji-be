-- 메모리 캐시가 사라지거나 AI 재검증에 실패해도 이미 발견한 충돌은 해결 판정 전까지 보존한다.
-- 원문 입력 대신 해시, 마스킹한 조건과 충돌 사유만 저장한다. 작업본·제출본은 변경하지 않는다.
CREATE TABLE proposal_semantic_states
(
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    planner_id      BIGINT      NOT NULL,
    trip_request_id BIGINT      NOT NULL,
    input_hash      VARCHAR(64) NOT NULL,
    result_json     TEXT        NOT NULL,
    checked_at      DATETIME(6) NOT NULL,
    CONSTRAINT pk_proposal_semantic_states PRIMARY KEY (id),
    CONSTRAINT uk_proposal_semantic_states_planner_request UNIQUE (planner_id, trip_request_id),
    CONSTRAINT fk_proposal_semantic_states_planner FOREIGN KEY (planner_id) REFERENCES planner_profiles (id) ON DELETE CASCADE,
    CONSTRAINT fk_proposal_semantic_states_request FOREIGN KEY (trip_request_id) REFERENCES trip_requests (id) ON DELETE CASCADE
);

-- 과거 CHECK·AI는 미해결 충돌일 수 있다. 새 미검증 제출만 명시하여 점수 보정 시 구분한다.
ALTER TABLE proposal_slots
    ADD COLUMN ai_unchecked BOOLEAN NOT NULL DEFAULT FALSE;
