package com.example.app.service;

import com.example.app.dto.BorrowSupplyRequest;
import com.example.app.dto.BorrowSupplyResponse;
import com.example.app.entity.RentalLog;
import com.example.app.exception.BorrowException;
import com.example.app.mapper.RentalLogMapper;
import com.example.app.mapper.SupplyMapper;
import com.example.app.validation.InputValidator;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.example.app.exception.BorrowException.Reason.INVALID_REQUEST;
import static com.example.app.exception.BorrowException.Reason.SUPPLY_ALREADY_ON_LOAN;
import static com.example.app.exception.BorrowException.Reason.SUPPLY_NOT_FOUND;

@Service
public class BorrowService {
    private final SupplyMapper supplyMapper;
    private final RentalLogMapper rentalLogMapper;
    private final Clock clock;
    private final InputValidator inputValidator;

    public BorrowService(SupplyMapper supplyMapper, RentalLogMapper rentalLogMapper, Clock clock,
            InputValidator inputValidator) {
        this.supplyMapper = supplyMapper;
        this.rentalLogMapper = rentalLogMapper;
        this.clock = clock;
        this.inputValidator = inputValidator;
    }

    @Transactional
    public BorrowSupplyResponse borrow(BorrowSupplyRequest request) {
        String error = inputValidator.error(request);
        if (error != null) {
            throw new BorrowException(INVALID_REQUEST, error);
        }
        String borrowerName = request.borrowerName() == null ? ""
                : request.borrowerName().replaceAll("[\\p{javaWhitespace}\\p{Z}]", "");
        if (!supplyMapper.existsById(request.supplyID())) {
            throw new BorrowException(SUPPLY_NOT_FOUND, "指定した備品が見つかりません");
        }

        // PostgreSQLの保存精度へ揃え、応答と保存日時を一致させる。
        OffsetDateTime borrowAt = OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC)
                .truncatedTo(ChronoUnit.MICROS);
        OffsetDateTime dueAt = borrowAt.plusHours(336);
        RentalLog rentalLog = new RentalLog();
        rentalLog.setSupplyId(request.supplyID());
        rentalLog.setBorrowerName(borrowerName);
        rentalLog.setBorrowAt(borrowAt);
        rentalLog.setDueAt(dueAt);

        if (rentalLogMapper.insertOpenLoan(rentalLog) == 0) {
            throw new BorrowException(SUPPLY_ALREADY_ON_LOAN,
                    "この備品は貸出中です。同じタイミングでの他の貸出申請や二重送信による競合を含みます。最新の一覧を確認してください");
        }
        ZoneOffset japanOffset = ZoneOffset.ofHours(9);
        return new BorrowSupplyResponse(rentalLog.getLoanId(), borrowAt.withOffsetSameInstant(japanOffset),
                dueAt.withOffsetSameInstant(japanOffset));
    }
}
