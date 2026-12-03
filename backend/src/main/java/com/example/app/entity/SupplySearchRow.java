package com.example.app.entity;

import java.time.OffsetDateTime;

public record SupplySearchRow(Integer supplyId, String supplyName, Integer categoryId,
        String categoryName, Integer activeLoanId, OffsetDateTime dueAt) {
}
