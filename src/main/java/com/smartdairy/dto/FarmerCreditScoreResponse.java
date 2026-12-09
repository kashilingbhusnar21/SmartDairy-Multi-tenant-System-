package com.smartdairy.dto;

import java.math.BigDecimal;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FarmerCreditScoreResponse {

    private Long farmerId;
    private String farmerName;
    private String phone;
    private String village;
    private String dairyName;

    private int creditScore;
    private String grade;

    private int consistencyScore;
    private int qualityScore;
    private int incomeStabilityScore;
    private int repaymentScore;

    private int activeDeliveryDays;
    private int totalWindowDays;

    private BigDecimal totalLiters;
    private BigDecimal avgFat;
    private BigDecimal avgSnf;
    private BigDecimal totalGrossIncome;
    private BigDecimal totalNetPaid;
    private BigDecimal avgMonthlyIncome;
    private BigDecimal outstandingFeedBalance;
    private boolean eligibleForKcc;

    private List<MonthlyIncomeRow> monthlyBreakdown;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MonthlyIncomeRow {
        private String monthLabel;
        private int deliveryDays;
        private BigDecimal totalLiters;
        private BigDecimal avgFat;
        private BigDecimal grossAmount;
        private BigDecimal feedDeduction;
        private BigDecimal netPaid;
    }
}
