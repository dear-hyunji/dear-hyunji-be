package com.dearhyunji.common.time;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;

import org.junit.jupiter.api.Test;

class TimeConfigTest {

    @Test
    void clockUsesBusinessTimeZone() {
        Clock clock = new TimeConfig().clock();

        assertThat(clock.getZone()).isEqualTo(TimeConfig.BUSINESS_ZONE);
    }
}
