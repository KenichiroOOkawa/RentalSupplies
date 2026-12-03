package com.example.app.service;

import com.example.app.dto.ModifySupplyRequest;
import com.example.app.dto.RegisterSupplyRequest;
import com.example.app.dto.SupplySearchResponse;
import com.example.app.exception.SupplyOperationException;
import com.example.app.mapper.RegistrationTestMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.NoSuchElementException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import static com.example.app.exception.SupplyOperationException.Reason.SUPPLY_FALLED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@SpringBootTest
@Transactional
class SupplySearchModificationIntegrationTests {
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-14T10:00:00Z");

    @Autowired
    private SupplyService service;
    @Autowired
    private CategoryService categoryService;
    @Autowired
    private RegistrationTestMapper testMapper;
    @MockitoBean
    private Clock clock;

    private Integer categoryA;
    private Integer categoryB;
    private Integer fullWidthId;
    private Integer suffixId;
    private Integer otherCategoryId;
    private Integer specialId;
    private Integer fullKanaId;
    private Integer halfKanaId;
    private Integer lowerCaseId;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(Instant.parse("2026-11-14T10:00:00Z"));
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        String token = UUID.randomUUID().toString();
        String categoryNameA = "検索編集A-" + token;
        String categoryNameB = "検索編集B-" + token;
        fullWidthId = service.register(new RegisterSupplyRequest("ＡＢＣ１２３", null, categoryNameA));
        categoryA = testMapper.findCategoryByName(categoryNameA).getCategoryId();
        suffixId = register("ABC123-extra", categoryA);
        otherCategoryId = service.register(new RegisterSupplyRequest("ABC123", null, categoryNameB));
        categoryB = testMapper.findCategoryByName(categoryNameB).getCategoryId();
        specialId = register("a_b%!", categoryA);
        fullKanaId = register("カナ", categoryA);
        halfKanaId = register("ｶﾅ", categoryA);
        lowerCaseId = register("abc123", categoryA);
    }

    @Test
    void dynamicSqlSupportsNoConditionsAndEachConditionCombination() {
        Set<Integer> allIds = ids(service.search(null, null, null, null));
        assertTrue(allIds.containsAll(Set.of(fullWidthId, suffixId, otherCategoryId, specialId,
                fullKanaId, halfKanaId, lowerCaseId)));
        assertEquals(Set.of(fullWidthId, suffixId, specialId, fullKanaId, halfKanaId, lowerCaseId),
                ids(service.search(null, "　 \t", categoryA, null)));
        Set<Integer> nameOnlyIds = ids(service.search("partial", " ABC１２３　", null, null));
        assertTrue(nameOnlyIds.containsAll(Set.of(fullWidthId, suffixId, otherCategoryId)));
        assertFalse(nameOnlyIds.contains(lowerCaseId));
        assertEquals(Set.of(fullWidthId, suffixId),
                ids(service.search("partial", "ABC123", categoryA, null)));
        assertEquals(Set.of(otherCategoryId), ids(service.search("exact", "ABC123", null, categoryB)));
        assertEquals(List.of(), service.search(null, null, Integer.MAX_VALUE, null));
    }

    @Test
    void exactSearchNormalizesOnlyAlphanumericWidth() {
        assertEquals(Set.of(fullWidthId), ids(service.search("exact", "ABC123", categoryA, null)));
        assertEquals(Set.of(fullWidthId), ids(service.search("exact", "ＡＢＣ１２３", categoryA, null)));
        assertEquals(Set.of(lowerCaseId), ids(service.search("exact", "abc123", categoryA, null)));
        assertEquals(Set.of(fullKanaId), ids(service.search("exact", "カナ", categoryA, null)));
        assertEquals(Set.of(halfKanaId), ids(service.search("exact", "ｶﾅ", categoryA, null)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"%", "_", "!"})
    void partialSearchTreatsWildcardsAsLiteralCharacters(String name) {
        assertEquals(Set.of(specialId), ids(service.search("partial", name, categoryA, null)));
    }

    @Test
    void sqlLikeInputIsBoundAsAValue() {
        assertEquals(List.of(), service.search("partial", "' OR 1=1 --", categoryA, null));
        assertEquals(Set.of(specialId), ids(service.search("exact", "a_b%!", categoryA, null)));
    }

    @Test
    void resultsAreOrderedByCategoryNameSupplyNameThenId() {
        String token = UUID.randomUUID().toString();
        Integer aFirst = service.register(new RegisterSupplyRequest("AAA", null, "順序A-" + token));
        Integer orderedCategoryA = testMapper.findSupplyById(aFirst).getCategoryId();
        Integer aSecond = register("AAA", orderedCategoryA);
        Integer b = register("BBB", orderedCategoryA);
        Integer other = service.register(new RegisterSupplyRequest("AAA", null, "順序B-" + token));
        Set<Integer> selectedIds = Set.of(aFirst, aSecond, b, other);
        List<Integer> ordered = new ArrayList<>();
        for (SupplySearchResponse result : service.search(null, null, null, null)) {
            if (selectedIds.contains(result.supplyId())) {
                ordered.add(result.supplyId());
            }
        }
        assertEquals(List.of(aFirst, aSecond, b, other), ordered);
    }

    @Test
    void onlyOpenLoanIsJoinedAndOverdueIncludesTheDeadline() {
        Integer oldLoanId = loan(fullWidthId, NOW.minusHours(500), NOW.minusHours(450));
        Integer activeLoanId = loan(fullWidthId, NOW.plusSeconds(1), null);
        Integer boundaryLoanId = loan(suffixId, NOW, null);
        loan(otherCategoryId, NOW.minusSeconds(1), null);
        var rows = service.search(null, null, null, null);
        long matchingRows = 0;
        for (SupplySearchResponse result : rows) {
            if (result.supplyId().equals(fullWidthId)) {
                matchingRows++;
            }
        }
        assertEquals(1, matchingRows);
        var current = row(rows, fullWidthId);
        assertEquals(activeLoanId, current.activeLoanId());
        assertFalse(current.activeLoanId().equals(oldLoanId));
        assertEquals("ON_LOAN", current.status());
        assertFalse(current.overdue());
        assertEquals(ZoneOffset.ofHours(9), current.dueAt().getOffset());
        assertEquals(NOW.plusSeconds(1).toInstant(), current.dueAt().toInstant());
        assertEquals(boundaryLoanId, row(rows, suffixId).activeLoanId());
        assertTrue(row(rows, suffixId).overdue());
        assertTrue(row(rows, otherCategoryId).overdue());
        var available = row(rows, specialId);
        assertEquals("AVAILABLE", available.status());
        assertFalse(available.overdue());
        assertNull(available.activeLoanId());
        assertNull(available.dueAt());
    }

    @Test
    void returnedLoanDoesNotMakeSupplyOnLoan() {
        loan(fullWidthId, NOW.minusHours(500), NOW.minusHours(450));
        var result = row(service.search(null, null, categoryA, null), fullWidthId);
        assertEquals("AVAILABLE", result.status());
        assertNull(result.activeLoanId());
        assertNull(result.dueAt());
        assertFalse(result.overdue());
    }

    @Test
    void modificationChangesNameAndCategoryWhilePreservingAllLoans() {
        Integer oldLoan = loan(fullWidthId, NOW.minusHours(500), NOW.minusHours(450));
        Integer activeLoan = loan(fullWidthId, NOW.plusHours(1), null);
        var oldSnapshot = testMapper.findLoan(oldLoan);
        var activeSnapshot = testMapper.findLoan(activeLoan);
        int categoryCount = categoryService.findAll().size();

        var response = service.modify(new ModifySupplyRequest("　変更後の備品 \t", categoryB, fullWidthId));

        assertEquals("変更後の備品", response.supplyName());
        assertEquals(fullWidthId, response.supplyID());
        assertEquals(categoryB, response.categoryID());
        assertEquals(categoryB, testMapper.findSupplyById(fullWidthId).getCategoryId());
        assertEquals(oldSnapshot, testMapper.findLoan(oldLoan));
        assertEquals(activeSnapshot, testMapper.findLoan(activeLoan));
        assertEquals(categoryCount, categoryService.findAll().size());
        assertFalse(ids(service.search(null, null, categoryA, null)).contains(fullWidthId));
        var result = row(service.search("exact", "変更後の備品", categoryB, null), fullWidthId);
        assertEquals(activeLoan, result.activeLoanId());
        assertEquals("ON_LOAN", result.status());
    }

    @Test
    void invalidCategoryDoesNotChangeStoredSupply() {
        var before = testMapper.findSupplyById(fullWidthId);
        var exception = assertThrows(SupplyOperationException.class,
                new Executable() {
                    @Override
                    public void execute() {
                        service.modify(new ModifySupplyRequest("変更しない", Integer.MAX_VALUE, fullWidthId));
                    }
                });
        assertEquals(SUPPLY_FALLED, exception.getReason());
        var after = testMapper.findSupplyById(fullWidthId);
        assertEquals(before.getSupplyName(), after.getSupplyName());
        assertEquals(before.getCategoryId(), after.getCategoryId());
    }

    private Integer register(String name, Integer categoryId) {
        return service.register(new RegisterSupplyRequest(name, categoryId, null));
    }

    private Integer loan(Integer supplyId, OffsetDateTime dueAt, OffsetDateTime returnAt) {
        return testMapper.insertLoan(supplyId, dueAt.minusHours(336), dueAt, returnAt);
    }

    private Set<Integer> ids(List<SupplySearchResponse> rows) {
        List<Integer> values = new ArrayList<>();
        for (SupplySearchResponse result : rows) {
            values.add(result.supplyId());
        }
        assertEquals(values.size(), new HashSet<>(values).size());
        return new HashSet<>(values);
    }

    private SupplySearchResponse row(List<SupplySearchResponse> rows, Integer supplyId) {
        for (SupplySearchResponse item : rows) {
            if (item.supplyId().equals(supplyId)) {
                return item;
            }
        }
        throw new NoSuchElementException();
    }
}
