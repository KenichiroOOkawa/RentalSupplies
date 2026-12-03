package com.example.app.validation;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotNull;
import org.springframework.stereotype.Component;

@Component
public class InputValidator {
    private final Validator validator;

    public InputValidator(Validator validator) {
        this.validator = validator;
    }

    public String error(Object value) {
        for (ConstraintViolation<ValidatedInput> violation : validator.validate(new ValidatedInput(value))) {
            return violation.getMessage();
        }
        return null;
    }

    private record ValidatedInput(@NotNull(message = "入力内容を指定してください") @Valid Object value) {
    }
}
