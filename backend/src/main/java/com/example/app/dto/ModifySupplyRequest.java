package com.example.app.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ModifySupplyRequest(
        @NotBlank(message = "備品ID・備品名・既存カテゴリを指定してください") String supplyName,
        @NotNull(message = "備品ID・備品名・既存カテゴリを指定してください")
        @Positive(message = "備品ID・備品名・既存カテゴリを指定してください") Integer categoryID,
        @NotNull(message = "備品ID・備品名・既存カテゴリを指定してください")
        @Positive(message = "備品ID・備品名・既存カテゴリを指定してください") Integer supplyID) {
}
