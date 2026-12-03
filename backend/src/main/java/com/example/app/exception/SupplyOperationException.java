package com.example.app.exception;

public class SupplyOperationException extends RuntimeException {
    public enum Reason {
        BAD_REQUEST,
        SUPPLY_FALLED,
        SUPPLY_NOT_FOUND
    }

    private final Reason reason;

    public SupplyOperationException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
