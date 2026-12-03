package com.dearhyunji.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.mysql.MySQLContainer;

// 잠금·동시성은 H2가 MySQL InnoDB와 다르게 동작할 수 있어서 실제 MySQL로 확인한다.
@TestConfiguration(proxyBeanMethods = false)
public class MySqlContainerConfig {

    @Bean
    @ServiceConnection
    MySQLContainer mySqlContainer() {
        return new MySQLContainer("mysql:8.4.13");
    }
}
