package com.example.app.service;

import com.example.app.dto.RentalHistoryCondition;
import com.example.app.dto.RentalHistoryItem;
import com.example.app.dto.RentalHistoryRequest;
import com.example.app.dto.RentalHistoryResponse;
import com.example.app.entity.RentalHistoryRow;
import com.example.app.exception.SupplyOperationException;
import com.example.app.mapper.RentalLogMapper;
import com.example.app.validation.InputValidator;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.example.app.exception.SupplyOperationException.Reason.BAD_REQUEST;

@Service
public class RentalHistoryService {
    private static final int PAGE_SIZE = 20;
    private static final ZoneOffset JAPAN_OFFSET = ZoneOffset.ofHours(9);

    private final RentalLogMapper rentalLogMapper;
    private final Clock clock;
    private final InputValidator inputValidator;

    public RentalHistoryService(RentalLogMapper rentalLogMapper, Clock clock, InputValidator inputValidator) {
        this.rentalLogMapper = rentalLogMapper;
        this.clock = clock;
        this.inputValidator = inputValidator;
    }

    @Transactional(readOnly = true)
    public RentalHistoryResponse search(RentalHistoryRequest request) {
        String error = inputValidator.error(request);
        if (error != null) {
            throw new SupplyOperationException(BAD_REQUEST, error);
        }
        int page = request.page() == null ? 1 : request.page();
        String status = stripToNull(request.status());
        LocalDate borrowedFrom = parseDate(request.borrowedFrom());
        LocalDate borrowedTo = parseDate(request.borrowedTo());
        LocalDate returnedFrom = parseDate(request.returnedFrom());
        LocalDate returnedTo = parseDate(request.returnedTo());
        String borrowerName = request.borrowerName() == null ? null
                : stripToNull(request.borrowerName().replaceAll("[\\p{javaWhitespace}\\p{Z}]", ""));

        // 絞り込みと表示状態の判定には、同じ現在日時を使用する。
        OffsetDateTime now = OffsetDateTime.now(clock);
        long offset = (page - 1L) * PAGE_SIZE;
        var condition = new RentalHistoryCondition(request.supplyID(), stripToNull(request.supplyName()),
                borrowerName, startOfDay(borrowedFrom), nextDayStart(borrowedTo),
                startOfDay(returnedFrom), nextDayStart(returnedTo), status, now, offset, PAGE_SIZE + 1);
        List<RentalHistoryRow> rows = rentalLogMapper.findHistory(condition);
        boolean hasNext = rows.size() > PAGE_SIZE;
        List<RentalHistoryItem> items = new ArrayList<>();
        for (int index = 0; index < Math.min(rows.size(), PAGE_SIZE); index++) {
            RentalHistoryRow row = rows.get(index);
            String itemStatus = "ON_LOAN";
            if (row.returnAt() != null) {
                itemStatus = "RETURNED";
            } else if (!now.isBefore(row.dueAt())) {
                itemStatus = "OVERDUE";
            }
            items.add(new RentalHistoryItem(row.loanId(), row.supplyId(), row.supplyName(), row.borrowerName(),
                    row.borrowAt().withOffsetSameInstant(JAPAN_OFFSET), itemStatus,
                    row.returnAt() == null ? null : row.returnAt().withOffsetSameInstant(JAPAN_OFFSET)));
        }
        return new RentalHistoryResponse(List.copyOf(items), hasNext);
    }

    private String stripToNull(String value) {
        if (value == null || value.strip().isEmpty()) {
            return null;
        }
        return value.strip();
    }

    private LocalDate parseDate(String value) {
        String date = stripToNull(value);
        return date == null ? null : LocalDate.parse(date);
    }

    private OffsetDateTime startOfDay(LocalDate date) {
        return date == null ? null : date.atStartOfDay().atOffset(JAPAN_OFFSET);
    }

    private OffsetDateTime nextDayStart(LocalDate date) {
        return date == null ? null : startOfDay(date.plusDays(1));
    }
}
