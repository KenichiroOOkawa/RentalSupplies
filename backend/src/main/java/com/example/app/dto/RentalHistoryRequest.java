package com.example.app.dto;

import com.example.app.validation.ValidHistoryFilters;
import jakarta.validation.constraints.Min;

@ValidHistoryFilters
public record RentalHistoryRequest(Integer supplyID, String supplyName, String borrowerName,
        String borrowedFrom, String borrowedTo, String returnedFrom, String returnedTo,
        String status, @Min(value = 1, message = "ページ番号は1以上を指定してください") Integer page) {
}
