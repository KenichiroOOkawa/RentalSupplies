package com.example.app.service;

import com.example.app.dto.ModifySupplyRequest;
import com.example.app.dto.RegisterSupplyRequest;
import com.example.app.dto.RentalHistoryItem;
import com.example.app.dto.RentalHistoryRequest;
import com.example.app.dto.RentalHistoryResponse;
import com.example.app.mapper.RegistrationTestMapper;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@SpringBootTest
@Transactional
class RentalHistoryIntegrationTests {
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-15T01:00:00Z");
    private static final OffsetDateTime DAY_START = OffsetDateTime.parse("2026-11-14T00:00:00+09:00");
    @Autowired
    private RentalHistoryService service;
    @Autowired
    private SupplyService supplyService;
    @Autowired
    private RegistrationTestMapper testMapper;
    @MockitoBean
    private Clock clock;

    private Integer categoryId;
    private Integer supplyId;
    private Integer secondSupplyId;
    private Integer suffixSupplyId;
    private String borrowerName;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(NOW.toInstant());
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        String token = UUID.randomUUID().toString();
        borrowerName = "履歴氏名" + token;
        supplyId = supplyService.register(new RegisterSupplyRequest("履歴本ＡＢＣ１２３", null, "履歴テスト-" + token));
        categoryId = testMapper.findSupplyById(supplyId).getCategoryId();
        secondSupplyId = register("履歴本ABC123");
        suffixSupplyId = register("履歴本ABC123-extra");
    }

    @Test
    void allConditionsAreCombinedAndBorrowerOnlySearchIsSupported() {
        Integer target = insert(supplyId, DAY_START, DAY_START.plusHours(1), borrowerName);
        Integer otherSupply = insert(secondSupplyId, DAY_START, DAY_START.plusHours(1), borrowerName);
        insert(supplyId, DAY_START.plusHours(2), DAY_START.plusHours(3), borrowerName + "別人");
        Integer otherDay = insert(supplyId, DAY_START.minusDays(1), DAY_START.plusHours(1), borrowerName);
        Integer open = insert(supplyId, DAY_START.plusHours(4), null, borrowerName);
        var response = service.search(new RentalHistoryRequest(supplyId, " 履歴本ABC123　",
                "　履歴 氏名" + borrowerName.substring(4) + "\t", "2026-11-14", "2026-11-14",
                "2026-11-14", "2026-11-14", "RETURNED", 1));
        assertEquals(List.of(target), ids(response));
        assertFalse(response.hasNext());
        assertEquals(Set.of(target, otherSupply, otherDay, open), new HashSet<>(ids(search(null, null, null, 1))));
        assertEquals(ZoneOffset.ofHours(9), response.items().getFirst().borrow_at().getOffset());
        assertEquals(ZoneOffset.ofHours(9), response.items().getFirst().return_at().getOffset());
    }

    @Test
    void supplyNameIsCurrentExactNameWithAlphanumericWidthEquivalence() {
        Integer first = insert(supplyId, NOW.minusHours(24), NOW.minusHours(23), borrowerName);
        Integer second = insert(secondSupplyId, NOW.minusHours(24), NOW.minusHours(23), borrowerName);
        insert(suffixSupplyId, NOW.minusHours(24), NOW.minusHours(23), borrowerName);
        assertEquals(Set.of(first, second), new HashSet<>(ids(search(null, "履歴本ABC123", null, 1))));
        assertEquals(List.of(), ids(search(null, "履歴本ABC", null, 1)));
        assertEquals(List.of(), ids(search(null, "履歴本abc123", null, 1)));
        var snapshot = testMapper.findLoan(first);
        supplyService.modify(new ModifySupplyRequest("変更後履歴ＡＢＣ１２３", categoryId, supplyId));
        assertEquals(List.of(first), ids(search(supplyId, "変更後履歴ABC123", null, 1)));
        assertEquals("変更後履歴ＡＢＣ１２３", search(supplyId, null, null, 1).items().getFirst().supplyName());
        assertEquals(List.of(), ids(search(supplyId, "履歴本ABC123", null, 1)));
        assertEquals(snapshot, testMapper.findLoan(first));
    }

    @Test
    void borrowerNameUsesExactMatchAndSqlCharactersAreLiteral() {
        Integer target = insert(supplyId, NOW.minusHours(24), NOW.minusHours(23), borrowerName);
        insert(supplyId, NOW.minusHours(22), NOW.minusHours(21), borrowerName + "別人");
        assertEquals(List.of(target), ids(search(null, null, null, 1)));
        var injection = service.search(new RentalHistoryRequest(null, null, "' OR 1=1 --",
                null, null, null, null, null, 1));
        assertEquals(List.of(), ids(injection));
        assertEquals(List.of(), ids(search(null, "%", null, 1)));
    }

    @Test
    void allFourStatusFiltersUseTheSameDeadlineBoundary() {
        Integer onLoan = insert(supplyId, NOW.minusHours(1), null, borrowerName);
        Integer atDeadline = insert(secondSupplyId, NOW.minusHours(336), null, borrowerName);
        Integer overdue = insert(suffixSupplyId, NOW.minusHours(337), null, borrowerName);
        Integer returned = insert(supplyId, NOW.minusHours(400), NOW.minusHours(24), borrowerName);
        assertEquals(List.of(onLoan), ids(search(null, null, "ON_LOAN", 1)));
        assertEquals(Set.of(atDeadline, overdue), new HashSet<>(ids(search(null, null, "OVERDUE", 1))));
        assertEquals(List.of(returned), ids(search(null, null, "RETURNED", 1)));
        assertEquals(Set.of(onLoan, atDeadline, overdue), new HashSet<>(ids(search(null, null, "UNRETURNED", 1))));
        for (RentalHistoryItem item : search(null, null, "UNRETURNED", 1).items()) {
            assertTrue(item.status().equals("ON_LOAN") || item.status().equals("OVERDUE"));
            assertNull(item.return_at());
        }
        var contradictory = service.search(new RentalHistoryRequest(null, null, borrowerName,
                null, null, null, "2026-11-15", "UNRETURNED", 1));
        assertEquals(List.of(), ids(contradictory));
    }

    @Test
    void borrowedDateIncludesBothJapaneseDayBoundaries() {
        OffsetDateTime nextDay = DAY_START.plusDays(1);
        insert(supplyId, DAY_START.minusNanos(1000), DAY_START.plusMinutes(1), borrowerName);
        Integer first = insert(supplyId, DAY_START, DAY_START.plusMinutes(1), borrowerName);
        Integer last = insert(supplyId, nextDay.minusNanos(1000), nextDay.plusMinutes(1), borrowerName);
        insert(supplyId, nextDay, nextDay.plusMinutes(1), borrowerName);
        var sameDay = service.search(new RentalHistoryRequest(null, null, borrowerName,
                "2026-11-14", "2026-11-14", null, null, null, 1));
        assertEquals(List.of(first, last), ids(sameDay));
        var upperOnly = service.search(new RentalHistoryRequest(null, null, borrowerName,
                null, "2026-11-14", null, null, null, 1));
        assertEquals(3, upperOnly.items().size());
        var lowerOnly = service.search(new RentalHistoryRequest(null, null, borrowerName,
                "2026-11-14", null, null, null, null, 1));
        assertEquals(3, lowerOnly.items().size());
    }

    @Test
    void returnedDateIncludesBothBoundariesAndExcludesOpenLoans() {
        OffsetDateTime borrowedAt = DAY_START.minusDays(2);
        OffsetDateTime nextDay = DAY_START.plusDays(1);
        insert(supplyId, borrowedAt, DAY_START.minusNanos(1000), borrowerName);
        Integer first = insert(supplyId, borrowedAt, DAY_START, borrowerName);
        Integer last = insert(supplyId, borrowedAt, nextDay.minusNanos(1000), borrowerName);
        insert(supplyId, borrowedAt, nextDay, borrowerName);
        insert(supplyId, borrowedAt, null, borrowerName);
        var sameDay = service.search(new RentalHistoryRequest(null, null, borrowerName,
                null, null, "2026-11-14", "2026-11-14", null, 1));
        assertEquals(List.of(first, last), ids(sameDay));
        var upperOnly = service.search(new RentalHistoryRequest(null, null, borrowerName,
                null, null, null, "2026-11-14", null, 1));
        assertEquals(3, upperOnly.items().size());
        var lowerOnly = service.search(new RentalHistoryRequest(null, null, borrowerName,
                null, null, "2026-11-14", null, null, 1));
        assertEquals(3, lowerOnly.items().size());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 20, 21, 40, 41})
    void paginationHasNoMissingOrDuplicateRowsWhenSortKeysTie(int count) {
        List<Integer> expected = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            expected.add(insert(supplyId, NOW.minusHours(24), NOW.minusHours(23), borrowerName));
        }
        List<Integer> actual = new ArrayList<>();
        int lastPage = (count + 19) / 20;
        for (int page = 1; page <= Math.max(1, lastPage) + 1; page++) {
            var result = search(null, null, null, page);
            int remaining = Math.max(0, count - (page - 1) * 20);
            assertEquals(Math.min(20, remaining), result.items().size());
            assertEquals(page * 20 < count, result.hasNext());
            actual.addAll(ids(result));
        }
        assertEquals(expected, actual);
        assertEquals(actual.size(), new HashSet<>(actual).size());
        assertEquals(List.of(), ids(search(null, null, null, Integer.MAX_VALUE)));
    }

    @Test
    void orderUsesNameThenSupplyIdThenBorrowTimeThenLoanId() {
        Integer firstSupply = register("AAA");
        Integer secondSupply = register("AAA");
        Integer lastSupply = register("BBB");
        OffsetDateTime earlier = NOW.minusHours(48);
        OffsetDateTime later = NOW.minusHours(24);
        Integer last = insert(lastSupply, earlier, earlier.plusHours(1), borrowerName);
        Integer second = insert(secondSupply, earlier, earlier.plusHours(1), borrowerName);
        Integer laterLoan = insert(firstSupply, later, later.plusHours(1), borrowerName);
        Integer firstTie = insert(firstSupply, earlier, earlier.plusHours(1), borrowerName);
        Integer secondTie = insert(firstSupply, earlier, earlier.plusHours(1), borrowerName);
        assertEquals(List.of(firstTie, secondTie, laterLoan, second, last), ids(search(null, null, null, 1)));
    }

    @Test
    void queryWithoutConditionsExecutesAndReturnsAtMost20Rows() {
        var result = service.search(new RentalHistoryRequest(null, null, null, null, null, null, null, null, null));
        assertTrue(result.items().size() <= 20);
        if (result.hasNext()) {
            assertEquals(20, result.items().size());
        }
        assertFalse(search(Integer.MAX_VALUE, null, null, 1).hasNext());
    }

    private Integer register(String name) {
        return supplyService.register(new RegisterSupplyRequest(name, categoryId, null));
    }

    private Integer insert(Integer targetSupply, OffsetDateTime borrowedAt, OffsetDateTime returnedAt, String name) {
        return testMapper.insertHistoryLoan(targetSupply, name, borrowedAt, borrowedAt.plusHours(336), returnedAt);
    }

    private RentalHistoryResponse search(Integer targetSupply, String name, String status, Integer page) {
        return service.search(new RentalHistoryRequest(targetSupply, name, borrowerName,
                null, null, null, null, status, page));
    }

    private List<Integer> ids(RentalHistoryResponse response) {
        List<Integer> result = new ArrayList<>();
        for (RentalHistoryItem item : response.items()) {
            result.add(item.loanID());
        }
        return result;
    }
}
