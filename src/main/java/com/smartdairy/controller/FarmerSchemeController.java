package com.smartdairy.controller;

import com.smartdairy.entity.GovernmentScheme;
import com.smartdairy.repository.GovernmentSchemeRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/farmer/schemes")
@RequiredArgsConstructor
public class FarmerSchemeController {

    private final GovernmentSchemeRepository schemeRepository;

    @GetMapping
    @PreAuthorize("hasAnyRole('FARMER','ADMIN')")
    public ResponseEntity<List<GovernmentScheme>> getActiveSchemes(
            @RequestParam(required = false) List<String> category) {
        if (category != null && !category.isEmpty()) {
            return ResponseEntity.ok(schemeRepository.findByActiveTrueAndCategoryInOrderByIdAsc(category));
        }
        return ResponseEntity.ok(schemeRepository.findByActiveTrueOrderByIdAsc());
    }
}
