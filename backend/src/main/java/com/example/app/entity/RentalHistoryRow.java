package com.example.app.entity;

import java.time.OffsetDateTime;

public record RentalHistoryRow(Integer loanId, Integer supplyId, String supplyName, String borrowerName,
        OffsetDateTime borrowAt, OffsetDateTime dueAt, OffsetDateTime returnAt) {
}
