package com.dearhyunji.planner.businessstatus.sync;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvRecordReaderTest {

    @TempDir
    Path dir;

    @Test
    void 큰따옴표_안의_쉼표_줄바꿈_따옴표와_CRLF_빈_줄을_처리한다() throws Exception {
        String csv = "a,b,c\r\n"
                + "\"서울 중구 소공로 63, 지하1층\",\"줄\n바꿈\",\"따옴표 \"\"안\"\"\"\r\n"
                + "\r\n"
                + "x,,z\n"
                + "끝,값,";
        List<List<String>> rows = readAll(CsvRecordReader.of(new StringReader(csv)));

        assertThat(rows).containsExactly(
                List.of("a", "b", "c"),
                List.of("서울 중구 소공로 63, 지하1층", "줄\n바꿈", "따옴표 \"안\""),
                List.of("x", "", "z"),
                List.of("끝", "값", ""));
    }

    @Test
    void 인코딩은_UTF_8이_아니면_MS949로_보고_BOM은_버린다() throws Exception {
        Path utf8 = dir.resolve("utf8.csv");
        Files.write(utf8, ("\uFEFF관리번호,사업장명\n1,카페").getBytes(StandardCharsets.UTF_8));
        Path ms949 = dir.resolve("ms949.csv");
        Files.write(ms949, "관리번호,사업장명\n1,카페".getBytes(CsvRecordReader.MS949));

        try (CsvRecordReader reader = CsvRecordReader.open(utf8, null)) {
            assertThat(reader.charset()).isEqualTo(StandardCharsets.UTF_8);
            assertThat(reader.next()).containsExactly("관리번호", "사업장명");
        }
        try (CsvRecordReader reader = CsvRecordReader.open(ms949, null)) {
            assertThat(reader.charset()).isEqualTo(CsvRecordReader.MS949);
            assertThat(reader.next()).containsExactly("관리번호", "사업장명");
            assertThat(reader.next()).containsExactly("1", "카페");
        }
    }

    private static List<List<String>> readAll(CsvRecordReader reader) throws Exception {
        List<List<String>> rows = new ArrayList<>();
        for (List<String> row = reader.next(); row != null; row = reader.next()) {
            rows.add(row);
        }
        return rows;
    }
}
