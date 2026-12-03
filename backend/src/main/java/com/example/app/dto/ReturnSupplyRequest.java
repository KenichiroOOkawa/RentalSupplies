package com.example.app.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ReturnSupplyRequest(
        @NotNull(message = "有効な貸出IDを指定してください")
        @Positive(message = "有効な貸出IDを指定してください") Integer loanId) {
}
