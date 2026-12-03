package com.example.app.exception;

public class SupplyRegistrationException extends RuntimeException {
    public enum Reason {
        REGIST_FALLED,
        CATEGORY_ALREADY_EXISTS
    }

    private final Reason reason;

    public SupplyRegistrationException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
