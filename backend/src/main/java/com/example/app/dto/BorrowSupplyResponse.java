package com.example.app.dto;

import java.time.OffsetDateTime;

public record BorrowSupplyResponse(Integer loanID, OffsetDateTime borrowStartDate,
        OffsetDateTime expectedReturnDate) {
}
