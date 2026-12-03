package com.example.app.mapper;

import com.example.app.entity.RentalLog;
import com.example.app.entity.RentalHistoryRow;
import com.example.app.dto.RentalHistoryCondition;
import java.util.List;
import java.time.OffsetDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface RentalLogMapper {
    int insertOpenLoan(RentalLog rentalLog);

    RentalLog findByIdForUpdate(@Param("loanId") Integer loanId);

    int updateReturnAt(@Param("loanId") Integer loanId, @Param("returnAt") OffsetDateTime returnAt);

    List<RentalHistoryRow> findHistory(RentalHistoryCondition condition);
}
