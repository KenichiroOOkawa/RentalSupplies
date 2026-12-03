package com.example.app.controller;

import com.example.app.dto.ModifySupplyRequest;
import com.example.app.dto.ModifySupplyResponse;
import com.example.app.dto.SupplySearchResponse;
import com.example.app.exception.SupplyOperationException;
import com.example.app.service.SupplyService;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static com.example.app.exception.SupplyOperationException.Reason.BAD_REQUEST;
import static com.example.app.exception.SupplyOperationException.Reason.SUPPLY_NOT_FOUND;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SupplySearchModificationControllerTests {
    private SupplyService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(SupplyService.class);
        mvc = MockMvcBuilders.standaloneSetup(new SupplyController(service))
                .setControllerAdvice(new ApiExceptionHandler()).build();
    }

    @Test
    void searchReturnsStatusLoanIdAndJapaneseOffset() throws Exception {
        when(service.search(null, null, null, null)).thenReturn(List.of(
                new SupplySearchResponse(8, "本", 3, "書籍", "ON_LOAN", 9,
                        OffsetDateTime.parse("2026-11-14T19:00:00+09:00"), true)));
        mvc.perform(get("/searchSupply"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].supplyId").value(8))
                .andExpect(jsonPath("$[0].categoryID").value(3))
                .andExpect(jsonPath("$[0].activeLoanId").value(9))
                .andExpect(jsonPath("$[0].status").value("ON_LOAN"))
                .andExpect(jsonPath("$[0].overdue").value(true))
                .andExpect(jsonPath("$[0].dueAt").value("2026-11-14T19:00:00+09:00"));
    }

    @Test
    void bothCategoryParameterSpellingsArePassedToService() throws Exception {
        when(service.search("exact", "本", 3, 3)).thenReturn(List.of());
        mvc.perform(get("/searchSupply").param("nameMatch", "exact").param("supplyName", "本")
                        .param("categoryId", "3").param("categoryID", "3"))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        verify(service).search("exact", "本", 3, 3);
    }

    @Test
    void invalidSearchConditionUsesBadRequest() throws Exception {
        when(service.search("invalid", null, null, null))
                .thenThrow(new SupplyOperationException(BAD_REQUEST, "検索方式が不正です"));
        mvc.perform(get("/searchSupply").param("nameMatch", "invalid"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void invalidCategoryTypeUsesBadRequest() throws Exception {
        mvc.perform(get("/searchSupply").param("categoryID", "invalid"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void modificationUsesApiFieldNames() throws Exception {
        when(service.modify(any())).thenReturn(new ModifySupplyResponse("変更後", 3, 8));
        mvc.perform(put("/modifySupply").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplyName\":\"変更後\",\"categoryID\":3,\"supplyID\":8}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.supplyID").value(8))
                .andExpect(jsonPath("$.categoryID").value(3))
                .andExpect(jsonPath("$.supplyName").value("変更後"));
        verify(service).modify(new ModifySupplyRequest("変更後", 3, 8));
    }

    @Test
    void missingSupplyUses404() throws Exception {
        when(service.modify(any())).thenThrow(new SupplyOperationException(SUPPLY_NOT_FOUND, "備品がありません"));
        mvc.perform(put("/modifySupply").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SUPPLY_NOT_FOUND"));
    }

    @Test
    void malformedModificationUsesSupplyErrorCode() throws Exception {
        mvc.perform(put("/modifySupply").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SUPPLY_FALLED"));
    }
}
