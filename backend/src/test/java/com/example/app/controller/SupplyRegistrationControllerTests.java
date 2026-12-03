package com.example.app.controller;

import com.example.app.dto.CategoryResponse;
import com.example.app.dto.RegisterSupplyRequest;
import com.example.app.exception.SupplyRegistrationException;
import com.example.app.service.CategoryService;
import com.example.app.service.SupplyService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static com.example.app.exception.SupplyRegistrationException.Reason.CATEGORY_ALREADY_EXISTS;
import static com.example.app.exception.SupplyRegistrationException.Reason.REGIST_FALLED;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SupplyRegistrationControllerTests {
    private SupplyService supplyService;
    private CategoryService categoryService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        supplyService = mock(SupplyService.class);
        categoryService = mock(CategoryService.class);
        mvc = MockMvcBuilders.standaloneSetup(
                        new SupplyController(supplyService), new CategoryController(categoryService))
                .setControllerAdvice(new ApiExceptionHandler()).build();
    }

    @Test
    void categoriesAreReturnedAsObjects() throws Exception {
        when(categoryService.findAll()).thenReturn(List.of(new CategoryResponse(1, "本")));
        mvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].categoryId").value(1))
                .andExpect(jsonPath("$[0].categoryName").value("本"));
    }

    @Test
    void emptyCategoryListIsReturnedAsEmptyArray() throws Exception {
        when(categoryService.findAll()).thenReturn(List.of());
        mvc.perform(get("/api/categories"))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
    }

    @Test
    void registrationPreservesApiFieldNamesAndStatus() throws Exception {
        when(supplyService.register(any())).thenReturn(12);
        mvc.perform(post("/registSupply").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"supplyName":"本","categoryID":1}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.supplyID").value(12));
        verify(supplyService).register(new RegisterSupplyRequest("本", 1, null));
    }

    @Test
    void invalidInputUsesRegistrationErrorCode() throws Exception {
        when(supplyService.register(any()))
                .thenThrow(new SupplyRegistrationException(REGIST_FALLED, "入力不正"));
        mvc.perform(post("/registSupply").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REGIST_FALLED"))
                .andExpect(jsonPath("$.message").value("入力不正"));
    }

    @Test
    void duplicateCategoryUsesConflictStatus() throws Exception {
        when(supplyService.register(any())).thenThrow(
                new SupplyRegistrationException(CATEGORY_ALREADY_EXISTS, "既存カテゴリを選択してください"));
        mvc.perform(post("/registSupply").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplyName\":\"本\",\"newCategoryName\":\"本\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CATEGORY_ALREADY_EXISTS"));
    }

    @Test
    void malformedJsonUsesRegistrationErrorCode() throws Exception {
        mvc.perform(post("/registSupply").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REGIST_FALLED"));
        verifyNoInteractions(supplyService);
    }

    @Test
    void invalidCategoryIdTypeUsesRegistrationErrorCode() throws Exception {
        mvc.perform(post("/registSupply").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplyName\":\"本\",\"categoryID\":\"invalid\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REGIST_FALLED"));
        verifyNoInteractions(supplyService);
    }
}
