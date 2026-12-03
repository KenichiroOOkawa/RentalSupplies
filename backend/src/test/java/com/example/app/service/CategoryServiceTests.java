package com.example.app.service;

import com.example.app.dto.CategoryResponse;
import com.example.app.entity.Category;
import com.example.app.mapper.CategoryMapper;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTests {
    @Mock
    private CategoryMapper categoryMapper;
    private CategoryService service;

    @BeforeEach
    void setUp() {
        service = new CategoryService(categoryMapper);
    }

    @Test
    void categoriesAreMappedToResponsesInMapperOrder() {
        Category books = new Category();
        books.setCategoryId(1);
        books.setCategoryName("書籍");
        Category equipment = new Category();
        equipment.setCategoryId(2);
        equipment.setCategoryName("備品");
        when(categoryMapper.findAll()).thenReturn(List.of(books, equipment));

        assertEquals(List.of(new CategoryResponse(1, "書籍"), new CategoryResponse(2, "備品")),
                service.findAll());
        verify(categoryMapper).findAll();
    }

    @Test
    void noCategoriesReturnsEmptyList() {
        when(categoryMapper.findAll()).thenReturn(List.of());

        assertEquals(List.of(), service.findAll());
        verify(categoryMapper).findAll();
    }

    @Test
    void databaseFailureIsPropagatedForServerErrorHandling() {
        var failure = new DataAccessResourceFailureException("database unavailable");
        when(categoryMapper.findAll()).thenThrow(failure);

        var exception = assertThrows(DataAccessResourceFailureException.class, new Executable() {
            @Override
            public void execute() {
                service.findAll();
            }
        });
        assertSame(failure, exception);
        verify(categoryMapper).findAll();
    }
}
