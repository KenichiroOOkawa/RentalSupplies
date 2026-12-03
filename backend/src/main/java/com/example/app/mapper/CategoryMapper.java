package com.example.app.mapper;

import com.example.app.entity.Category;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface CategoryMapper {
    List<Category> findAll();

    boolean existsById(@Param("categoryId") Integer categoryId);

    int insert(Category category);
}
