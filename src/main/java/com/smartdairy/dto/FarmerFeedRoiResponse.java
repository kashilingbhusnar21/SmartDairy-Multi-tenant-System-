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
public class FarmerFeedRoiResponse {

    private int months;
    private BigDecimal totalMilkLiters;
    private BigDecimal totalMilkIncome;
    private BigDecimal totalFeedCost;
    private BigDecimal netProfit;
    private BigDecimal feedCostPerLiter;
    private BigDecimal returnPerRupeeFeed;
    private BigDecimal feedToIncomePercent;
    private String insightLevel; // HEALTHY, HIGH_FEED_COST, NO_DATA

    private List<MonthlyRoiRow> monthlyBreakdown;
    private List<FeedCategoryRow> feedCategories;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MonthlyRoiRow {
        private String monthLabel;
        private BigDecimal milkLiters;
        private BigDecimal milkIncome;
        private BigDecimal feedCost;
        private BigDecimal netProfit;
        private BigDecimal feedCostPerLiter;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FeedCategoryRow {
        private String feedType;
        private BigDecimal totalSpent;
        private BigDecimal sharePercent;
    }
}
