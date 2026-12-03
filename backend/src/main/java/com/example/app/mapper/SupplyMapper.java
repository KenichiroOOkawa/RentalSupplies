package com.example.app.mapper;

import com.example.app.entity.Supply;
import com.example.app.entity.SupplySearchRow;
import com.example.app.dto.SupplySearchCondition;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface SupplyMapper {
    int insert(Supply supply);

    List<SupplySearchRow> search(SupplySearchCondition condition);

    boolean existsById(@Param("supplyId") Integer supplyId);

    int update(Supply supply);
}
