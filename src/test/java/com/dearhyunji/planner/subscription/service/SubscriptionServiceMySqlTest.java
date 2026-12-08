package com.dearhyunji.planner.subscription.service;

import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import com.dearhyunji.support.MySqlContainerConfig;

// 구독 서비스 테스트 전부를 실제 MySQL에서 한 번 더 돌린다.
// 구독 행이 없는 플래너의 동시 프리미엄 시작은 MySQL InnoDB에서 갭 잠금 교착으로 끝날 수 있어
// H2의 UNIQUE 위반만으로는 검증하지 않는다.
@Import(MySqlContainerConfig.class)
@TestPropertySource(properties = "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver")
class SubscriptionServiceMySqlTest extends SubscriptionServiceIntegrationTest {
}
