-- 여행자가 제안서 상세를 처음 연 시각. 받은 제안서 목록의 안 읽음 표시에 쓴다.
CREATE TABLE proposal_reads
(
    guest_profile_id BIGINT      NOT NULL,
    proposal_id      BIGINT      NOT NULL,
    read_at          DATETIME(6) NOT NULL,
    CONSTRAINT pk_proposal_reads PRIMARY KEY (guest_profile_id, proposal_id),
    CONSTRAINT fk_proposal_reads_guest_profile FOREIGN KEY (guest_profile_id) REFERENCES guest_profiles (id),
    CONSTRAINT fk_proposal_reads_proposal FOREIGN KEY (proposal_id) REFERENCES proposals (id)
);
