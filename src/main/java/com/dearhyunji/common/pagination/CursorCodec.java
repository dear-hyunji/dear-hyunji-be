package com.dearhyunji.common.pagination;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import com.dearhyunji.common.exception.ApiException;

// cursor = base64url(본문) + "." + base64url(HMAC-SHA256).
// 본문에 scope(endpoint·sort·filter·사용자)를 같이 넣고 서명한다
// → 다른 조건에서 재사용하거나 값을 고치면 400 INVALID_CURSOR (ADR-0003 §10).
// 프론트는 해석하지 않는 문자열로만 다룬다.
@Component
@EnableConfigurationProperties(CursorProperties.class)
public class CursorCodec {

    private static final String VERSION = "v1";
    private static final String SEPARATOR = "|";
    private static final String ALGORITHM = "HmacSHA256";

    private final SecretKeySpec key;

    public CursorCodec(CursorProperties properties) {
        this.key = new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    // values는 숫자·enum 이름처럼 '|'가 없는 값만 넣는다.
    public String encode(String scope, List<String> values) {
        String body = String.join(SEPARATOR, prepend(VERSION, scope, values));
        byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);
        return base64(bodyBytes) + "." + base64(sign(bodyBytes));
    }

    // scope가 다르거나 서명이 틀리면 전부 같은 오류: 어디가 틀렸는지 알려줄 필요가 없어서.
    public List<String> decode(String cursor, String scope, int valueCount) {
        try {
            String[] parts = cursor.split("\\.", -1);
            if (parts.length != 2) {
                throw invalid();
            }
            byte[] bodyBytes = Base64.getUrlDecoder().decode(parts[0]);
            byte[] signature = Base64.getUrlDecoder().decode(parts[1]);
            // 시간 차로 서명을 추측하지 못하게 상수 시간 비교.
            if (!MessageDigest.isEqual(sign(bodyBytes), signature)) {
                throw invalid();
            }
            List<String> fields = Arrays.asList(new String(bodyBytes, StandardCharsets.UTF_8).split("\\|", -1));
            if (fields.size() != valueCount + 2 || !VERSION.equals(fields.get(0)) || !scope.equals(fields.get(1))) {
                throw invalid();
            }
            return List.copyOf(fields.subList(2, fields.size()));
        } catch (IllegalArgumentException e) {
            throw invalid();
        }
    }

    private byte[] sign(byte[] body) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return mac.doFinal(body);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("cursor signing failed", e);
        }
    }

    private static List<String> prepend(String version, String scope, List<String> values) {
        if (scope.contains(SEPARATOR) || values.stream().anyMatch(v -> v.contains(SEPARATOR))) {
            throw new IllegalArgumentException("cursor values must not contain '|'");
        }
        return java.util.stream.Stream.concat(java.util.stream.Stream.of(version, scope), values.stream()).toList();
    }

    private static String base64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static ApiException invalid() {
        return new ApiException(InvalidCursorErrorCode.INVALID_CURSOR);
    }
}
