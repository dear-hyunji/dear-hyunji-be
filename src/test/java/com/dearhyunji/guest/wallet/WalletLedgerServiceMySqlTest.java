package com.dearhyunji.guest.wallet;

import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import com.dearhyunji.support.MySqlContainerConfig;

// 원장 테스트 전부(100건 동시 차감 포함)를 실제 MySQL에서 한 번 더 돌린다.
// CONTRIBUTING 규칙: 원장 동시성은 H2만으로 검증하지 않는다.
@Import(MySqlContainerConfig.class)
@TestPropertySource(properties = "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver")
class WalletLedgerServiceMySqlTest extends WalletLedgerServiceTest {
}
