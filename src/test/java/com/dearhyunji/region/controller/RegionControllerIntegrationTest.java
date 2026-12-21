package com.dearhyunji.region.controller;

import static org.hamcrest.Matchers.hasSize;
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
class RegionControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void returnsPublicRegionTreeWithStringIds() throws Exception {
        mockMvc.perform(get("/api/regions"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$", hasSize(13)))
                .andExpect(jsonPath("$[0].id").isString())
                .andExpect(jsonPath("$[0].code").value("SEOUL"))
                .andExpect(jsonPath("$[0].name").value("서울"))
                .andExpect(jsonPath("$[0].travelZones", hasSize(4)))
                .andExpect(jsonPath("$[0].travelZones[0].id").isString())
                .andExpect(jsonPath("$[0].travelZones[0].code").value("SEOUL_CENTRAL_NW"))
                .andExpect(jsonPath("$[0].travelZones[0].districts", hasSize(6)))
                .andExpect(jsonPath("$[0].travelZones[0].districts[0]").value("종로구"));
    }
}
