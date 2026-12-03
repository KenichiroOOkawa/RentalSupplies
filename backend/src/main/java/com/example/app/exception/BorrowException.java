package com.example.app.exception;

public class BorrowException extends RuntimeException {
    public enum Reason {
        INVALID_REQUEST,
        SUPPLY_NOT_FOUND,
        SUPPLY_ALREADY_ON_LOAN
    }

    private final Reason reason;

    public BorrowException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
