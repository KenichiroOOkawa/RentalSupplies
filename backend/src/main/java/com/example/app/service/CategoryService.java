package com.example.app.service;

import com.example.app.dto.CategoryResponse;
import com.example.app.mapper.CategoryMapper;
import com.example.app.entity.Category;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {
    private final CategoryMapper categoryMapper;

    public CategoryService(CategoryMapper categoryMapper) {
        this.categoryMapper = categoryMapper;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> findAll() {
        List<CategoryResponse> responses = new ArrayList<>();
        for (Category category : categoryMapper.findAll()) {
            responses.add(new CategoryResponse(category.getCategoryId(), category.getCategoryName()));
        }
        return List.copyOf(responses);
    }
}
