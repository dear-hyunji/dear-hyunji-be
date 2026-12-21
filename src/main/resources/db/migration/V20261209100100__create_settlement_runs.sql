-- 모든 플래너 정산이 실패 없이 끝난 날짜. 배치가 며칠 멈춰도 마지막 완료 다음 날부터 따라잡는 기준이다.
CREATE TABLE settlement_runs
(
    settlement_date DATE        NOT NULL,
    completed_at    DATETIME(6) NOT NULL,
    CONSTRAINT pk_settlement_runs PRIMARY KEY (settlement_date)
);
