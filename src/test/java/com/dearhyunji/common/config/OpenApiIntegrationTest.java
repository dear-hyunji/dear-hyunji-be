package com.dearhyunji.common.config;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class OpenApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void exposesCommonOpenApiDocumentWithoutLoginInTestProfile() throws Exception {
        mockMvc.perform(get("/v3/api-docs/common"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.info.title").value("Dear Hyunji API"))
                .andExpect(jsonPath("$.info.version").value("v1"))
                .andExpect(jsonPath("$.paths['/api/csrf']").exists())
                .andExpect(jsonPath("$.paths['/api/regions']").exists())
                .andExpect(jsonPath("$.components.securitySchemes.sessionCookie").exists())
                .andExpect(jsonPath("$.components.securitySchemes.csrfHeader").exists());
    }

    @Test
    void documentsNoContentEndpointsAs204() throws Exception {
        mockMvc.perform(get("/v3/api-docs/common"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/csrf'].get.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/csrf'].get.responses['200']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/auth/{provider}/mock-login'].post.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/auth/{provider}/mock-login'].post.responses['200']").doesNotExist());
    }

    @Test
    void exposesGuestAndPlannerOpenApiDocuments() throws Exception {
        mockMvc.perform(get("/v3/api-docs/guest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Dear Hyunji API"))
                .andExpect(jsonPath("$.paths['/api/csrf']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/regions']").doesNotExist());

        mockMvc.perform(get("/v3/api-docs/planner"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Dear Hyunji API"))
                .andExpect(jsonPath("$.paths['/api/planner/me'].get").exists())
                .andExpect(jsonPath("$.paths['/api/planner/me/onboarding'].post").exists())
                .andExpect(jsonPath("$.paths['/api/planner/me/region'].patch").exists())
                .andExpect(jsonPath("$.paths['/api/csrf']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/regions']").doesNotExist());
    }

    @Test
    void listsThreeApiGroupsInSwaggerUiConfiguration() throws Exception {
        mockMvc.perform(get("/v3/api-docs/swagger-config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.urls[*].name",
                        containsInAnyOrder("common", "guest", "planner")));
    }

    @Test
    void exposesSwaggerUiWithoutLoginInTestProfile() throws Exception {
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection());
    }
}
