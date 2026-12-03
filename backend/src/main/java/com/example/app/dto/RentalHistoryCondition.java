package com.example.app.dto;

import java.time.OffsetDateTime;

public record RentalHistoryCondition(Integer supplyId, String supplyName, String borrowerName,
        OffsetDateTime borrowedFrom, OffsetDateTime borrowedToExclusive,
        OffsetDateTime returnedFrom, OffsetDateTime returnedToExclusive,
        String status, OffsetDateTime now, long offset, int limit) {
}
