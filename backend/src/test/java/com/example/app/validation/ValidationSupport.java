package com.example.app.validation;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

public class ValidationSupport implements BeforeAllCallback, AfterAllCallback {
    private ValidatorFactory factory;

    @Override
    public void beforeAll(ExtensionContext context) {
        factory = Validation.buildDefaultValidatorFactory();
    }

    @Override
    public void afterAll(ExtensionContext context) {
        factory.close();
    }

    public InputValidator inputValidator() {
        return new InputValidator(factory.getValidator());
    }
}
