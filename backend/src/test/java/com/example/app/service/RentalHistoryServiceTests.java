package com.example.app.service;

import com.example.app.validation.ValidationSupport;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.example.app.dto.RentalHistoryCondition;
import com.example.app.dto.RentalHistoryRequest;
import com.example.app.entity.RentalHistoryRow;
import com.example.app.exception.SupplyOperationException;
import com.example.app.mapper.RentalLogMapper;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static com.example.app.exception.SupplyOperationException.Reason.BAD_REQUEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RentalHistoryServiceTests {
    @RegisterExtension
    static final ValidationSupport validation = new ValidationSupport();
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-15T01:00:00Z");
    @Mock
    private RentalLogMapper mapper;
    private RentalHistoryService service;

    @BeforeEach
    void setUp() {
        service = new RentalHistoryService(mapper, Clock.fixed(NOW.toInstant(), ZoneOffset.UTC), validation.inputValidator());
    }

    @Test
    void omittedConditionsUsePageOneAndFetch21Rows() {
        when(mapper.findHistory(any())).thenReturn(List.of());
        var response = service.search(new RentalHistoryRequest(null, null, null, null, null, null, null, null, null));
        assertEquals(List.of(), response.items());
        assertFalse(response.hasNext());
        verify(mapper).findHistory(new RentalHistoryCondition(null, null, null, null, null, null, null,
                null, NOW, 0L, 21));
    }

    @Test
    void blankConditionsAreIgnored() {
        when(mapper.findHistory(any())).thenReturn(List.of());
        service.search(new RentalHistoryRequest(null, "　 ", " \t　\n", " ", "　", "", "\t", "　", null));
        verify(mapper).findHistory(new RentalHistoryCondition(null, null, null, null, null, null, null,
                null, NOW, 0L, 21));
    }

    @Test
    void namesDatesAndOffsetArePreparedForSql() {
        when(mapper.findHistory(any())).thenReturn(List.of());
        service.search(new RentalHistoryRequest(8, " 全角ＡＢＣ　", " 山 田　太\t郎\n",
                "2026-11-14", "2026-11-15", "2026-11-13", "2026-11-14", " RETURNED ", 2));
        var captor = ArgumentCaptor.forClass(RentalHistoryCondition.class);
        verify(mapper).findHistory(captor.capture());
        var condition = captor.getValue();
        assertEquals(8, condition.supplyId());
        assertEquals("全角ＡＢＣ", condition.supplyName());
        assertEquals("山田太郎", condition.borrowerName());
        assertEquals("RETURNED", condition.status());
        assertEquals(OffsetDateTime.parse("2026-11-14T00:00:00+09:00"), condition.borrowedFrom());
        assertEquals(OffsetDateTime.parse("2026-11-16T00:00:00+09:00"), condition.borrowedToExclusive());
        assertEquals(OffsetDateTime.parse("2026-11-13T00:00:00+09:00"), condition.returnedFrom());
        assertEquals(OffsetDateTime.parse("2026-11-15T00:00:00+09:00"), condition.returnedToExclusive());
        assertEquals(20L, condition.offset());
        assertEquals(21, condition.limit());
    }

    @Test
    void largePageNumberDoesNotOverflowOffset() {
        when(mapper.findHistory(any())).thenReturn(List.of());
        service.search(new RentalHistoryRequest(null, null, null, null, null, null, null, null, Integer.MAX_VALUE));
        var captor = ArgumentCaptor.forClass(RentalHistoryCondition.class);
        verify(mapper).findHistory(captor.capture());
        assertEquals(42949672920L, captor.getValue().offset());
    }

    @Test
    void statusesUseOneClockAndDeadlineEqualityIsOverdue() {
        OffsetDateTime borrowedAt = NOW.minusHours(24);
        when(mapper.findHistory(any())).thenReturn(List.of(
                new RentalHistoryRow(1, 8, "本", "山田太郎", borrowedAt, NOW.plusSeconds(1), null),
                new RentalHistoryRow(2, 9, "本", "山田太郎", borrowedAt, NOW, null),
                new RentalHistoryRow(3, 10, "本", "山田太郎", borrowedAt, NOW.minusSeconds(1), null),
                new RentalHistoryRow(4, 11, "本", "山田太郎", borrowedAt, NOW.minusSeconds(1), NOW.minusHours(1))));
        var items = service.search(new RentalHistoryRequest(null, null, null, null, null, null, null, null, 1)).items();
        assertEquals("ON_LOAN", items.get(0).status());
        assertEquals("OVERDUE", items.get(1).status());
        assertEquals("OVERDUE", items.get(2).status());
        assertEquals("RETURNED", items.get(3).status());
        assertNull(items.get(0).return_at());
        assertEquals(ZoneOffset.ofHours(9), items.get(0).borrow_at().getOffset());
        assertEquals(NOW.minusHours(1).toInstant(), items.get(3).return_at().toInstant());
    }

    static Stream<RentalHistoryRequest> invalidRequests() {
        return Stream.of(null,
                new RentalHistoryRequest(null, null, null, null, null, null, null, null, 0),
                new RentalHistoryRequest(null, null, null, null, null, null, null, null, -1),
                new RentalHistoryRequest(null, null, null, null, null, null, null, "invalid", 1),
                new RentalHistoryRequest(null, null, null, "2026-02-30", null, null, null, null, 1),
                new RentalHistoryRequest(null, null, null, null, "2026-11-15T00:00", null, null, null, 1),
                new RentalHistoryRequest(null, null, null, null, null, "invalid", null, null, 1),
                new RentalHistoryRequest(null, null, null, null, null, null, "2026-13-01", null, 1),
                new RentalHistoryRequest(null, null, null, "2026-11-15", "2026-11-14", null, null, null, 1),
                new RentalHistoryRequest(null, null, null, null, null, "2026-11-15", "2026-11-14", null, 1));
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    void invalidInputIsRejectedBeforeDatabaseAccess(RentalHistoryRequest request) {
        var exception = assertThrows(SupplyOperationException.class, new Executable() {
            @Override
            public void execute() {
                service.search(request);
            }
        });
        assertEquals(BAD_REQUEST, exception.getReason());
        verifyNoInteractions(mapper);
    }
}
