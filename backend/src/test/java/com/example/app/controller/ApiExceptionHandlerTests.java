package com.example.app.controller;

import com.example.app.dto.ApiError;
import com.example.app.dto.RegisterSupplyRequest;
import com.example.app.mapper.CategoryMapper;
import com.example.app.mapper.SupplyMapper;
import com.example.app.service.SupplyService;
import com.example.app.validation.ValidationSupport;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ApiExceptionHandlerTests {
    @RegisterExtension
    static final ValidationSupport validation = new ValidationSupport();

    @RestController
    static class TestController {
        @GetMapping("/test")
        int test(@RequestParam("value") int value) {
            return value;
        }

        @PostMapping("/test")
        RegisterSupplyRequest body(@RequestBody RegisterSupplyRequest request) {
            return request;
        }
    }

    @Test
    void invalidInputUsesCommonErrorBody() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new TestController())
                .setControllerAdvice(new ApiExceptionHandler()).build();
        String body = mvc.perform(get("/test").param("value", "invalid"))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        org.junit.jupiter.api.Assertions.assertTrue(body.contains("\"code\":\"BAD_REQUEST\""));
        org.junit.jupiter.api.Assertions.assertTrue(body.contains("\"message\":"));
    }

    @Test
    void unexpectedFailureDoesNotExposeExceptionMessage() {
        var response = new ApiExceptionHandler()
                .handleUnexpectedException(new IllegalStateException("internal detail"));
        assertEquals(500, response.getStatusCode().value());
        assertEquals(new ApiError("INTERNAL_SERVER_ERROR", "サーバーでエラーが発生しました"),
                response.getBody());
    }

    @Test
    void malformedJsonOutsideSupplyAndBorrowUsesCommonErrorBody() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new TestController())
                .setControllerAdvice(new ApiExceptionHandler()).build();
        mvc.perform(post("/test").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.message").value("リクエストを処理できませんでした"));
    }

    @Test
    void beanValidationFailureInServiceIsHandledByAdvice() throws Exception {
        CategoryMapper categoryMapper = mock(CategoryMapper.class);
        SupplyMapper supplyMapper = mock(SupplyMapper.class);
        var service = new SupplyService(categoryMapper, supplyMapper, Clock.systemUTC(),
                validation.inputValidator());
        var mvc = MockMvcBuilders.standaloneSetup(new SupplyController(service))
                .setControllerAdvice(new ApiExceptionHandler()).build();
        mvc.perform(post("/registSupply").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplyName\":\"　\",\"categoryID\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REGIST_FALLED"))
                .andExpect(jsonPath("$.message").value("備品名を入力してください"));
        verifyNoInteractions(categoryMapper, supplyMapper);
    }
}
