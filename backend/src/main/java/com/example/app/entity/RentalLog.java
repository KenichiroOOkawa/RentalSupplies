package com.example.app.entity;

import java.time.OffsetDateTime;

public class RentalLog {
    private Integer loanId;
    private Integer supplyId;
    private String borrowerName;
    private OffsetDateTime borrowAt;
    private OffsetDateTime dueAt;
    private OffsetDateTime returnAt;

    public Integer getLoanId() {
        return loanId;
    }

    public void setLoanId(Integer loanId) {
        this.loanId = loanId;
    }

    public Integer getSupplyId() {
        return supplyId;
    }

    public void setSupplyId(Integer supplyId) {
        this.supplyId = supplyId;
    }

    public String getBorrowerName() {
        return borrowerName;
    }

    public void setBorrowerName(String borrowerName) {
        this.borrowerName = borrowerName;
    }

    public OffsetDateTime getBorrowAt() {
        return borrowAt;
    }

    public void setBorrowAt(OffsetDateTime borrowAt) {
        this.borrowAt = borrowAt;
    }

    public OffsetDateTime getDueAt() {
        return dueAt;
    }

    public void setDueAt(OffsetDateTime dueAt) {
        this.dueAt = dueAt;
    }

    public OffsetDateTime getReturnAt() {
        return returnAt;
    }

    public void setReturnAt(OffsetDateTime returnAt) {
        this.returnAt = returnAt;
    }
}
