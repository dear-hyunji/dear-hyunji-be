package com.dearhyunji.devdata;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** local,seed 프로필로 띄우면 시작할 때 한 번 만든다. 이미 있으면 건너뛴다. */
@Component
@Profile("seed & !prod")
public class SeedDataRunner implements ApplicationRunner {

    private final SeedDataGenerator generator;
    private final SeedOptions options;

    public SeedDataRunner(SeedDataGenerator generator,
            @Value("${app.seed.prefix:}") String prefix,
            @Value("${app.seed.planners:12}") int planners,
            @Value("${app.seed.guests:30}") int guests,
            @Value("${app.seed.requests-per-guest:2}") int requestsPerGuest,
            @Value("${app.seed.zones:4}") int zones,
            @Value("${app.seed.random-seed:20261215}") long randomSeed) {
        this.generator = generator;
        this.options = new SeedOptions(prefix, planners, guests, requestsPerGuest, zones, randomSeed);
    }

    @Override
    public void run(ApplicationArguments args) {
        generator.generate(options);
    }
}
