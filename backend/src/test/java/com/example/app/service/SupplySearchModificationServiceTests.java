package com.example.app.service;

import com.example.app.validation.ValidationSupport;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.example.app.dto.ModifySupplyRequest;
import com.example.app.dto.SupplySearchCondition;
import com.example.app.entity.Supply;
import com.example.app.exception.SupplyOperationException;
import com.example.app.mapper.CategoryMapper;
import com.example.app.mapper.SupplyMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static com.example.app.exception.SupplyOperationException.Reason.BAD_REQUEST;
import static com.example.app.exception.SupplyOperationException.Reason.SUPPLY_FALLED;
import static com.example.app.exception.SupplyOperationException.Reason.SUPPLY_NOT_FOUND;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupplySearchModificationServiceTests {
    @RegisterExtension
    static final ValidationSupport validation = new ValidationSupport();
    @Mock
    private CategoryMapper categoryMapper;
    @Mock
    private SupplyMapper supplyMapper;
    private SupplyService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-14T10:00:00Z"), ZoneOffset.UTC);
        service = new SupplyService(categoryMapper, supplyMapper, clock, validation.inputValidator());
    }

    @Test
    void omittedSearchConditionsUsePartialAndReturnEmptyList() {
        when(supplyMapper.search(any())).thenReturn(List.of());
        assertEquals(List.of(), service.search(null, null, null, null));
        verify(supplyMapper).search(new SupplySearchCondition("partial", null, null));
    }

    @Test
    void partialSearchEscapesWildcardsAndEscapeCharacter() {
        when(supplyMapper.search(any())).thenReturn(List.of());
        service.search("partial", "　A!_% ", null, 3);
        verify(supplyMapper).search(new SupplySearchCondition("partial", "A!!!_!%", 3));
    }

    @Test
    void exactSearchKeepsLiteralCharactersAndAllowsMatchingAliases() {
        when(supplyMapper.search(any())).thenReturn(List.of());
        service.search("exact", " A!_%　", 3, 3);
        verify(supplyMapper).search(new SupplySearchCondition("exact", "A!_%", 3));
    }

    @Test
    void conflictingCategoryAliasesAreRejected() {
        var exception = assertThrows(SupplyOperationException.class,
                new Executable() {
                    @Override
                    public void execute() {
                        service.search(null, null, 1, 2);
                    }
                });
        assertEquals(BAD_REQUEST, exception.getReason());
        verifyNoInteractions(categoryMapper, supplyMapper);
    }

    @Test
    void unsupportedMatchModeIsRejected() {
        var exception = assertThrows(SupplyOperationException.class,
                new Executable() {
                    @Override
                    public void execute() {
                        service.search("invalid", null, null, null);
                    }
                });
        assertEquals(BAD_REQUEST, exception.getReason());
        verifyNoInteractions(categoryMapper, supplyMapper);
    }

    static Stream<ModifySupplyRequest> invalidModifications() {
        return Stream.of(
                null,
                new ModifySupplyRequest(null, 1, 1),
                new ModifySupplyRequest("", 1, 1),
                new ModifySupplyRequest(" \t　", 1, 1),
                new ModifySupplyRequest("本", null, 1),
                new ModifySupplyRequest("本", 0, 1),
                new ModifySupplyRequest("本", 1, null),
                new ModifySupplyRequest("本", 1, -1));
    }

    @ParameterizedTest
    @MethodSource("invalidModifications")
    void invalidModificationIsRejectedBeforeDatabaseAccess(ModifySupplyRequest request) {
        var exception = assertThrows(SupplyOperationException.class, new Executable() {
            @Override
            public void execute() {
                service.modify(request);
            }
        });
        assertEquals(SUPPLY_FALLED, exception.getReason());
        verifyNoInteractions(categoryMapper, supplyMapper);
    }

    @Test
    void modificationTrimsNameAndKeepsTheSupplyId() {
        when(supplyMapper.existsById(8)).thenReturn(true);
        when(categoryMapper.existsById(3)).thenReturn(true);
        when(supplyMapper.update(any())).thenReturn(1);
        var result = service.modify(new ModifySupplyRequest("　Java 入門 ", 3, 8));
        var captor = ArgumentCaptor.forClass(Supply.class);
        verify(supplyMapper).update(captor.capture());
        assertEquals("Java 入門", captor.getValue().getSupplyName());
        assertEquals(3, captor.getValue().getCategoryId());
        assertEquals(8, result.supplyID());
    }

    @Test
    void missingSupplyUsesNotFound() {
        when(supplyMapper.existsById(8)).thenReturn(false);
        var exception = assertThrows(SupplyOperationException.class,
                new Executable() {
                    @Override
                    public void execute() {
                        service.modify(new ModifySupplyRequest("本", 3, 8));
                    }
                });
        assertEquals(SUPPLY_NOT_FOUND, exception.getReason());
        verifyNoInteractions(categoryMapper);
    }

    @Test
    void missingCategoryUsesModificationError() {
        when(supplyMapper.existsById(8)).thenReturn(true);
        when(categoryMapper.existsById(3)).thenReturn(false);
        var exception = assertThrows(SupplyOperationException.class,
                new Executable() {
                    @Override
                    public void execute() {
                        service.modify(new ModifySupplyRequest("本", 3, 8));
                    }
                });
        assertEquals(SUPPLY_FALLED, exception.getReason());
    }

    @Test
    void supplyDisappearingBeforeUpdateUsesNotFound() {
        when(supplyMapper.existsById(8)).thenReturn(true);
        when(categoryMapper.existsById(3)).thenReturn(true);
        when(supplyMapper.update(any())).thenReturn(0);
        var exception = assertThrows(SupplyOperationException.class,
                new Executable() {
                    @Override
                    public void execute() {
                        service.modify(new ModifySupplyRequest("本", 3, 8));
                    }
                });
        assertEquals(SUPPLY_NOT_FOUND, exception.getReason());
    }
}
