package com.example.app;

import com.example.app.entity.Category;
import com.example.app.entity.RentalLog;
import com.example.app.entity.Supply;
import com.example.app.mapper.RegistrationTestMapper;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SystemFlowIntegrationTests {
    private static final Instant START = Instant.parse("2026-11-15T01:00:00.123456789Z");
    @Autowired
    private Environment environment;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private RegistrationTestMapper testMapper;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @MockitoBean
    private Clock clock;

    private final Set<Integer> createdSupplyIds = new HashSet<>();
    private HttpClient client;
    private String baseUrl;
    private String categoryName;
    private Integer categoryId;
    private Integer supplyId;

    @BeforeEach
    void setUp() throws Exception {
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        setTime(START);
        client = HttpClient.newHttpClient();
        baseUrl = "http://localhost:" + environment.getRequiredProperty("local.server.port", Integer.class);
        categoryName = "総合確認-" + UUID.randomUUID();
        supplyId = register(Map.of("supplyName", " 総合ＡＢＣ１２３　", "newCategoryName", categoryName));
        categoryId = testMapper.findCategoryByName(categoryName).getCategoryId();
    }

    @AfterEach
    void cleanUp() {
        try {
            new TransactionTemplate(transactionManager).executeWithoutResult(new Consumer<TransactionStatus>() {
                @Override
                public void accept(TransactionStatus status) {
                    Category category = testMapper.findCategoryByName(categoryName);
                    if (category != null) {
                        for (Supply supply : testMapper.findSuppliesByCategory(category.getCategoryId())) {
                            createdSupplyIds.add(supply.getSupplyId());
                        }
                    }
                    for (Integer id : createdSupplyIds) {
                        for (RentalLog loan : testMapper.findRentalLogsBySupply(id)) {
                            testMapper.deleteLoan(loan.getLoanId());
                        }
                        testMapper.deleteSupply(id);
                    }
                    if (category != null) {
                        testMapper.deleteCategory(category.getCategoryId());
                    }
                }
            });
        } finally {
            if (client != null) {
                client.close();
            }
        }
    }

    @Test
    void completeHttpFlowPreservesHistoryAndProtectsAgainstStaleReturn() throws Exception {
        Integer bookCategory = null;
        for (Object item : array(request("GET", "/api/categories", null), 200)) {
            Map<?, ?> category = object(item);
            if (category.get("categoryName").equals("本")) {
                bookCategory = number(category.get("categoryId"));
            }
        }
        assertTrue(bookCategory != null);
        Integer second = register(Map.of("supplyName", "総合ＡＢＣ１２３", "categoryID", categoryId));
        assertNotEquals(supplyId, second);
        error(request("POST", "/registSupply", Map.of("supplyName", "重複", "newCategoryName", categoryName)),
                409, "CATEGORY_ALREADY_EXISTS");
        error(request("POST", "/registSupply", Map.of("supplyName", "不正", "categoryID", categoryId,
                "newCategoryName", categoryName)), 400, "REGIST_FALLED");
        assertEquals(2, array(request("GET", "/searchSupply?categoryID=" + categoryId, null), 200).size());
        String exactSearch = "/searchSupply?categoryID=" + categoryId + "&nameMatch=exact&supplyName=" + encode("総合ABC123");
        assertEquals(2, array(request("GET", exactSearch, null), 200).size());

        Map<?, ?> firstLoan = borrow("山田 太郎");
        Integer firstLoanId = number(firstLoan.get("loanID"));
        OffsetDateTime borrowedAt = OffsetDateTime.parse((String) firstLoan.get("borrowStartDate"));
        OffsetDateTime dueAt = OffsetDateTime.parse((String) firstLoan.get("expectedReturnDate"));
        assertEquals(Duration.ofHours(336), Duration.between(borrowedAt, dueAt));
        assertEquals(ZoneOffset.ofHours(9), borrowedAt.getOffset());
        error(request("POST", "/borrowSupply", Map.of("borrowerName", "山田　太郎", "supplyID", supplyId)),
                409, "SUPPLY_ALREADY_ON_LOAN");
        Map<?, ?> changed = responseObject(request("PUT", "/modifySupply", Map.of(
                "supplyID", supplyId, "supplyName", " 総合変更ＡＢＣ１２３　", "categoryID", bookCategory)), 200);
        assertEquals(supplyId, number(changed.get("supplyID")));
        Map<?, ?> firstHistory = history(1);
        List<?> firstItems = (List<?>) firstHistory.get("items");
        assertEquals(1, firstItems.size());
        assertEquals("総合変更ＡＢＣ１２３", object(firstItems.getFirst()).get("supplyName"));
        assertEquals("山田太郎", object(firstItems.getFirst()).get("borrowerName"));
        assertEquals("ON_LOAN", object(firstItems.getFirst()).get("status"));
        assertEquals(firstLoanId, number(object(firstItems.getFirst()).get("loanID")));

        setTime(START.plusSeconds(1800));
        Map<?, ?> returned = responseObject(request("PUT", "/api/loans/" + firstLoanId + "/return", null), 200);
        assertEquals(firstLoanId, number(returned.get("loanID")));
        Map<?, ?> available = findSupply(supplyId);
        assertEquals("AVAILABLE", available.get("status"));
        assertNull(available.get("activeLoanId"));
        assertNull(available.get("dueAt"));
        setTime(START.plusSeconds(1860));
        Integer secondLoan = number(borrow("佐藤 花子").get("loanID"));
        assertNotEquals(firstLoanId, secondLoan);
        error(request("PUT", "/api/loans/" + firstLoanId + "/return", null), 409, "LOAN_ALREADY_RETURNED");
        assertEquals(secondLoan, number(findSupply(supplyId).get("activeLoanId")));
        List<?> finalItems = (List<?>) history(1).get("items");
        assertEquals(2, finalItems.size());
        assertEquals("RETURNED", object(finalItems.get(0)).get("status"));
        assertEquals(returned.get("returnDate"), object(finalItems.get(0)).get("return_at"));
        assertEquals("ON_LOAN", object(finalItems.get(1)).get("status"));
        error(request("PUT", "/api/loans/2147483647/return", null), 404, "LOAN_NOT_FOUND");
    }

    @Test
    void expiryBoundaryAndRefreshAreConsistentOverHttp() throws Exception {
        Map<?, ?> loan = borrow("期限確認");
        OffsetDateTime dueAt = OffsetDateTime.parse((String) loan.get("expectedReturnDate"));
        setTime(dueAt.toInstant().minusNanos(1000));
        assertEquals(false, findSupply(supplyId).get("overdue"));
        setTime(dueAt.toInstant());
        assertEquals(true, findSupply(supplyId).get("overdue"));
        Map<?, ?> overdue = responseObject(request("GET", "/rentalLog?supplyID=" + supplyId + "&status=OVERDUE", null), 200);
        assertEquals(1, ((List<?>) overdue.get("items")).size());
        error(request("POST", "/borrowSupply", Map.of("borrowerName", "競合確認", "supplyID", supplyId)),
                409, "SUPPLY_ALREADY_ON_LOAN");
        responseObject(request("PUT", "/api/loans/" + number(loan.get("loanID")) + "/return", null), 200);
        assertEquals("AVAILABLE", findSupply(supplyId).get("status"));
        assertEquals(false, findSupply(supplyId).get("overdue"));
    }

    @Test
    void historyPagesAndJapaneseDateFiltersWorkOverHttp() throws Exception {
        List<Integer> expected = new ArrayList<>();
        for (int index = 0; index < 21; index++) {
            Integer id = number(borrow("ページ確認").get("loanID"));
            expected.add(id);
            responseObject(request("PUT", "/api/loans/" + id + "/return", null), 200);
        }
        List<Integer> actual = new ArrayList<>();
        for (int page = 1; page <= 2; page++) {
            Map<?, ?> result = responseObject(request("GET", "/rentalLog?supplyID=" + supplyId
                    + "&borrowerName=" + encode("ページ 確認") + "&borrowedFrom=2026-11-15&borrowedTo=2026-11-15"
                    + "&returnedFrom=2026-11-15&returnedTo=2026-11-15&status=RETURNED&page=" + page, null), 200);
            List<?> items = (List<?>) result.get("items");
            assertEquals(page == 1 ? 20 : 1, items.size());
            assertEquals(page == 1, result.get("hasNext"));
            for (Object item : items) {
                actual.add(number(object(item).get("loanID")));
            }
        }
        assertEquals(expected, actual);
        assertEquals(21, new HashSet<>(actual).size());
        assertTrue(((List<?>) history(3).get("items")).isEmpty());
        assertEquals(false, history(3).get("hasNext"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void concurrentBorrowAndReturnUseRealHttpResponses(boolean sameBorrower) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<HttpResponse<String>> borrowed = concurrently("POST", "/borrowSupply",
                Map.of("borrowerName", "同時 太郎", "supplyID", supplyId),
                Map.of("borrowerName", sameBorrower ? "同時　太郎" : "同時 花子", "supplyID", supplyId), ready, start);
        assertNotEquals(borrowed.get(0).statusCode(), borrowed.get(1).statusCode());
        Integer loanId = null;
        for (HttpResponse<String> response : borrowed) {
            if (response.statusCode() == 201) {
                loanId = number(responseObject(response, 201).get("loanID"));
            } else {
                error(response, 409, "SUPPLY_ALREADY_ON_LOAN");
            }
        }
        assertTrue(loanId != null);
        assertEquals(1, ((List<?>) history(1).get("items")).size());
        List<HttpResponse<String>> returned = concurrently("PUT", "/api/loans/" + loanId + "/return", null, null,
                new CountDownLatch(2), new CountDownLatch(1));
        assertNotEquals(returned.get(0).statusCode(), returned.get(1).statusCode());
        for (HttpResponse<String> response : returned) {
            if (response.statusCode() == 200) {
                responseObject(response, 200);
            } else {
                error(response, 409, "LOAN_ALREADY_RETURNED");
            }
        }
        assertEquals("AVAILABLE", findSupply(supplyId).get("status"));
        assertEquals(1, testMapper.countLoans(supplyId));
    }

    @Test
    void invalidRequestsUseCommonErrorsOverHttp() throws Exception {
        error(request("POST", "/borrowSupply", Map.of("borrowerName", " \t　", "supplyID", supplyId)),
                400, "BORROW_FALLED");
        error(requestRaw("POST", "/borrowSupply", "{"), 400, "BORROW_FALLED");
        error(request("GET", "/rentalLog?page=0", null), 400, "BAD_REQUEST");
        error(request("GET", "/rentalLog?borrowedFrom=2026-02-30", null), 400, "BAD_REQUEST");
        error(request("GET", "/searchSupply?categoryId=1&categoryID=2", null), 400, "BAD_REQUEST");
        error(request("PUT", "/api/loans/invalid/return", null), 400, "BAD_REQUEST");
        assertEquals(0, testMapper.countLoans(supplyId));
    }

    @Test
    void fractionalSupplyIdIsRejectedWithoutBorrowingAnotherItem() throws Exception {
        error(request("POST", "/borrowSupply", Map.of("borrowerName", "型確認", "supplyID", supplyId + 0.5)),
                400, "BORROW_FALLED");
        error(request("POST", "/registSupply", Map.of("supplyName", "型確認", "categoryID", categoryId + 0.5)),
                400, "REGIST_FALLED");
        error(request("PUT", "/modifySupply", Map.of("supplyName", "型確認", "categoryID", categoryId,
                "supplyID", supplyId + 0.5)), 400, "SUPPLY_FALLED");
        error(request("PUT", "/modifySupply", Map.of("supplyName", "型確認", "categoryID", categoryId + 0.5,
                "supplyID", supplyId)), 400, "SUPPLY_FALLED");
        assertEquals(0, testMapper.countLoans(supplyId));
        assertEquals("総合ＡＢＣ１２３", findSupply(supplyId).get("supplyName"));
        assertEquals(1, array(request("GET", "/searchSupply?categoryID=" + categoryId, null), 200).size());
    }

    private List<HttpResponse<String>> concurrently(String method, String path, Object firstBody, Object secondBody,
            CountDownLatch ready, CountDownLatch start) throws Exception {
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(new Callable<HttpResponse<String>>() {
                @Override
                public HttpResponse<String> call() throws Exception {
                    return requestAfterStart(method, path, firstBody, ready, start);
                }
            });
            var second = executor.submit(new Callable<HttpResponse<String>>() {
                @Override
                public HttpResponse<String> call() throws Exception {
                    return requestAfterStart(method, path, secondBody, ready, start);
                }
            });
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            return List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
        } finally {
            start.countDown();
        }
    }

    private HttpResponse<String> requestAfterStart(String method, String path, Object body,
            CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("HTTP競合テストの開始待機がタイムアウトしました");
        }
        return request(method, path, body);
    }

    private Integer register(Map<String, Object> body) throws Exception {
        Integer id = number(responseObject(request("POST", "/registSupply", body), 200).get("supplyID"));
        createdSupplyIds.add(id);
        return id;
    }

    private Map<?, ?> borrow(String name) throws Exception {
        return responseObject(request("POST", "/borrowSupply", Map.of("borrowerName", name, "supplyID", supplyId)), 201);
    }

    private Map<?, ?> history(int page) throws Exception {
        return responseObject(request("GET", "/rentalLog?supplyID=" + supplyId + "&page=" + page, null), 200);
    }

    private Map<?, ?> findSupply(Integer id) throws Exception {
        for (Object item : array(request("GET", "/searchSupply", null), 200)) {
            Map<?, ?> supply = object(item);
            if (number(supply.get("supplyId")).equals(id)) {
                return supply;
            }
        }
        throw new IllegalStateException("対象のテスト備品が見つかりません");
    }

    private HttpResponse<String> request(String method, String path, Object body) throws Exception {
        return requestRaw(method, path, body == null ? null : objectMapper.writeValueAsString(body));
    }

    private HttpResponse<String> requestRaw(String method, String path, String body) throws Exception {
        HttpRequest.BodyPublisher publisher = body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json").method(method, publisher).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private Map<?, ?> responseObject(HttpResponse<String> response, int status) throws Exception {
        assertEquals(status, response.statusCode(), response.body());
        return objectMapper.readValue(response.body(), Map.class);
    }

    private List<?> array(HttpResponse<String> response, int status) throws Exception {
        assertEquals(status, response.statusCode(), response.body());
        return objectMapper.readValue(response.body(), List.class);
    }

    private Map<?, ?> object(Object value) {
        return (Map<?, ?>) value;
    }

    private Integer number(Object value) {
        return ((Number) value).intValue();
    }

    private void error(HttpResponse<String> response, int status, String code) throws Exception {
        assertEquals(code, responseObject(response, status).get("code"));
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private void setTime(Instant instant) {
        when(clock.instant()).thenReturn(instant);
    }
}
