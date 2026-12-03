package com.example.app.service;

import com.example.app.dto.ReturnSupplyResponse;
import com.example.app.dto.ReturnSupplyRequest;
import com.example.app.validation.InputValidator;
import com.example.app.entity.RentalLog;
import com.example.app.exception.ReturnException;
import com.example.app.mapper.RentalLogMapper;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.example.app.exception.ReturnException.Reason.BAD_REQUEST;
import static com.example.app.exception.ReturnException.Reason.LOAN_ALREADY_RETURNED;
import static com.example.app.exception.ReturnException.Reason.LOAN_NOT_FOUND;

@Service
public class ReturnService {
    private final RentalLogMapper rentalLogMapper;
    private final Clock clock;
    private final InputValidator inputValidator;

    public ReturnService(RentalLogMapper rentalLogMapper, Clock clock, InputValidator inputValidator) {
        this.rentalLogMapper = rentalLogMapper;
        this.clock = clock;
        this.inputValidator = inputValidator;
    }

    @Transactional
    public ReturnSupplyResponse returnLoan(Integer loanId) {
        String error = inputValidator.error(new ReturnSupplyRequest(loanId));
        if (error != null) {
            throw new ReturnException(BAD_REQUEST, error);
        }
        RentalLog loan = rentalLogMapper.findByIdForUpdate(loanId);
        if (loan == null) {
            throw new ReturnException(LOAN_NOT_FOUND, "指定した貸出記録が見つかりません");
        }
        if (loan.getReturnAt() != null) {
            throw new ReturnException(LOAN_ALREADY_RETURNED,
                    "この貸出記録は既に返却済みです。最新の一覧を確認してください");
        }

        // ロック取得後の日時を、貸出と同じDB保存精度で記録する。
        OffsetDateTime returnAt = OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC)
                .truncatedTo(ChronoUnit.MICROS);
        if (rentalLogMapper.updateReturnAt(loanId, returnAt) == 0) {
            throw new ReturnException(LOAN_ALREADY_RETURNED,
                    "この貸出記録は既に返却済みです。最新の一覧を確認してください");
        }
        return new ReturnSupplyResponse(loanId, returnAt.withOffsetSameInstant(ZoneOffset.ofHours(9)));
    }
}
