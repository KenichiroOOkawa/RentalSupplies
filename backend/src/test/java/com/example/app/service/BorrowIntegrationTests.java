package com.example.app.service;

import com.example.app.dto.BorrowSupplyRequest;
import com.example.app.dto.BorrowSupplyResponse;
import com.example.app.dto.RegisterSupplyRequest;
import com.example.app.entity.RentalLog;
import com.example.app.exception.BorrowException;
import com.example.app.mapper.RegistrationTestMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static com.example.app.exception.BorrowException.Reason.SUPPLY_ALREADY_ON_LOAN;
import static com.example.app.exception.BorrowException.Reason.SUPPLY_NOT_FOUND;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@SpringBootTest
@Transactional
class BorrowIntegrationTests {
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-14T10:00:00.123456789Z");

    @Autowired
    private BorrowService borrowService;
    @Autowired
    private SupplyService supplyService;
    @Autowired
    private RegistrationTestMapper testMapper;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @MockitoBean
    private Clock clock;

    private Integer supplyId;
    private Integer categoryId;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(NOW.toInstant());
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        supplyId = supplyService.register(new RegisterSupplyRequest(
                "貸出テスト備品", null, "貸出テスト-" + UUID.randomUUID()));
        categoryId = testMapper.findSupplyById(supplyId).getCategoryId();
    }

    @AfterEach
    void cleanCommittedFixtures() {
        if (!TestTransaction.isActive() && supplyId != null) {
            new TransactionTemplate(transactionManager).executeWithoutResult(new Consumer<TransactionStatus>() {
                @Override
                public void accept(TransactionStatus status) {
                    for (RentalLog loan : testMapper.findRentalLogsBySupply(supplyId)) {
                        testMapper.deleteLoan(loan.getLoanId());
                    }
                    testMapper.deleteSupply(supplyId);
                    testMapper.deleteCategory(categoryId);
                }
            });
        }
    }

    @Test
    void borrowStoresNormalizedNameAndExactDeadlineAndUpdatesSearchResult() {
        var response = borrowService.borrow(new BorrowSupplyRequest(" 山　田\t太\n郎\u00a0", supplyId));
        var loans = testMapper.findRentalLogsBySupply(supplyId);
        assertEquals(1, loans.size());
        var stored = loans.getFirst();
        assertEquals(response.loanID(), stored.getLoanId());
        assertEquals("山田太郎", stored.getBorrowerName());
        assertEquals(NOW.truncatedTo(ChronoUnit.MICROS).toInstant(), stored.getBorrowAt().toInstant());
        assertEquals(Duration.ofHours(336), Duration.between(stored.getBorrowAt(), stored.getDueAt()));
        assertEquals(stored.getBorrowAt().toInstant(), response.borrowStartDate().toInstant());
        assertEquals(stored.getDueAt().toInstant(), response.expectedReturnDate().toInstant());
        assertNull(testMapper.findLoan(response.loanID()).get("return_at"));

        var row = supplyService.search(null, null, categoryId, null).getFirst();
        assertEquals("ON_LOAN", row.status());
        assertEquals(response.loanID(), row.activeLoanId());
        assertEquals(response.expectedReturnDate(), row.dueAt());
        assertFalse(row.overdue());
    }

    @Test
    void duplicateSubmissionDoesNotAddHistory() {
        var first = borrowService.borrow(new BorrowSupplyRequest("山田 太郎", supplyId));
        var exception = assertThrows(BorrowException.class,
                new Executable() {
                    @Override
                    public void execute() {
                        borrowService.borrow(new BorrowSupplyRequest("山田　太郎", supplyId));
                    }
                });
        assertEquals(SUPPLY_ALREADY_ON_LOAN, exception.getReason());
        assertEquals(1, testMapper.countLoans(supplyId));
        assertEquals(first.loanID(), testMapper.findRentalLogsBySupply(supplyId).getFirst().getLoanId());
    }

    @Test
    void overdueOpenLoanIsRejectedWithoutChangingHistory() {
        OffsetDateTime dueAt = NOW.minusSeconds(1);
        Integer existingId = testMapper.insertLoan(supplyId, dueAt.minusHours(336), dueAt, null);
        var before = testMapper.findLoan(existingId);
        var exception = assertThrows(BorrowException.class,
                new Executable() {
                    @Override
                    public void execute() {
                        borrowService.borrow(new BorrowSupplyRequest("山田太郎", supplyId));
                    }
                });
        assertEquals(SUPPLY_ALREADY_ON_LOAN, exception.getReason());
        assertEquals(1, testMapper.countLoans(supplyId));
        assertEquals(before, testMapper.findLoan(existingId));
    }

    @Test
    void returnedHistoryIsPreservedWhenBorrowingAgain() {
        OffsetDateTime oldDueAt = NOW.minusHours(400);
        Integer oldId = testMapper.insertLoan(supplyId, oldDueAt.minusHours(336), oldDueAt,
                oldDueAt.minusHours(1));
        var before = testMapper.findLoan(oldId);
        var response = borrowService.borrow(new BorrowSupplyRequest("山田太郎", supplyId));
        assertNotEquals(oldId, response.loanID());
        assertEquals(2, testMapper.countLoans(supplyId));
        assertEquals(before, testMapper.findLoan(oldId));
        assertEquals(response.loanID(), supplyService.search(null, null, categoryId, null)
                .getFirst().activeLoanId());
    }

    @Test
    void missingSupplyDoesNotCreateHistory() {
        var exception = assertThrows(BorrowException.class,
                new Executable() {
                    @Override
                    public void execute() {
                        borrowService.borrow(new BorrowSupplyRequest("山田太郎", Integer.MAX_VALUE));
                    }
                });
        assertEquals(SUPPLY_NOT_FOUND, exception.getReason());
        assertEquals(0, testMapper.countLoans(Integer.MAX_VALUE));
        assertEquals(0, testMapper.countLoans(supplyId));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rollbackAfterInsertLeavesSupplyAvailableAndAllowsRetry() {
        var transaction = new TransactionTemplate(transactionManager);
        assertThrows(IllegalStateException.class, new Executable() {
            @Override
            public void execute() {
                transaction.executeWithoutResult(new Consumer<TransactionStatus>() {
                    @Override
                    public void accept(TransactionStatus status) {
                        borrowService.borrow(new BorrowSupplyRequest("山田太郎", supplyId));
                        throw new IllegalStateException("テスト用のトランザクション失敗");
                    }
                });
            }
        });
        assertEquals(0, testMapper.countLoans(supplyId));
        assertEquals("AVAILABLE", supplyService.search(null, null, categoryId, null).getFirst().status());
        var retried = borrowService.borrow(new BorrowSupplyRequest("山田太郎", supplyId));
        assertEquals(retried.loanID(), testMapper.findRentalLogsBySupply(supplyId).getFirst().getLoanId());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentRequestsCreateOnlyOneLoan(boolean sameBorrower) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(new Callable<BorrowResult>() {
                @Override
                public BorrowResult call() throws InterruptedException {
                    return borrowConcurrently("山田 太郎", ready, start);
                }
            });
            String secondName = sameBorrower ? "山田　太郎" : "佐藤 花子";
            var second = executor.submit(new Callable<BorrowResult>() {
                @Override
                public BorrowResult call() throws InterruptedException {
                    return borrowConcurrently(secondName, ready, start);
                }
            });
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            var firstResult = first.get(30, TimeUnit.SECONDS);
            var secondResult = second.get(30, TimeUnit.SECONDS);
            assertNotEquals(firstResult.response() == null, secondResult.response() == null);
            var succeeded = firstResult.response() == null ? secondResult : firstResult;
            var failed = firstResult.response() == null ? firstResult : secondResult;
            assertEquals(SUPPLY_ALREADY_ON_LOAN, failed.reason());
            var loans = testMapper.findRentalLogsBySupply(supplyId);
            assertEquals(1, loans.size());
            assertEquals(succeeded.response().loanID(), loans.getFirst().getLoanId());
            String expectedName = firstResult.response() != null || sameBorrower ? "山田太郎" : "佐藤花子";
            assertEquals(expectedName, loans.getFirst().getBorrowerName());
            assertEquals(succeeded.response().loanID(), supplyService.search(null, null, categoryId, null)
                    .getFirst().activeLoanId());
        } finally {
            start.countDown();
        }
    }

    private BorrowResult borrowConcurrently(String name, CountDownLatch ready, CountDownLatch start)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("貸出競合テストの開始待機がタイムアウトしました");
        }
        try {
            return new BorrowResult(borrowService.borrow(new BorrowSupplyRequest(name, supplyId)), null);
        } catch (BorrowException exception) {
            return new BorrowResult(null, exception.getReason());
        }
    }

    private record BorrowResult(BorrowSupplyResponse response, BorrowException.Reason reason) {
    }
}
