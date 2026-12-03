package com.example.app.service;

import com.example.app.dto.BorrowSupplyRequest;
import com.example.app.dto.RegisterSupplyRequest;
import com.example.app.dto.ReturnSupplyResponse;
import com.example.app.dto.SupplySearchResponse;
import com.example.app.entity.RentalLog;
import com.example.app.exception.ReturnException;
import com.example.app.mapper.RegistrationTestMapper;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static com.example.app.exception.ReturnException.Reason.LOAN_ALREADY_RETURNED;
import static com.example.app.exception.ReturnException.Reason.LOAN_NOT_FOUND;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@SpringBootTest
@Transactional
class ReturnIntegrationTests {
    private static final OffsetDateTime START = OffsetDateTime.parse("2026-11-15T01:00:00.123456789Z");

    @Autowired
    private ReturnService returnService;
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
    private Integer loanId;

    @BeforeEach
    void setUp() {
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        setTime(START);
        supplyId = supplyService.register(new RegisterSupplyRequest(
                "返却テスト備品", null, "返却テスト-" + UUID.randomUUID()));
        categoryId = testMapper.findSupplyById(supplyId).getCategoryId();
        loanId = borrowService.borrow(new BorrowSupplyRequest("山田 太郎", supplyId)).loanID();
        setTime(START.plusMinutes(15));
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
    void returnRecordsDateAndMakesOnlyTheTargetSupplyAvailable() {
        Integer otherSupply = supplyService.register(new RegisterSupplyRequest("別の返却テスト備品", categoryId, null));
        Integer otherLoan = borrowService.borrow(new BorrowSupplyRequest("佐藤花子", otherSupply)).loanID();
        Map<String, Object> otherSnapshot = testMapper.findLoan(otherLoan);
        Map<String, Object> before = new HashMap<>(testMapper.findLoan(loanId));
        before.remove("return_at");

        var response = returnService.returnLoan(loanId);

        assertEquals(loanId, response.loanID());
        assertEquals(START.plusMinutes(15).truncatedTo(ChronoUnit.MICROS).toInstant(),
                response.returnDate().toInstant());
        assertEquals(ZoneOffset.ofHours(9), response.returnDate().getOffset());
        var stored = testMapper.findRentalLogsBySupply(supplyId).getFirst();
        assertEquals(response.returnDate().toInstant(), stored.getReturnAt().toInstant());
        Map<String, Object> after = new HashMap<>(testMapper.findLoan(loanId));
        after.remove("return_at");
        assertEquals(before, after);
        assertEquals(otherSnapshot, testMapper.findLoan(otherLoan));
        assertEquals(1, testMapper.countLoans(supplyId));
        var result = searchRow(supplyId);
        assertEquals("AVAILABLE", result.status());
        assertNull(result.activeLoanId());
        assertNull(result.dueAt());
        assertFalse(result.overdue());
        assertEquals(otherLoan, searchRow(otherSupply).activeLoanId());
    }

    @Test
    void overdueLoanCanBeReturned() {
        Integer expiredSupply = supplyService.register(new RegisterSupplyRequest("期限切れ返却テスト", categoryId, null));
        OffsetDateTime dueAt = START.minusHours(1);
        Integer expiredLoan = testMapper.insertLoan(expiredSupply, dueAt.minusHours(336), dueAt, null);
        assertTrue(searchRow(expiredSupply).overdue());
        var response = returnService.returnLoan(expiredLoan);
        assertEquals(response.returnDate().toInstant(), testMapper.findRentalLogsBySupply(expiredSupply)
                .getFirst().getReturnAt().toInstant());
        assertEquals("AVAILABLE", searchRow(expiredSupply).status());
        assertEquals(loanId, searchRow(supplyId).activeLoanId());
    }

    @Test
    void repeatedReturnDoesNotOverwriteReturnDate() {
        var first = returnService.returnLoan(loanId);
        var snapshot = testMapper.findLoan(loanId);
        setTime(START.plusHours(1));
        var exception = assertThrows(ReturnException.class, new Executable() {
            @Override
            public void execute() {
                returnService.returnLoan(loanId);
            }
        });
        assertEquals(LOAN_ALREADY_RETURNED, exception.getReason());
        assertEquals(snapshot, testMapper.findLoan(loanId));
        assertEquals(first.returnDate().toInstant(), testMapper.findRentalLogsBySupply(supplyId)
                .getFirst().getReturnAt().toInstant());
    }

    @Test
    void staleLoanIdDoesNotReturnTheNewLoan() {
        returnService.returnLoan(loanId);
        setTime(START.plusMinutes(16));
        Integer newLoan = borrowService.borrow(new BorrowSupplyRequest("佐藤花子", supplyId)).loanID();
        var newSnapshot = testMapper.findLoan(newLoan);
        var oldSnapshot = testMapper.findLoan(loanId);
        setTime(START.plusMinutes(17));
        var exception = assertThrows(ReturnException.class, new Executable() {
            @Override
            public void execute() {
                returnService.returnLoan(loanId);
            }
        });
        assertEquals(LOAN_ALREADY_RETURNED, exception.getReason());
        assertEquals(newSnapshot, testMapper.findLoan(newLoan));
        assertEquals(oldSnapshot, testMapper.findLoan(loanId));
        assertNull(testMapper.findLoan(newLoan).get("return_at"));
        assertEquals(newLoan, searchRow(supplyId).activeLoanId());
        assertEquals(2, testMapper.countLoans(supplyId));
    }

    @Test
    void missingLoanDoesNotChangeTheCurrentLoan() {
        var snapshot = testMapper.findLoan(loanId);
        var exception = assertThrows(ReturnException.class, new Executable() {
            @Override
            public void execute() {
                returnService.returnLoan(Integer.MAX_VALUE);
            }
        });
        assertEquals(LOAN_NOT_FOUND, exception.getReason());
        assertEquals(snapshot, testMapper.findLoan(loanId));
        assertEquals(loanId, searchRow(supplyId).activeLoanId());
    }

    @Test
    void returnAtTheBorrowTimestampIsAllowed() {
        setTime(START);
        var response = returnService.returnLoan(loanId);
        var stored = testMapper.findRentalLogsBySupply(supplyId).getFirst();
        assertEquals(stored.getBorrowAt().toInstant(), response.returnDate().toInstant());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rollbackLeavesLoanOpenAndAllowsRetry() {
        var transaction = new TransactionTemplate(transactionManager);
        assertThrows(IllegalStateException.class, new Executable() {
            @Override
            public void execute() {
                transaction.executeWithoutResult(new Consumer<TransactionStatus>() {
                    @Override
                    public void accept(TransactionStatus status) {
                        returnService.returnLoan(loanId);
                        throw new IllegalStateException("テスト用の返却トランザクション失敗");
                    }
                });
            }
        });
        assertNull(testMapper.findRentalLogsBySupply(supplyId).getFirst().getReturnAt());
        assertEquals(loanId, searchRow(supplyId).activeLoanId());
        var retried = returnService.returnLoan(loanId);
        assertEquals(retried.returnDate().toInstant(), testMapper.findRentalLogsBySupply(supplyId)
                .getFirst().getReturnAt().toInstant());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentReturnsSucceedOnlyOnce() throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(new Callable<ReturnResult>() {
                @Override
                public ReturnResult call() throws InterruptedException {
                    return returnConcurrently(ready, start);
                }
            });
            var second = executor.submit(new Callable<ReturnResult>() {
                @Override
                public ReturnResult call() throws InterruptedException {
                    return returnConcurrently(ready, start);
                }
            });
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            var firstResult = first.get(30, TimeUnit.SECONDS);
            var secondResult = second.get(30, TimeUnit.SECONDS);
            assertNotEquals(firstResult.response() == null, secondResult.response() == null);
            var succeeded = firstResult.response() == null ? secondResult : firstResult;
            var failed = firstResult.response() == null ? firstResult : secondResult;
            assertEquals(LOAN_ALREADY_RETURNED, failed.reason());
            assertEquals(succeeded.response().returnDate().toInstant(), testMapper.findRentalLogsBySupply(supplyId)
                    .getFirst().getReturnAt().toInstant());
            assertEquals(1, testMapper.countLoans(supplyId));
            assertEquals("AVAILABLE", searchRow(supplyId).status());
        } finally {
            start.countDown();
        }
    }

    private ReturnResult returnConcurrently(CountDownLatch ready, CountDownLatch start) throws InterruptedException {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("同時返却テストの開始待機がタイムアウトしました");
        }
        try {
            return new ReturnResult(returnService.returnLoan(loanId), null);
        } catch (ReturnException exception) {
            return new ReturnResult(null, exception.getReason());
        }
    }

    private void setTime(OffsetDateTime time) {
        when(clock.instant()).thenReturn(time.toInstant());
    }

    private SupplySearchResponse searchRow(Integer targetSupplyId) {
        for (SupplySearchResponse row : supplyService.search(null, null, categoryId, null)) {
            if (row.supplyId().equals(targetSupplyId)) {
                return row;
            }
        }
        throw new NoSuchElementException("対象のテスト備品が見つかりません");
    }

    private record ReturnResult(ReturnSupplyResponse response, ReturnException.Reason reason) {
    }
}
