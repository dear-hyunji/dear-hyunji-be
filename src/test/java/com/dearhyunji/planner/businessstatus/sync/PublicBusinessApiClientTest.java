package com.dearhyunji.planner.businessstatus.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.json.JsonMapper;

import com.dearhyunji.planner.businessstatus.domain.PublicBusinessSource;

class PublicBusinessApiClientTest {

    static final String KEY = "ab+c/d==";
    static final LocalDateTime SINCE = LocalDateTime.of(2026, 12, 18, 4, 10);

    final PublicBusinessSyncProperties properties = new PublicBusinessSyncProperties(KEY,
            URI.create("https://apis.example/1741000/"), Map.of(), 0, 0, 0, 0, null, null);

    @Test
    void 서비스_키와_갱신_시점_조건을_값마다_직접_인코딩한다() {
        PublicBusinessApiClient client = new PublicBusinessApiClient(properties, JsonMapper.builder().build(),
                RestClient.builder());

        String uri = client.uri("/general_restaurants/", 2, 100, SINCE).toString();

        assertThat(uri).startsWith("https://apis.example/1741000/general_restaurants/info?")
                .contains("serviceKey=ab%2Bc%2Fd%3D%3D")
                .contains("pageNo=2&numOfRows=100&returnType=json")
                .contains("cond%5BDAT_UPDT_PNT%3A%3AGTE%5D=2026-12-18%2004%3A10%3A00");
    }

    @Test
    void item이_배열이든_하나든_비었든_읽고_실패_코드나_JSON_아닌_응답은_키_없이_알린다() {
        PublicBusinessApiClient client = new PublicBusinessApiClient(properties, JsonMapper.builder().build(),
                RestClient.builder());
        PublicBusinessSource source = PublicBusinessSource.GENERAL_RESTAURANT;

        PublicBusinessApi.Page many = client.parse(source, """
                {"response":{"header":{"resultCode":"00","resultMsg":"NORMAL"},
                 "body":{"totalCount":2,"items":{"item":[{"MNG_NO":"a","CLSBIZ_YMD":""},{"MNG_NO":"b","X":null}]}}}}
                """);
        assertThat(many.totalCount()).isEqualTo(2);
        assertThat(many.items()).containsExactly(Map.of("MNG_NO", "a", "CLSBIZ_YMD", ""), Map.of("MNG_NO", "b", "X", ""));
        assertThat(client.parse(source, """
                {"response":{"body":{"totalCount":1,"items":{"item":{"MNG_NO":"a"}}}}}
                """).items()).containsExactly(Map.of("MNG_NO", "a"));
        assertThat(client.parse(source, """
                {"response":{"header":{"resultCode":"00"},"body":{"totalCount":0,"items":""}}}
                """).items()).isEmpty();

        assertThatThrownBy(() -> client.parse(source, """
                {"response":{"header":{"resultCode":"30","resultMsg":"SERVICE_KEY_IS_NOT_REGISTERED_ERROR"}}}
                """)).isInstanceOf(PublicBusinessApiException.class).hasMessageContaining("30");
        assertThatThrownBy(() -> client.parse(source,
                "<OpenAPI_ServiceResponse><cmmMsgHeader><errMsg>SERVICE ERROR</errMsg></cmmMsgHeader></OpenAPI_ServiceResponse>"))
                .isInstanceOf(PublicBusinessApiException.class)
                .hasMessageContaining("JSON 아닌 응답");
    }

    @Test
    void HTTP_오류_메시지에_요청_주소와_서비스_키가_남지_않는다() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PublicBusinessApiClient client = new PublicBusinessApiClient(properties, JsonMapper.builder().build(), builder);
        server.expect(requestTo(client.uri("general_restaurants", 1, 100, SINCE))).andRespond(withServerError());

        assertThatThrownBy(() -> client.fetch(PublicBusinessSource.GENERAL_RESTAURANT, "general_restaurants", 1, 100,
                SINCE))
                .isInstanceOf(PublicBusinessApiException.class)
                .hasMessage("LOCALDATA_GENERAL_RESTAURANT HTTP 500")
                .hasNoCause();

        server.reset();
        server.expect(requestTo(client.uri("general_restaurants", 1, 100, SINCE))).andRespond(withSuccess("""
                {"response":{"header":{"resultCode":"00"},"body":{"totalCount":1,"items":{"item":[{"MNG_NO":"a"}]}}}}
                """, MediaType.APPLICATION_JSON));
        assertThat(client.fetch(PublicBusinessSource.GENERAL_RESTAURANT, "general_restaurants", 1, 100, SINCE)
                .items()).hasSize(1);
    }
}
