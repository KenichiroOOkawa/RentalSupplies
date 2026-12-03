package com.example.app.dto;

import java.time.OffsetDateTime;

public record ReturnSupplyResponse(Integer loanID, OffsetDateTime returnDate) {
}
