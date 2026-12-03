package com.example.app.controller;

import com.example.app.dto.RentalHistoryRequest;
import com.example.app.dto.RentalHistoryResponse;
import com.example.app.service.RentalHistoryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RentalHistoryController {
    private final RentalHistoryService rentalHistoryService;

    public RentalHistoryController(RentalHistoryService rentalHistoryService) {
        this.rentalHistoryService = rentalHistoryService;
    }

    @GetMapping("/rentalLog")
    public RentalHistoryResponse search(
            @RequestParam(name = "supplyID", required = false) Integer supplyId,
            @RequestParam(name = "supplyName", required = false) String supplyName,
            @RequestParam(name = "borrowerName", required = false) String borrowerName,
            @RequestParam(name = "borrowedFrom", required = false) String borrowedFrom,
            @RequestParam(name = "borrowedTo", required = false) String borrowedTo,
            @RequestParam(name = "returnedFrom", required = false) String returnedFrom,
            @RequestParam(name = "returnedTo", required = false) String returnedTo,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "page", required = false) Integer page) {
        return rentalHistoryService.search(new RentalHistoryRequest(supplyId, supplyName, borrowerName,
                borrowedFrom, borrowedTo, returnedFrom, returnedTo, status, page));
    }
}
