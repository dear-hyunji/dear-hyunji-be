package com.dearhyunji.planner.proposal.service;

import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import com.dearhyunji.support.MySqlContainerConfig;

/** 영속 검증 상태와 실패 후 제출 차단을 실제 MySQL에서도 확인한다. */
@Import(MySqlContainerConfig.class)
@TestPropertySource(properties = "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver")
class ProposalSemanticCheckMySqlTest extends ProposalSemanticCheckIntegrationTest {
}
