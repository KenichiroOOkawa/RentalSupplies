package com.example.app.dto;

import java.time.OffsetDateTime;

public record RentalHistoryItem(Integer loanID, Integer supplyId, String supplyName, String borrowerName,
        OffsetDateTime borrow_at, String status, OffsetDateTime return_at) {
}
