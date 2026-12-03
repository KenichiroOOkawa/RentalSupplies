package com.example.app.dto;

import java.util.List;

public record RentalHistoryResponse(List<RentalHistoryItem> items, boolean hasNext) {
}
