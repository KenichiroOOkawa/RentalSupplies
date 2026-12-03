package com.example.app.controller;

import com.example.app.dto.RentalHistoryItem;
import com.example.app.dto.RentalHistoryRequest;
import com.example.app.dto.RentalHistoryResponse;
import com.example.app.exception.SupplyOperationException;
import com.example.app.service.RentalHistoryService;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static com.example.app.exception.SupplyOperationException.Reason.BAD_REQUEST;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RentalHistoryControllerTests {
    private RentalHistoryService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(RentalHistoryService.class);
        mvc = MockMvcBuilders.standaloneSetup(new RentalHistoryController(service))
                .setControllerAdvice(new ApiExceptionHandler()).build();
    }

    @Test
    void noConditionsReturnsItemsAndHasNextEvenWhenEmpty() throws Exception {
        when(service.search(any())).thenReturn(new RentalHistoryResponse(List.of(), false));
        mvc.perform(get("/rentalLog"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.hasNext").value(false));
        verify(service).search(new RentalHistoryRequest(null, null, null, null, null, null, null, null, null));
    }

    @Test
    void allConditionsArePassedToService() throws Exception {
        when(service.search(any())).thenReturn(new RentalHistoryResponse(List.of(), false));
        mvc.perform(get("/rentalLog").param("supplyID", "8").param("supplyName", "本")
                        .param("borrowerName", "山田 太郎").param("borrowedFrom", "2026-11-01")
                        .param("borrowedTo", "2026-11-15").param("returnedFrom", "2026-11-10")
                        .param("returnedTo", "2026-11-15").param("status", "RETURNED").param("page", "2"))
                .andExpect(status().isOk());
        verify(service).search(new RentalHistoryRequest(8, "本", "山田 太郎", "2026-11-01", "2026-11-15",
                "2026-11-10", "2026-11-15", "RETURNED", 2));
    }

    @Test
    void responseUsesApiFieldNamesJapaneseDateAndNullReturnDate() throws Exception {
        var item = new RentalHistoryItem(12, 8, "本", "山田太郎",
                OffsetDateTime.parse("2026-11-15T10:00:00+09:00"), "ON_LOAN", null);
        when(service.search(any())).thenReturn(new RentalHistoryResponse(List.of(item), true));
        mvc.perform(get("/rentalLog"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.items[0].loanID").value(12))
                .andExpect(jsonPath("$.items[0].supplyId").value(8))
                .andExpect(jsonPath("$.items[0].borrowerName").value("山田太郎"))
                .andExpect(jsonPath("$.items[0].borrow_at").value("2026-11-15T10:00:00+09:00"))
                .andExpect(jsonPath("$.items[0].return_at").value((Object) null));
    }

    @Test
    void invalidBusinessConditionUsesBadRequest() throws Exception {
        when(service.search(any())).thenThrow(new SupplyOperationException(BAD_REQUEST, "日付が不正です"));
        mvc.perform(get("/rentalLog").param("borrowedFrom", "invalid"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void nonIntegerPageUsesBadRequest() throws Exception {
        mvc.perform(get("/rentalLog").param("page", "invalid"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }
}
