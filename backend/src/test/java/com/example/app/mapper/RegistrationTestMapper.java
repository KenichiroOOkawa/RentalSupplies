package com.example.app.mapper;

import com.example.app.entity.Category;
import com.example.app.entity.Supply;
import com.example.app.entity.RentalLog;
import java.util.List;
import java.util.Map;
import java.time.OffsetDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface RegistrationTestMapper {
    Category findCategoryByName(@Param("name") String name);

    Supply findSupplyById(@Param("id") Integer id);

    List<Supply> findSuppliesByCategory(@Param("categoryId") Integer categoryId);

    int countLoans(@Param("supplyId") Integer supplyId);

    int deleteSupply(@Param("id") Integer id);

    int deleteCategory(@Param("id") Integer id);

    Integer insertLoan(@Param("supplyId") Integer supplyId,
            @Param("borrowAt") OffsetDateTime borrowAt, @Param("dueAt") OffsetDateTime dueAt,
            @Param("returnAt") OffsetDateTime returnAt);

    Map<String, Object> findLoan(@Param("loanId") Integer loanId);

    List<RentalLog> findRentalLogsBySupply(@Param("supplyId") Integer supplyId);

    int deleteLoan(@Param("loanId") Integer loanId);

    Integer insertHistoryLoan(@Param("supplyId") Integer supplyId, @Param("borrowerName") String borrowerName,
            @Param("borrowAt") OffsetDateTime borrowAt, @Param("dueAt") OffsetDateTime dueAt,
            @Param("returnAt") OffsetDateTime returnAt);
}
