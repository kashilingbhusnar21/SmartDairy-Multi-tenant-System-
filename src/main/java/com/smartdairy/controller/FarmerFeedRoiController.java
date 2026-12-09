package com.smartdairy.controller;

import com.smartdairy.dto.FarmerFeedRoiResponse;
import com.smartdairy.entity.Farmer;
import com.smartdairy.security.FarmerSecurityService;
import com.smartdairy.service.FeedRoiService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/farmer/feed-roi")
@RequiredArgsConstructor
@PreAuthorize("hasRole('FARMER')")
public class FarmerFeedRoiController {

    private final FarmerSecurityService farmerSecurityService;
    private final FeedRoiService feedRoiService;

    @GetMapping
    public ResponseEntity<FarmerFeedRoiResponse> getFeedToMilkRoi(
            @RequestParam(defaultValue = "6") int months) {
        Farmer farmer = farmerSecurityService.getLoggedInFarmer();
        return ResponseEntity.ok(feedRoiService.calculateFeedRoi(farmer, months));
    }
}
