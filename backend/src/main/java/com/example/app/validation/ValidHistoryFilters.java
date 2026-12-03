package com.example.app.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = HistoryFiltersValidator.class)
public @interface ValidHistoryFilters {
    String message() default "履歴の検索条件が不正です";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
