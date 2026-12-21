package com.dearhyunji.planner.library.service;

import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import com.dearhyunji.support.MySqlContainerConfig;

// 장소함 서비스 테스트 전부를 실제 MySQL에서 한 번 더 돌린다.
// 300개 용량 잠금(PESSIMISTIC_WRITE) 경합과, UNIQUE 제약 이름으로 DUPLICATE_PLACE를 판정하는 로직은
// H2와 MySQL InnoDB가 다르게 동작할 수 있어 H2만으로 검증하지 않는다.
@Import(MySqlContainerConfig.class)
@TestPropertySource(properties = "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver")
class PlaceLibraryServiceMySqlTest extends PlaceLibraryServiceIntegrationTest {
}
