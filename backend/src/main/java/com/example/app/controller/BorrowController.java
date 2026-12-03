package com.example.app.controller;

import com.example.app.dto.BorrowSupplyRequest;
import com.example.app.dto.BorrowSupplyResponse;
import com.example.app.service.BorrowService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class BorrowController {
    private final BorrowService borrowService;

    public BorrowController(BorrowService borrowService) {
        this.borrowService = borrowService;
    }

    @PostMapping("/borrowSupply")
    public ResponseEntity<BorrowSupplyResponse> borrow(@RequestBody BorrowSupplyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(borrowService.borrow(request));
    }

}
