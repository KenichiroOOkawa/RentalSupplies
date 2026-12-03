package com.example.app.dto;

import jakarta.validation.constraints.AssertTrue;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

public record RegisterSupplyRequest(
        @NotBlank(message = "備品名を入力してください") String supplyName,
        @Positive(message = "存在するカテゴリを指定してください") Integer categoryID,
        @Pattern(regexp = "(?s).*[^\\p{javaWhitespace}].*", message = "新カテゴリ名を入力してください")
        String newCategoryName) {

    @AssertTrue(message = "既存カテゴリと新カテゴリ名のどちらか一方を指定してください")
    @JsonIgnore
    public boolean isCategorySelectionValid() {
        return (categoryID != null) != (newCategoryName != null);
    }
}
