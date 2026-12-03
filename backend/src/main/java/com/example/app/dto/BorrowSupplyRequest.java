package com.example.app.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

public record BorrowSupplyRequest(
        @NotBlank(message = "借りる人の氏名を入力してください")
        @Pattern(regexp = "(?s).*[^\\p{javaWhitespace}\\p{Z}].*", message = "借りる人の氏名を入力してください")
        String borrowerName,
        @NotNull(message = "有効な備品IDを指定してください")
        @Positive(message = "有効な備品IDを指定してください") Integer supplyID) {
}
