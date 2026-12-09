package com.smartdairy.controller;

import com.smartdairy.dto.FarmerCreditScoreResponse;
import com.smartdairy.entity.Farmer;
import com.smartdairy.security.FarmerSecurityService;
import com.smartdairy.service.DairyCreditScoreService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/farmer/credit-score")
@RequiredArgsConstructor
@PreAuthorize("hasRole('FARMER')")
public class FarmerCreditScoreController {

    private final FarmerSecurityService farmerSecurityService;
    private final DairyCreditScoreService dairyCreditScoreService;

    @GetMapping
    public ResponseEntity<FarmerCreditScoreResponse> getMyCreditScore() {
        Farmer farmer = farmerSecurityService.getLoggedInFarmer();
        return ResponseEntity.ok(dairyCreditScoreService.calculateCreditScore(farmer));
    }

    @GetMapping("/pdf")
    public ResponseEntity<byte[]> downloadIncomeProofPdf() {
        Farmer farmer = farmerSecurityService.getLoggedInFarmer();
        byte[] pdfBytes = dairyCreditScoreService.buildIncomeProofPdf(farmer);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=dairy-income-proof-farmer-" + farmer.getId() + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes);
    }
}
