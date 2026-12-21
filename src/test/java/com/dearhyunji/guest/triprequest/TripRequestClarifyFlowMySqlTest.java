package com.dearhyunji.guest.triprequest;

import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import com.dearhyunji.support.MySqlContainerConfig;

@Import(MySqlContainerConfig.class)
@TestPropertySource(properties = "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver")
class TripRequestClarifyFlowMySqlTest extends TripRequestClarifyFlowTest {
}
