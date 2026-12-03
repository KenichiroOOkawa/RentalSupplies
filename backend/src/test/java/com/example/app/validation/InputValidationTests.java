package com.example.app.validation;

import com.example.app.dto.BorrowSupplyRequest;
import com.example.app.dto.ModifySupplyRequest;
import com.example.app.dto.RegisterSupplyRequest;
import com.example.app.dto.RentalHistoryRequest;
import com.example.app.dto.ReturnSupplyRequest;
import com.example.app.dto.SupplySearchRequest;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class InputValidationTests {
    @RegisterExtension
    static final ValidationSupport validation = new ValidationSupport();

    static Stream<Object> validRequests() {
        return Stream.of(
                new RegisterSupplyRequest("　備品　", 1, null),
                new RegisterSupplyRequest("備品", null, "　新カテゴリ　"),
                new ModifySupplyRequest("　備品　", 1, 1),
                new BorrowSupplyRequest(" 山　田\t太郎 ", 1),
                new ReturnSupplyRequest(1),
                new SupplySearchRequest(null, null, null, null),
                new SupplySearchRequest("　exact\t", null, 1, 1),
                new RentalHistoryRequest(null, null, null, null, null, null, null, null, null),
                new RentalHistoryRequest(null, null, null, "2028-02-29", "2028-02-29", "　", "", " RETURNED ", 1));
    }

    @ParameterizedTest
    @MethodSource("validRequests")
    void validInputsKeepTheirExistingAcceptanceRules(Object request) {
        assertNull(validation.inputValidator().error(request));
    }

    static Stream<Object> invalidRequests() {
        return Stream.of(null,
                new RegisterSupplyRequest("　\t", 1, null),
                new RegisterSupplyRequest("備品", null, "　\n"),
                new RegisterSupplyRequest("備品", 1, "新カテゴリ"),
                new RegisterSupplyRequest("備品", null, null),
                new ModifySupplyRequest("備品", 0, 1),
                new BorrowSupplyRequest("\u00a0　\t", 1),
                new ReturnSupplyRequest(null),
                new SupplySearchRequest("invalid", null, null, null),
                new SupplySearchRequest("partial", null, 1, 2),
                new RentalHistoryRequest(null, null, null, "2026-02-29", null, null, null, null, 1),
                new RentalHistoryRequest(null, null, null, null, null, "2026-11-16", "2026-11-15", null, 1));
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    void beanConstraintsRejectInvalidInputs(Object request) {
        assertNotNull(validation.inputValidator().error(request));
    }

    @Test
    void historyBlankFiltersAndLargePageRemainValid() {
        assertNull(validation.inputValidator().error(new RentalHistoryRequest(null, null, null,
                "　", "\t", "", null, "　", Integer.MAX_VALUE)));
    }
}
