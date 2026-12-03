package com.example.app.service;

import com.example.app.validation.ValidationSupport;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.example.app.entity.RentalLog;
import com.example.app.exception.ReturnException;
import com.example.app.mapper.RentalLogMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import static com.example.app.exception.ReturnException.Reason.BAD_REQUEST;
import static com.example.app.exception.ReturnException.Reason.LOAN_ALREADY_RETURNED;
import static com.example.app.exception.ReturnException.Reason.LOAN_NOT_FOUND;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReturnServiceTests {
    @RegisterExtension
    static final ValidationSupport validation = new ValidationSupport();
    private static final Instant NOW = Instant.parse("2026-11-15T01:00:00.123456789Z");
    @Mock
    private RentalLogMapper rentalLogMapper;
    private ReturnService service;

    @BeforeEach
    void setUp() {
        service = new ReturnService(rentalLogMapper, Clock.fixed(NOW, ZoneOffset.UTC), validation.inputValidator());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {0, -1})
    void invalidLoanIdIsRejectedBeforeDatabaseAccess(Integer loanId) {
        var exception = assertThrows(ReturnException.class, new Executable() {
            @Override
            public void execute() {
                service.returnLoan(loanId);
            }
        });
        assertEquals(BAD_REQUEST, exception.getReason());
        verifyNoInteractions(rentalLogMapper);
    }

    @Test
    void returnUsesLockedLoanAndRecordsMicrosecondsWithJapaneseResponseOffset() {
        when(rentalLogMapper.findByIdForUpdate(8)).thenReturn(new RentalLog());
        when(rentalLogMapper.updateReturnAt(eq(8), any())).thenReturn(1);
        var response = service.returnLoan(8);
        var captor = ArgumentCaptor.forClass(OffsetDateTime.class);
        verify(rentalLogMapper).updateReturnAt(eq(8), captor.capture());
        assertEquals(NOW.truncatedTo(ChronoUnit.MICROS), captor.getValue().toInstant());
        assertEquals(ZoneOffset.UTC, captor.getValue().getOffset());
        assertEquals(8, response.loanID());
        assertEquals(captor.getValue().toInstant(), response.returnDate().toInstant());
        assertEquals(ZoneOffset.ofHours(9), response.returnDate().getOffset());
    }

    @Test
    void missingLoanIsNotUpdated() {
        when(rentalLogMapper.findByIdForUpdate(8)).thenReturn(null);
        var exception = assertThrows(ReturnException.class, new Executable() {
            @Override
            public void execute() {
                service.returnLoan(8);
            }
        });
        assertEquals(LOAN_NOT_FOUND, exception.getReason());
        verify(rentalLogMapper, never()).updateReturnAt(anyInt(), any());
    }

    @Test
    void returnedLoanIsNotUpdatedAgain() {
        RentalLog loan = new RentalLog();
        loan.setReturnAt(OffsetDateTime.ofInstant(NOW.minusSeconds(10), ZoneOffset.UTC));
        when(rentalLogMapper.findByIdForUpdate(8)).thenReturn(loan);
        var exception = assertThrows(ReturnException.class, new Executable() {
            @Override
            public void execute() {
                service.returnLoan(8);
            }
        });
        assertEquals(LOAN_ALREADY_RETURNED, exception.getReason());
        verify(rentalLogMapper, never()).updateReturnAt(anyInt(), any());
    }

    @Test
    void zeroUpdatedRowsIsReportedAsAlreadyReturned() {
        when(rentalLogMapper.findByIdForUpdate(8)).thenReturn(new RentalLog());
        when(rentalLogMapper.updateReturnAt(eq(8), any())).thenReturn(0);
        var exception = assertThrows(ReturnException.class, new Executable() {
            @Override
            public void execute() {
                service.returnLoan(8);
            }
        });
        assertEquals(LOAN_ALREADY_RETURNED, exception.getReason());
    }

    @Test
    void databaseFailureIsPropagatedForRollback() {
        when(rentalLogMapper.findByIdForUpdate(8)).thenReturn(new RentalLog());
        when(rentalLogMapper.updateReturnAt(eq(8), any()))
                .thenThrow(new DataAccessResourceFailureException("DB failure"));
        assertThrows(DataAccessResourceFailureException.class, new Executable() {
            @Override
            public void execute() {
                service.returnLoan(8);
            }
        });
    }
}
