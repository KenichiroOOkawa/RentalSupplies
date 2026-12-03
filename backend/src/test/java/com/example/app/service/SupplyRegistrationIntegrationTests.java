package com.example.app.service;

import com.example.app.dto.RegisterSupplyRequest;
import com.example.app.dto.CategoryResponse;
import com.example.app.entity.Supply;
import com.example.app.exception.SupplyRegistrationException;
import com.example.app.mapper.RegistrationTestMapper;
import com.example.app.mapper.SupplyMapper;
import java.util.UUID;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static com.example.app.exception.SupplyRegistrationException.Reason.CATEGORY_ALREADY_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

@SpringBootTest
@Transactional
class SupplyRegistrationIntegrationTests {
    @Autowired
    private SupplyService supplyService;
    @Autowired
    private CategoryService categoryService;
    @Autowired
    private RegistrationTestMapper testMapper;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @MockitoSpyBean
    private SupplyMapper supplyMapper;

    @Test
    void existingCategoryAllowsSeparateSuppliesWithTheSameName() {
        var category = testMapper.findCategoryByName("本");
        Integer firstId = supplyService.register(new RegisterSupplyRequest("　 Java 入門 \t", category.getCategoryId(), null));
        Integer secondId = supplyService.register(new RegisterSupplyRequest("Java 入門", category.getCategoryId(), null));

        assertNotEquals(firstId, secondId);
        Supply supply = testMapper.findSupplyById(firstId);
        assertEquals("Java 入門", supply.getSupplyName());
        assertEquals(category.getCategoryId(), supply.getCategoryId());
        assertEquals(0, testMapper.countLoans(firstId));
    }

    @Test
    void newCategoryIsRegisteredWithSupplyAndReturnedInIdOrder() {
        String name = "登録テスト-" + UUID.randomUUID();
        Integer supplyId = supplyService.register(new RegisterSupplyRequest(" テスト備品　", null, "　" + name + " "));
        var category = testMapper.findCategoryByName(name);
        assertNotNull(category);
        assertEquals(category.getCategoryId(), testMapper.findSupplyById(supplyId).getCategoryId());
        assertEquals("テスト備品", testMapper.findSupplyById(supplyId).getSupplyName());

        var categories = categoryService.findAll();
        boolean categoryFound = false;
        List<Integer> ids = new ArrayList<>();
        for (CategoryResponse item : categories) {
            if (item.categoryName().equals(name)) {
                categoryFound = true;
            }
            ids.add(item.categoryId());
        }
        assertTrue(categoryFound);
        List<Integer> sortedIds = new ArrayList<>(ids);
        Collections.sort(sortedIds);
        assertEquals(sortedIds, ids);
    }

    @Test
    void duplicateCategoryIsRejectedAfterTrimming() {
        var category = testMapper.findCategoryByName("本");
        int before = testMapper.findSuppliesByCategory(category.getCategoryId()).size();
        var exception = assertThrows(SupplyRegistrationException.class,
                new Executable() {
                    @Override
                    public void execute() {
                        supplyService.register(new RegisterSupplyRequest("テスト備品", null, "　 本 \t"));
                    }
                });
        assertEquals(CATEGORY_ALREADY_EXISTS, exception.getReason());
        assertEquals(before, testMapper.findSuppliesByCategory(category.getCategoryId()).size());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void failedSupplyInsertRollsBackNewCategory() {
        String name = "ロールバックテスト-" + UUID.randomUUID();
        doThrow(new DataAccessResourceFailureException("テスト用の備品登録失敗"))
                .when(supplyMapper).insert(any(Supply.class));
        assertThrows(DataAccessResourceFailureException.class,
                new Executable() {
                    @Override
                    public void execute() {
                        supplyService.register(new RegisterSupplyRequest("テスト備品", null, name));
                    }
                });
        assertNull(testMapper.findCategoryByName(name));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentNewCategoryRegistrationSucceedsOnlyOnce() throws Exception {
        String name = "同時登録テスト-" + UUID.randomUUID();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(new Callable<RegistrationResult>() {
                @Override
                public RegistrationResult call() throws InterruptedException {
                    return registerConcurrently(name, ready, start);
                }
            });
            var second = executor.submit(new Callable<RegistrationResult>() {
                @Override
                public RegistrationResult call() throws InterruptedException {
                    return registerConcurrently(name, ready, start);
                }
            });
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            var firstResult = first.get(30, TimeUnit.SECONDS);
            var secondResult = second.get(30, TimeUnit.SECONDS);
            assertNotEquals(firstResult.supplyId() == null, secondResult.supplyId() == null);
            var failed = firstResult.supplyId() == null ? firstResult : secondResult;
            assertEquals(CATEGORY_ALREADY_EXISTS, failed.reason());
            var category = testMapper.findCategoryByName(name);
            assertNotNull(category);
            assertEquals(1, testMapper.findSuppliesByCategory(category.getCategoryId()).size());
        } finally {
            start.countDown();
            new TransactionTemplate(transactionManager).executeWithoutResult(new Consumer<TransactionStatus>() {
                @Override
                public void accept(TransactionStatus status) {
                    var category = testMapper.findCategoryByName(name);
                    if (category != null) {
                        for (Supply supply : testMapper.findSuppliesByCategory(category.getCategoryId())) {
                            testMapper.deleteSupply(supply.getSupplyId());
                        }
                        testMapper.deleteCategory(category.getCategoryId());
                    }
                }
            });
        }
    }

    private RegistrationResult registerConcurrently(String categoryName, CountDownLatch ready,
            CountDownLatch start) throws InterruptedException {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("同時登録テストの開始待機がタイムアウトしました");
        }
        try {
            Integer supplyId = supplyService.register(new RegisterSupplyRequest("同時登録備品", null, categoryName));
            return new RegistrationResult(supplyId, null);
        } catch (SupplyRegistrationException exception) {
            return new RegistrationResult(null, exception.getReason());
        }
    }

    private record RegistrationResult(Integer supplyId, SupplyRegistrationException.Reason reason) {
    }
}
