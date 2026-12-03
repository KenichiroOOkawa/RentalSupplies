package com.example.app.dto;

import java.time.OffsetDateTime;

public record SupplySearchResponse(Integer supplyId, String supplyName, Integer categoryID,
        String categoryName, String status, Integer activeLoanId, OffsetDateTime dueAt, boolean overdue) {
}
