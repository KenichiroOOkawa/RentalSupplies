package com.example.app.controller;

import com.example.app.dto.BorrowSupplyRequest;
import com.example.app.dto.BorrowSupplyResponse;
import com.example.app.exception.BorrowException;
import com.example.app.service.BorrowService;
import java.time.OffsetDateTime;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BorrowControllerTests {
    private BorrowService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(BorrowService.class);
        mvc = MockMvcBuilders.standaloneSetup(new BorrowController(service))
                .setControllerAdvice(new ApiExceptionHandler()).build();
    }

    @Test
    void successfulBorrowReturns201AndApiFieldsWithJapaneseOffsets() throws Exception {
        OffsetDateTime start = OffsetDateTime.parse("2026-11-14T12:00:00+09:00");
        when(service.borrow(any())).thenReturn(new BorrowSupplyResponse(12, start, start.plusHours(336)));
        mvc.perform(post("/borrowSupply").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"borrowerName\":\"山田 太郎\",\"supplyID\":8}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.loanID").value(12))
                .andExpect(jsonPath("$.borrowStartDate").value("2026-11-14T12:00:00+09:00"))
                .andExpect(jsonPath("$.expectedReturnDate").value("2026-11-28T12:00:00+09:00"));
        verify(service).borrow(new BorrowSupplyRequest("山田 太郎", 8));
    }

    static Stream<Arguments> borrowErrors() {
        return Stream.of(
                Arguments.of(BorrowException.Reason.INVALID_REQUEST, 400, "BORROW_FALLED"),
                Arguments.of(BorrowException.Reason.SUPPLY_NOT_FOUND, 404, "BORROW_FALLED"),
                Arguments.of(BorrowException.Reason.SUPPLY_ALREADY_ON_LOAN, 409, "SUPPLY_ALREADY_ON_LOAN"));
    }

    @ParameterizedTest
    @MethodSource("borrowErrors")
    void businessErrorsUseApiStatusAndCommonBody(BorrowException.Reason reason,
            int expectedStatus, String code) throws Exception {
        when(service.borrow(any())).thenThrow(new BorrowException(reason, "貸出申請エラー"));
        mvc.perform(post("/borrowSupply").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"borrowerName\":\"山田太郎\",\"supplyID\":8}"))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.message").value("貸出申請エラー"));
    }

    @ParameterizedTest
    @MethodSource("unreadableRequests")
    void unreadableBodyUsesBorrowError(String body) throws Exception {
        mvc.perform(post("/borrowSupply").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BORROW_FALLED"));
        verifyNoInteractions(service);
    }

    static Stream<String> unreadableRequests() {
        return Stream.of("{", "", "null", "{\"borrowerName\":\"山田太郎\",\"supplyID\":\"invalid\"}");
    }
}
