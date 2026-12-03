package com.example.app.controller;

import com.example.app.dto.ReturnSupplyResponse;
import com.example.app.service.ReturnService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReturnController {
    private final ReturnService returnService;

    public ReturnController(ReturnService returnService) {
        this.returnService = returnService;
    }

    @PutMapping("/api/loans/{loanId}/return")
    public ReturnSupplyResponse returnLoan(@PathVariable("loanId") Integer loanId) {
        return returnService.returnLoan(loanId);
    }
}
