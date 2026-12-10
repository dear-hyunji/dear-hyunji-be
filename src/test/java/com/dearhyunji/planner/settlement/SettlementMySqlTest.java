package com.dearhyunji.planner.settlement;

import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import com.dearhyunji.support.MySqlContainerConfig;

// 생성자 표현식 집계(sum·case)와 CHECK 제약이 MySQL에서도 같게 동작하는지 한 번 더 돌린다.
@Import(MySqlContainerConfig.class)
@TestPropertySource(properties = "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver")
class SettlementMySqlTest extends SettlementIntegrationTest {
}
