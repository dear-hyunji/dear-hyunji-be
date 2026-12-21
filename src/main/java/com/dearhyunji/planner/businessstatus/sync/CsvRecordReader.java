package com.dearhyunji.planner.businessstatus.sync;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CoderResult;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 큰 CSV를 한 행씩 읽는다(RFC 4180: 큰따옴표로 감싼 값 안의 쉼표·줄바꿈, ""는 큰따옴표 하나).
 * 공공데이터 파일은 UTF-8이거나 EUC-KR(MS949)이라 앞부분으로 인코딩을 고르고, 맨 앞 BOM은 버린다.
 */
final class CsvRecordReader implements Closeable {

    private static final int SNIFF_BYTES = 1 << 20;
    static final Charset MS949 = Charset.forName("MS949");

    private final Reader reader;
    private final Charset charset;

    private CsvRecordReader(Reader reader, Charset charset) {
        this.reader = reader;
        this.charset = charset;
    }

    static CsvRecordReader open(Path file, Charset charset) throws IOException {
        Charset chosen = charset != null ? charset : detect(file);
        BufferedReader reader = Files.newBufferedReader(file, chosen);
        reader.mark(1);
        if (reader.read() != '\uFEFF') {
            reader.reset();
        }
        return new CsvRecordReader(reader, chosen);
    }

    static CsvRecordReader of(Reader reader) {
        return new CsvRecordReader(new BufferedReader(reader), StandardCharsets.UTF_8);
    }

    Charset charset() {
        return charset;
    }

    /** 앞 1MB가 올바른 UTF-8이면 UTF-8, 아니면 MS949. */
    static Charset detect(Path file) throws IOException {
        byte[] head;
        try (InputStream in = Files.newInputStream(file)) {
            head = in.readNBytes(SNIFF_BYTES);
        }
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        CharBuffer out = CharBuffer.allocate(head.length + 1);
        // 끝에서 잘린 다중 바이트 문자는 오류로 보지 않도록 endOfInput=false로 디코딩한다.
        CoderResult result = decoder.decode(ByteBuffer.wrap(head), out, false);
        return result.isError() ? MS949 : StandardCharsets.UTF_8;
    }

    /** 다음 행의 값들. 파일 끝이면 null. 빈 줄은 건너뛴다. */
    List<String> next() throws IOException {
        while (true) {
            List<String> record = readRecord();
            if (record == null) {
                return null;
            }
            if (!(record.size() == 1 && record.getFirst().isEmpty())) {
                return record;
            }
        }
    }

    private List<String> readRecord() throws IOException {
        int c = reader.read();
        if (c == -1) {
            return null;
        }
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        while (true) {
            if (c == -1) {
                fields.add(field.toString());
                return fields;
            }
            if (quoted) {
                if (c == '"') {
                    reader.mark(1);
                    int peek = reader.read();
                    if (peek == '"') {
                        field.append('"');
                    } else {
                        quoted = false;
                        if (peek != -1) {
                            reader.reset();
                        }
                    }
                } else {
                    field.append((char) c);
                }
            } else if (c == '"' && field.isEmpty()) {
                quoted = true;
            } else if (c == ',') {
                fields.add(field.toString());
                field.setLength(0);
            } else if (c == '\n') {
                fields.add(field.toString());
                return fields;
            } else if (c != '\r') {
                field.append((char) c);
            }
            c = reader.read();
        }
    }

    @Override
    public void close() throws IOException {
        reader.close();
    }
}
