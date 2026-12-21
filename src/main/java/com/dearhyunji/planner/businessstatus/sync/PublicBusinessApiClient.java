package com.dearhyunji.planner.businessstatus.sync;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import com.dearhyunji.planner.businessstatus.domain.PublicBusinessSource;

/**
 * 행정안전부 지방행정 인허가데이터 Open API (ADR-0006 "실제 호출로 확인한 것").
 * {baseUrl}/{업종 경로}/info?serviceKey&pageNo&numOfRows&returnType=json&cond[DAT_UPDT_PNT::GTE]=yyyyMMddHHmmss
 * 갱신 시점 조건 값은 숫자만 붙여 쓴다. 응답의 DAT_UPDT_PNT 형식(yyyy-MM-dd HH:mm:ss)으로 보내면 날짜와 상관없이 같은 건수가 와서
 * 걸러지지 않는다(2026-12-21 실제 호출로 확인).
 * 서비스 키에는 '+'·'/'·'='가 들어 있어 RestClient의 URI 템플릿 인코딩에 맡기지 않고 값을 직접 인코딩한다.
 */
@Component
public class PublicBusinessApiClient implements PublicBusinessApi {

    static final DateTimeFormatter UPDATED_SINCE = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final PublicBusinessSyncProperties properties;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    @Autowired
    public PublicBusinessApiClient(PublicBusinessSyncProperties properties, ObjectMapper objectMapper) {
        this(properties, objectMapper, configuredBuilder(properties));
    }

    PublicBusinessApiClient(PublicBusinessSyncProperties properties, ObjectMapper objectMapper,
            RestClient.Builder builder) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.restClient = builder.build();
    }

    private static RestClient.Builder configuredBuilder(PublicBusinessSyncProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());
        return RestClient.builder().requestFactory(requestFactory);
    }

    @Override
    public Page fetch(PublicBusinessSource source, String path, int pageNo, int pageSize,
            LocalDateTime updatedSince) {
        String body;
        try {
            body = restClient.get().uri(uri(path, pageNo, pageSize, updatedSince)).retrieve().body(String.class);
        } catch (RestClientResponseException failed) {
            throw new PublicBusinessApiException(source.value() + " HTTP " + failed.getStatusCode().value());
        } catch (ResourceAccessException failed) {
            throw new PublicBusinessApiException(source.value() + " 연결 실패·시간 초과");
        } catch (RuntimeException failed) {
            throw new PublicBusinessApiException(source.value() + " 호출 실패 " + failed.getClass().getSimpleName());
        }
        return parse(source, body);
    }

    URI uri(String path, int pageNo, int pageSize, LocalDateTime updatedSince) {
        String base = properties.baseUrl().toString().replaceAll("/+$", "");
        String query = "serviceKey=" + encode(properties.serviceKey())
                + "&pageNo=" + pageNo
                + "&numOfRows=" + pageSize
                + "&returnType=json"
                + "&" + encode("cond[DAT_UPDT_PNT::GTE]") + "=" + encode(UPDATED_SINCE.format(updatedSince));
        return URI.create(base + "/" + path.replaceAll("^/+|/+$", "") + "/info?" + query);
    }

    Page parse(PublicBusinessSource source, String body) {
        JsonNode root;
        try {
            root = body == null ? null : objectMapper.readTree(body);
        } catch (JacksonException notJson) {
            // 인증 실패 등은 XML(OpenAPI_ServiceResponse)로 온다. 키가 담기지 않는 앞부분만 남긴다.
            throw new PublicBusinessApiException(source.value() + " JSON 아닌 응답: " + head(body));
        }
        JsonNode response = root == null ? null : root.path("response");
        if (response == null || response.isMissingNode()) {
            throw new PublicBusinessApiException(source.value() + " 응답 형식 다름: " + head(body));
        }
        JsonNode header = response.path("header");
        String resultCode = header.path("resultCode").asString("");
        if (!resultCode.isEmpty() && !resultCode.equals("00") && !resultCode.equals("0")) {
            throw new PublicBusinessApiException(source.value() + " 결과 코드 " + resultCode + " "
                    + header.path("resultMsg").asString(""));
        }
        JsonNode body0 = response.path("body");
        int totalCount = body0.path("totalCount").asInt(0);
        JsonNode item = body0.path("items").path("item");
        List<Map<String, String>> items = new ArrayList<>();
        if (item.isArray()) {
            item.forEach(node -> items.add(fields(node)));
        } else if (item.isObject()) {
            items.add(fields(item));
        }
        return new Page(totalCount, items);
    }

    private static Map<String, String> fields(JsonNode node) {
        Map<String, String> fields = new LinkedHashMap<>();
        node.properties().forEach(entry -> fields.put(entry.getKey(),
                entry.getValue().isNull() ? "" : entry.getValue().asString("")));
        return fields;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String head(String body) {
        if (body == null) {
            return "(빈 응답)";
        }
        String flat = body.replaceAll("\\s+", " ").strip();
        return flat.length() <= 200 ? flat : flat.substring(0, 200);
    }
}
