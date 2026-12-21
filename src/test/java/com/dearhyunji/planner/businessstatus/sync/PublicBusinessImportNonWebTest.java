package com.dearhyunji.planner.businessstatus.sync;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;

import com.dearhyunji.DearHyunjiApplication;

/**
 * 서버 적재 명령(deploy/README.md 8번)과 같은 방식으로 웹 서버 없이 license-import 프로필을 띄운다.
 * 웹 전용 빈(HttpSecurity 등)에 기대는 설정이 있으면 여기서 기동이 실패한다.
 */
class PublicBusinessImportNonWebTest {

    @TempDir
    Path dir;

    @Test
    void 웹_서버_없이_license_import_프로필로_떠서_dry_run_적재와_장소함_재확인을_하고_끝난다() throws Exception {
        Path file = dir.resolve("lodging.csv");
        Files.writeString(file, String.join("\n",
                "MNG_NO,OPN_ATMY_GRP_CD,BPLC_NM,ROAD_NM_ADDR,SALS_STTS_CD,SALS_STTS_NM,DAT_UPDT_PNT",
                "non-web-1,3000000,소공 여관,서울특별시 중구 소공로 63,01,영업/정상,2026-12-10 09:00:00"));

        SpringApplication app = new SpringApplication(DearHyunjiApplication.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        try (ConfigurableApplicationContext context = app.run(
                "--spring.profiles.active=test,license-import",
                "--app.scheduling.enabled=false",
                "--app.public-business.import.dry-run=true",
                "--app.public-business.import.recheck-library=true",
                "--app.public-business.import.files=LODGING=" + file)) {
            assertThat(context.isActive()).isTrue();
            assertThat(context.getBean(PublicBusinessImportRunner.class)).isNotNull();
        }
    }
}
