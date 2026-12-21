package com.dearhyunji.planner.businessstatus.sync;

import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.dearhyunji.planner.businessstatus.domain.PublicBusinessSource;
import com.dearhyunji.planner.library.service.PlaceLibraryRecheckService;

/**
 * license-import 프로필로 띄우면 파일 초기 적재만 하고 끝난다. 사용법은 deploy/README.md "인허가데이터 초기 적재".
 * 웹 서버와 스케줄러는 끄고 띄운다(--spring.main.web-application-type=none --app.scheduling.enabled=false).
 *
 * <pre>
 * app.public-business.import.files=GENERAL_RESTAURANT=/data/general.csv,LODGING=/data/lodging.csv
 * app.public-business.import.dry-run=true   # 쓰지 않고 건수·열 매핑만 확인
 * app.public-business.import.charset=MS949  # 비우면 앞부분으로 UTF-8·MS949를 고름
 * app.public-business.import.recheck-library=true  # 적재 뒤 장소함의 기존 장소를 다시 확인(files 없이 이것만 해도 됨)
 * </pre>
 */
@Component
@Profile("license-import")
public class PublicBusinessImportRunner implements ApplicationRunner {

    private final PublicBusinessFileImporter importer;
    private final String files;
    private final boolean dryRun;
    private final String charset;
    private final boolean recheckLibrary;
    private final PlaceLibraryRecheckService recheckService;

    public PublicBusinessImportRunner(PublicBusinessFileImporter importer,
            PlaceLibraryRecheckService recheckService,
            @Value("${app.public-business.import.files:}") String files,
            @Value("${app.public-business.import.dry-run:false}") boolean dryRun,
            @Value("${app.public-business.import.charset:}") String charset,
            @Value("${app.public-business.import.recheck-library:false}") boolean recheckLibrary) {
        this.importer = importer;
        this.files = files;
        this.dryRun = dryRun;
        this.charset = charset;
        this.recheckLibrary = recheckLibrary;
        this.recheckService = recheckService;
    }

    @Override
    public void run(ApplicationArguments args) {
        Charset chosen = charset.isBlank() ? null : Charset.forName(charset.strip());
        if (!recheckLibrary || !files.isBlank()) {
            for (Target target : parse(files)) {
                importer.importFile(target.source(), target.file(), chosen, dryRun);
            }
        }
        if (recheckLibrary) {
            recheckService.recheckActive(dryRun);
        }
    }

    /** "업종=경로" 목록. 업종은 enum 이름(GENERAL_RESTAURANT)이나 저장 값(LOCALDATA_GENERAL_RESTAURANT) 모두 받는다. */
    static List<Target> parse(String files) {
        if (files == null || files.isBlank()) {
            throw new IllegalArgumentException("app.public-business.import.files가 비었음. 예: GENERAL_RESTAURANT=/data/general.csv");
        }
        List<Target> targets = new ArrayList<>();
        for (String entry : files.split(",")) {
            String[] parts = entry.strip().split("=", 2);
            if (parts.length != 2 || parts[1].isBlank()) {
                throw new IllegalArgumentException("업종=경로 형식이 아님: " + entry);
            }
            PublicBusinessSource source = source(parts[0].strip());
            Path file = Path.of(parts[1].strip());
            if (!Files.isReadable(file)) {
                throw new IllegalArgumentException("파일을 읽을 수 없음: " + file);
            }
            targets.add(new Target(source, file));
        }
        return targets;
    }

    private static PublicBusinessSource source(String name) {
        return Arrays.stream(PublicBusinessSource.values())
                .filter(source -> source.name().equals(name) || source.value().equals(name))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("알 수 없는 업종: " + name + ". 가능한 값: "
                        + Arrays.toString(PublicBusinessSource.values())));
    }

    record Target(PublicBusinessSource source, Path file) {
    }
}
