package com.example.app.validation;

import com.example.app.dto.RentalHistoryRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Set;

public class HistoryFiltersValidator implements ConstraintValidator<ValidHistoryFilters, RentalHistoryRequest> {
    private static final Set<String> STATUSES = Set.of("ON_LOAN", "OVERDUE", "RETURNED", "UNRETURNED");

    @Override
    public boolean isValid(RentalHistoryRequest request, ConstraintValidatorContext context) {
        if (request == null) {
            return true;
        }
        String status = request.status();
        if (status != null && !status.strip().isEmpty() && !STATUSES.contains(status.strip())) {
            return invalid(context, "履歴の状態指定が不正です");
        }
        try {
            LocalDate borrowedFrom = parseDate(request.borrowedFrom());
            LocalDate borrowedTo = parseDate(request.borrowedTo());
            LocalDate returnedFrom = parseDate(request.returnedFrom());
            LocalDate returnedTo = parseDate(request.returnedTo());
            if (isReversed(borrowedFrom, borrowedTo) || isReversed(returnedFrom, returnedTo)) {
                return invalid(context, "日付範囲の開始日は終了日以前を指定してください");
            }
            return true;
        } catch (DateTimeParseException exception) {
            return invalid(context, "日付はYYYY-MM-DD形式の実在する日付を指定してください");
        }
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.strip().isEmpty()) {
            return null;
        }
        String date = value.strip();
        if (date.length() != 10) {
            throw new DateTimeParseException("YYYY-MM-DD", date, 0);
        }
        return LocalDate.parse(date);
    }

    private boolean isReversed(LocalDate from, LocalDate to) {
        return from != null && to != null && from.isAfter(to);
    }

    private boolean invalid(ConstraintValidatorContext context, String message) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(message).addConstraintViolation();
        return false;
    }
}
