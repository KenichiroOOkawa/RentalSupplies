package com.example.app.exception;

public class ReturnException extends RuntimeException {
    public enum Reason {
        BAD_REQUEST,
        LOAN_NOT_FOUND,
        LOAN_ALREADY_RETURNED
    }

    private final Reason reason;

    public ReturnException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
