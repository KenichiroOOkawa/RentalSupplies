package com.example.app.service;

import com.example.app.validation.ValidationSupport;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.example.app.dto.BorrowSupplyRequest;
import com.example.app.entity.RentalLog;
import com.example.app.exception.BorrowException;
import com.example.app.mapper.RentalLogMapper;
import com.example.app.mapper.SupplyMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import static com.example.app.exception.BorrowException.Reason.INVALID_REQUEST;
import static com.example.app.exception.BorrowException.Reason.SUPPLY_ALREADY_ON_LOAN;
import static com.example.app.exception.BorrowException.Reason.SUPPLY_NOT_FOUND;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BorrowServiceTests {
    @RegisterExtension
    static final ValidationSupport validation = new ValidationSupport();
    private static final Instant NOW = Instant.parse("2026-10-31T12:34:56.123456789Z");
    @Mock
    private SupplyMapper supplyMapper;
    @Mock
    private RentalLogMapper rentalLogMapper;
    private BorrowService service;

    @BeforeEach
    void setUp() {
        service = new BorrowService(supplyMapper, rentalLogMapper,
                Clock.fixed(NOW, ZoneId.of("America/New_York")), validation.inputValidator());
    }

    static Stream<BorrowSupplyRequest> invalidRequests() {
        return Stream.of(null,
                new BorrowSupplyRequest(null, 1),
                new BorrowSupplyRequest("", 1),
                new BorrowSupplyRequest(" \t\n　\u00a0", 1),
                new BorrowSupplyRequest("山田太郎", null),
                new BorrowSupplyRequest("山田太郎", 0),
                new BorrowSupplyRequest("山田太郎", -1));
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    void invalidInputIsRejectedBeforeDatabaseAccess(BorrowSupplyRequest request) {
        var exception = assertThrows(BorrowException.class, new Executable() {
            @Override
            public void execute() {
                service.borrow(request);
            }
        });
        assertEquals(INVALID_REQUEST, exception.getReason());
        verifyNoInteractions(supplyMapper, rentalLogMapper);
    }

    @Test
    void nameIsNormalizedAndDeadlineIs336HoursAcrossDaylightSavingChange() {
        when(supplyMapper.existsById(8)).thenReturn(true);
        when(rentalLogMapper.insertOpenLoan(any())).thenAnswer(new Answer<Integer>() {
            @Override
            public Integer answer(InvocationOnMock invocation) {
                RentalLog loan = invocation.getArgument(0);
                loan.setLoanId(12);
                return 1;
            }
        });
        var response = service.borrow(new BorrowSupplyRequest(" 山　田\t太\n郎\u00a0", 8));
        var captor = ArgumentCaptor.forClass(RentalLog.class);
        verify(rentalLogMapper).insertOpenLoan(captor.capture());
        RentalLog loan = captor.getValue();
        assertEquals("山田太郎", loan.getBorrowerName());
        assertEquals(8, loan.getSupplyId());
        assertEquals(ZoneOffset.UTC, loan.getBorrowAt().getOffset());
        assertEquals(NOW.truncatedTo(ChronoUnit.MICROS), loan.getBorrowAt().toInstant());
        assertEquals(Duration.ofHours(336), Duration.between(loan.getBorrowAt(), loan.getDueAt()));
        assertEquals(12, response.loanID());
        assertEquals(ZoneOffset.ofHours(9), response.borrowStartDate().getOffset());
        assertEquals(ZoneOffset.ofHours(9), response.expectedReturnDate().getOffset());
        assertEquals(loan.getBorrowAt().toInstant(), response.borrowStartDate().toInstant());
        assertEquals(loan.getDueAt().toInstant(), response.expectedReturnDate().toInstant());
    }

    @Test
    void missingSupplyDoesNotCreateHistory() {
        when(supplyMapper.existsById(8)).thenReturn(false);
        var exception = assertThrows(BorrowException.class,
                new Executable() {
                    @Override
                    public void execute() {
                        service.borrow(new BorrowSupplyRequest("山田太郎", 8));
                    }
                });
        assertEquals(SUPPLY_NOT_FOUND, exception.getReason());
        verifyNoInteractions(rentalLogMapper);
    }

    @Test
    void conflictingInsertIsReportedAsAlreadyOnLoan() {
        when(supplyMapper.existsById(8)).thenReturn(true);
        when(rentalLogMapper.insertOpenLoan(any())).thenReturn(0);
        var exception = assertThrows(BorrowException.class,
                new Executable() {
                    @Override
                    public void execute() {
                        service.borrow(new BorrowSupplyRequest("山田太郎", 8));
                    }
                });
        assertEquals(SUPPLY_ALREADY_ON_LOAN, exception.getReason());
        assertTrue(exception.getMessage().contains("同じタイミング"));
    }

    @Test
    void databaseFailureIsPropagatedForRollbackAndServerErrorHandling() {
        when(supplyMapper.existsById(8)).thenReturn(true);
        when(rentalLogMapper.insertOpenLoan(any())).thenThrow(new DataAccessResourceFailureException("DB failure"));
        assertThrows(DataAccessResourceFailureException.class,
                new Executable() {
                    @Override
                    public void execute() {
                        service.borrow(new BorrowSupplyRequest("山田太郎", 8));
                    }
                });
    }
}
