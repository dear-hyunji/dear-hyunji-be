package com.dearhyunji.planner.businessstatus.sync;

import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import com.dearhyunji.support.MySqlContainerConfig;

// 인허가데이터 적재·동기화 테스트를 실제 MySQL에서 한 번 더 돌린다.
// 일괄 INSERT·조건부 UPDATE·IN 목록 조회와 DATETIME(6) 비교는 InnoDB에서 확인해야 한다.
@Import(MySqlContainerConfig.class)
@TestPropertySource(properties = "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver")
class PublicBusinessSyncMySqlTest extends PublicBusinessSyncIntegrationTest {
}
