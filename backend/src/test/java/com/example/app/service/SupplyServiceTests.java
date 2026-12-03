package com.example.app.service;

import com.example.app.validation.ValidationSupport;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.example.app.dto.RegisterSupplyRequest;
import com.example.app.exception.SupplyRegistrationException;
import com.example.app.mapper.CategoryMapper;
import com.example.app.mapper.SupplyMapper;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static com.example.app.exception.SupplyRegistrationException.Reason.REGIST_FALLED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupplyServiceTests {
    @RegisterExtension
    static final ValidationSupport validation = new ValidationSupport();
    @Mock
    private CategoryMapper categoryMapper;
    @Mock
    private SupplyMapper supplyMapper;
    private SupplyService service;

    @BeforeEach
    void setUp() {
        service = new SupplyService(categoryMapper, supplyMapper, java.time.Clock.systemUTC(), validation.inputValidator());
    }

    static Stream<RegisterSupplyRequest> invalidRequests() {
        return Stream.of(
                null,
                new RegisterSupplyRequest(null, 1, null),
                new RegisterSupplyRequest("", 1, null),
                new RegisterSupplyRequest(" \t\n　", 1, null),
                new RegisterSupplyRequest("本", null, null),
                new RegisterSupplyRequest("本", 1, "新カテゴリ"),
                new RegisterSupplyRequest("本", 1, ""),
                new RegisterSupplyRequest("本", null, ""),
                new RegisterSupplyRequest("本", null, " \t　"),
                new RegisterSupplyRequest("本", 0, null),
                new RegisterSupplyRequest("本", -1, null));
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    void invalidInputIsRejectedBeforeDatabaseAccess(RegisterSupplyRequest request) {
        var exception = assertThrows(SupplyRegistrationException.class, new Executable() {
            @Override
            public void execute() {
                service.register(request);
            }
        });
        assertEquals(REGIST_FALLED, exception.getReason());
        verifyNoInteractions(categoryMapper, supplyMapper);
    }

    @Test
    void missingCategoryIsRejectedBeforeSupplyInsert() {
        when(categoryMapper.existsById(99)).thenReturn(false);
        var exception = assertThrows(SupplyRegistrationException.class,
                new Executable() {
                    @Override
                    public void execute() {
                        service.register(new RegisterSupplyRequest("本", 99, null));
                    }
                });
        assertEquals(REGIST_FALLED, exception.getReason());
        verifyNoInteractions(supplyMapper);
    }
}
