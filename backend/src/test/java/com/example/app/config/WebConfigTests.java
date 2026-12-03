package com.example.app.config;

import com.example.app.controller.CategoryController;
import com.example.app.controller.SupplyController;
import com.example.app.service.CategoryService;
import com.example.app.service.SupplyService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(classes = WebConfigTests.TestConfiguration.class)
class WebConfigTests {
    @Autowired
    private WebApplicationContext context;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/categories", "/searchSupply"})
    void allowsGetFromTheScreenOriginWithoutCredentials(String path) throws Exception {
        mvc.perform(get(path).header("Origin", "http://localhost:5500"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5500"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT"})
    void allowsJsonPreflightForFutureWriteRequests(String method) throws Exception {
        String path = method.equals("POST") ? "/registSupply" : "/modifySupply";
        mvc.perform(options(path).header("Origin", "http://localhost:5500")
                        .header("Access-Control-Request-Method", method)
                        .header("Access-Control-Request-Headers", "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5500"))
                .andExpect(header().string("Access-Control-Allow-Methods", containsString(method)))
                .andExpect(header().string("Access-Control-Allow-Headers", "content-type"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://127.0.0.1:5500", "http://localhost:3000", "http://example.com"})
    void rejectsOtherOrigins(String origin) throws Exception {
        mvc.perform(get("/api/categories").header("Origin", origin))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void rejectsAnUnapprovedRequestHeader() throws Exception {
        mvc.perform(options("/registSupply").header("Origin", "http://localhost:5500")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "x-unapproved"))
                .andExpect(status().isForbidden());
    }

    @Configuration
    @EnableWebMvc
    @Import(WebConfig.class)
    static class TestConfiguration {
        @Bean
        CategoryController categoryController() {
            CategoryService service = mock(CategoryService.class);
            when(service.findAll()).thenReturn(List.of());
            return new CategoryController(service);
        }

        @Bean
        SupplyController supplyController() {
            SupplyService service = mock(SupplyService.class);
            when(service.search(null, null, null, null)).thenReturn(List.of());
            return new SupplyController(service);
        }
    }
}
