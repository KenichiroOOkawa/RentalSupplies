package com.example.app.service;

import com.example.app.dto.RegisterSupplyRequest;
import com.example.app.dto.ModifySupplyRequest;
import com.example.app.dto.ModifySupplyResponse;
import com.example.app.dto.SupplySearchCondition;
import com.example.app.dto.SupplySearchResponse;
import com.example.app.dto.SupplySearchRequest;
import com.example.app.validation.InputValidator;
import com.example.app.entity.Category;
import com.example.app.entity.Supply;
import com.example.app.entity.SupplySearchRow;
import com.example.app.exception.SupplyOperationException;
import com.example.app.exception.SupplyRegistrationException;
import com.example.app.mapper.CategoryMapper;
import com.example.app.mapper.SupplyMapper;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.ArrayList;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.example.app.exception.SupplyRegistrationException.Reason.CATEGORY_ALREADY_EXISTS;
import static com.example.app.exception.SupplyRegistrationException.Reason.REGIST_FALLED;
import static com.example.app.exception.SupplyOperationException.Reason.BAD_REQUEST;
import static com.example.app.exception.SupplyOperationException.Reason.SUPPLY_FALLED;
import static com.example.app.exception.SupplyOperationException.Reason.SUPPLY_NOT_FOUND;

@Service
public class SupplyService {
    private final CategoryMapper categoryMapper;
    private final SupplyMapper supplyMapper;
    private final Clock clock;
    private final InputValidator inputValidator;

    public SupplyService(CategoryMapper categoryMapper, SupplyMapper supplyMapper, Clock clock,
            InputValidator inputValidator) {
        this.categoryMapper = categoryMapper;
        this.supplyMapper = supplyMapper;
        this.clock = clock;
        this.inputValidator = inputValidator;
    }

    @Transactional(readOnly = true)
    public List<SupplySearchResponse> search(String nameMatch, String supplyName,
            Integer categoryId, Integer alternateCategoryId) {
        String error = inputValidator.error(new SupplySearchRequest(nameMatch, supplyName, categoryId, alternateCategoryId));
        if (error != null) {
            throw new SupplyOperationException(BAD_REQUEST, error);
        }
        Integer selectedCategoryId = categoryId == null ? alternateCategoryId : categoryId;
        String match = nameMatch == null || nameMatch.isBlank() ? "partial" : nameMatch.strip();
        String name = supplyName == null ? null : supplyName.strip();
        if (name != null && match.equals("partial")) {
            name = name.replace("!", "!!").replace("%", "!%").replace("_", "!_");
        }
        var condition = new SupplySearchCondition(match, name, selectedCategoryId);
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<SupplySearchResponse> responses = new ArrayList<>();
        for (SupplySearchRow row : supplyMapper.search(condition)) {
            responses.add(toSearchResponse(row, now));
        }
        return List.copyOf(responses);
    }

    private SupplySearchResponse toSearchResponse(SupplySearchRow row, OffsetDateTime now) {
        boolean onLoan = row.activeLoanId() != null;
        boolean overdue = onLoan && !now.isBefore(row.dueAt());
        OffsetDateTime dueAt = row.dueAt() == null ? null
                : row.dueAt().withOffsetSameInstant(ZoneOffset.ofHours(9));
        return new SupplySearchResponse(row.supplyId(), row.supplyName(), row.categoryId(),
                row.categoryName(), onLoan ? "ON_LOAN" : "AVAILABLE", row.activeLoanId(), dueAt, overdue);
    }

    @Transactional
    public ModifySupplyResponse modify(ModifySupplyRequest request) {
        String error = inputValidator.error(request);
        if (error != null) {
            throw new SupplyOperationException(SUPPLY_FALLED, error);
        }
        if (!supplyMapper.existsById(request.supplyID())) {
            throw new SupplyOperationException(SUPPLY_NOT_FOUND, "指定した備品が見つかりません");
        }
        if (!categoryMapper.existsById(request.categoryID())) {
            throw new SupplyOperationException(SUPPLY_FALLED, "存在するカテゴリを指定してください");
        }
        Supply supply = new Supply();
        supply.setSupplyId(request.supplyID());
        supply.setSupplyName(request.supplyName().strip());
        supply.setCategoryId(request.categoryID());
        if (supplyMapper.update(supply) == 0) {
            throw new SupplyOperationException(SUPPLY_NOT_FOUND, "指定した備品が見つかりません");
        }
        return new ModifySupplyResponse(supply.getSupplyName(), supply.getCategoryId(), supply.getSupplyId());
    }

    @Transactional
    public Integer register(RegisterSupplyRequest request) {
        String error = inputValidator.error(request);
        if (error != null) {
            throw new SupplyRegistrationException(REGIST_FALLED, error);
        }
        String supplyName = request.supplyName().strip();
        boolean hasNewCategoryName = request.newCategoryName() != null;

        Integer categoryId = request.categoryID();
        if (hasNewCategoryName) {
            Category category = new Category();
            category.setCategoryName(request.newCategoryName().strip());
            // 一意制約で同時登録も判定し、競合時は備品を作成しない。
            if (categoryMapper.insert(category) == 0) {
                throw new SupplyRegistrationException(CATEGORY_ALREADY_EXISTS,
                        "同名のカテゴリが存在します。既存カテゴリを選択してください");
            }
            categoryId = category.getCategoryId();
        } else if (!categoryMapper.existsById(categoryId)) {
            throw new SupplyRegistrationException(REGIST_FALLED, "存在するカテゴリを指定してください");
        }

        Supply supply = new Supply();
        supply.setSupplyName(supplyName);
        supply.setCategoryId(categoryId);
        supplyMapper.insert(supply);
        return supply.getSupplyId();
    }

}
