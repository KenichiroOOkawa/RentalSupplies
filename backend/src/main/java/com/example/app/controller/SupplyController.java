package com.example.app.controller;

import com.example.app.dto.RegisterSupplyRequest;
import com.example.app.dto.RegisterSupplyResponse;
import com.example.app.dto.ModifySupplyRequest;
import com.example.app.dto.ModifySupplyResponse;
import com.example.app.dto.SupplySearchResponse;
import com.example.app.service.SupplyService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SupplyController {
    private final SupplyService supplyService;

    public SupplyController(SupplyService supplyService) {
        this.supplyService = supplyService;
    }

    @PostMapping("/registSupply")
    public RegisterSupplyResponse register(@RequestBody RegisterSupplyRequest request) {
        return new RegisterSupplyResponse(supplyService.register(request));
    }

    @GetMapping("/searchSupply")
    public List<SupplySearchResponse> search(
            @RequestParam(name = "nameMatch", required = false) String nameMatch,
            @RequestParam(name = "supplyName", required = false) String supplyName,
            @RequestParam(name = "categoryId", required = false) Integer categoryId,
            @RequestParam(name = "categoryID", required = false) Integer alternateCategoryId) {
        return supplyService.search(nameMatch, supplyName, categoryId, alternateCategoryId);
    }

    @PutMapping("/modifySupply")
    public ModifySupplyResponse modify(@RequestBody ModifySupplyRequest request) {
        return supplyService.modify(request);
    }

}
