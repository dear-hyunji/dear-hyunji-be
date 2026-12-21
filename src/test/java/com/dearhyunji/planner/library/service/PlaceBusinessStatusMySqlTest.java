package com.dearhyunji.planner.library.service;

import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import com.dearhyunji.support.MySqlContainerConfig;

// 후보 조회 JPQL(널 도로명 파라미터, DECIMAL 범위 비교)이 MySQL에서도 같게 동작하는지 한 번 더 돌린다.
@Import(MySqlContainerConfig.class)
@TestPropertySource(properties = "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver")
class PlaceBusinessStatusMySqlTest extends PlaceBusinessStatusIntegrationTest {
}
