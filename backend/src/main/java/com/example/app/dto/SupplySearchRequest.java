package com.example.app.dto;

import jakarta.validation.constraints.AssertTrue;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.Pattern;

public record SupplySearchRequest(
        @Pattern(regexp = "\\p{javaWhitespace}*(partial|exact)?\\p{javaWhitespace}*",
                message = "検索方式はpartialまたはexactを指定してください") String nameMatch,
        String supplyName, Integer categoryId, Integer alternateCategoryId) {

    @AssertTrue(message = "カテゴリIDの指定が一致していません")
    @JsonIgnore
    public boolean isCategorySelectionConsistent() {
        return categoryId == null || alternateCategoryId == null || categoryId.equals(alternateCategoryId);
    }
}
