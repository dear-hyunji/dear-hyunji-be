package com.dearhyunji.planner.proposal.service;

import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import com.dearhyunji.support.MySqlContainerConfig;

// 제안서 서비스 테스트 전부를 실제 MySQL에서 한 번 더 돌린다.
// 제출·의뢰서 수정의 행 잠금 순서와 LONGTEXT 작업본, FK RESTRICT는 InnoDB에서 확인해야 한다.
@Import(MySqlContainerConfig.class)
@TestPropertySource(properties = "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver")
class ProposalServiceMySqlTest extends ProposalServiceIntegrationTest {
}
