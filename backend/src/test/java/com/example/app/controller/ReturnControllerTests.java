package com.example.app.controller;

import com.example.app.dto.ReturnSupplyResponse;
import com.example.app.exception.ReturnException;
import com.example.app.service.ReturnService;
import java.time.OffsetDateTime;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReturnControllerTests {
    private ReturnService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(ReturnService.class);
        mvc = MockMvcBuilders.standaloneSetup(new ReturnController(service))
                .setControllerAdvice(new ApiExceptionHandler()).build();
    }

    @Test
    void returnNeedsOnlyPathIdAndReturns200WithJapaneseDate() throws Exception {
        OffsetDateTime returnedAt = OffsetDateTime.parse("2026-11-15T10:00:00.123456+09:00");
        when(service.returnLoan(8)).thenReturn(new ReturnSupplyResponse(8, returnedAt));
        mvc.perform(put("/api/loans/8/return"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loanID").value(8))
                .andExpect(jsonPath("$.returnDate").value("2026-11-15T10:00:00.123456+09:00"));
        verify(service).returnLoan(8);
    }

    @Test
    void suppliedBodyDoesNotChangeThePathTarget() throws Exception {
        when(service.returnLoan(8)).thenReturn(new ReturnSupplyResponse(8,
                OffsetDateTime.parse("2026-11-15T10:00:00+09:00")));
        mvc.perform(put("/api/loans/8/return").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanID\":99}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.loanID").value(8));
        verify(service).returnLoan(8);
    }

    static Stream<Arguments> returnErrors() {
        return Stream.of(
                Arguments.of(ReturnException.Reason.BAD_REQUEST, 400),
                Arguments.of(ReturnException.Reason.LOAN_NOT_FOUND, 404),
                Arguments.of(ReturnException.Reason.LOAN_ALREADY_RETURNED, 409));
    }

    @ParameterizedTest
    @MethodSource("returnErrors")
    void returnErrorsUseApiCodesAndStatuses(ReturnException.Reason reason, int expectedStatus) throws Exception {
        when(service.returnLoan(8)).thenThrow(new ReturnException(reason, "返却処理エラー"));
        mvc.perform(put("/api/loans/8/return"))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.code").value(reason.name()))
                .andExpect(jsonPath("$.message").value("返却処理エラー"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"invalid", "2147483648"})
    void invalidPathIdUsesBadRequest(String loanId) throws Exception {
        mvc.perform(put("/api/loans/" + loanId + "/return"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        verifyNoInteractions(service);
    }
}
