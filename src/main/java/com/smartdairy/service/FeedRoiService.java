package com.smartdairy.service;

import com.smartdairy.dto.FarmerFeedRoiResponse;
import com.smartdairy.dto.FarmerFeedRoiResponse.FeedCategoryRow;
import com.smartdairy.dto.FarmerFeedRoiResponse.MonthlyRoiRow;
import com.smartdairy.entity.Farmer;
import com.smartdairy.entity.FeedPurchase;
import com.smartdairy.entity.MilkCollection;
import com.smartdairy.entity.User;
import com.smartdairy.repository.FeedPurchaseRepository;
import com.smartdairy.repository.MilkCollectionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FeedRoiService {

    private static final DateTimeFormatter MONTH_LABEL_FMT = DateTimeFormatter.ofPattern("MMM yyyy");

    private final MilkCollectionRepository milkCollectionRepository;
    private final FeedPurchaseRepository feedPurchaseRepository;

    @Transactional(readOnly = true)
    public FarmerFeedRoiResponse calculateFeedRoi(Farmer farmer, int months) {
        int clampedMonths = Math.max(1, Math.min(months, 12));
        User admin = farmer.getAdmin();
        LocalDate to = LocalDate.now();
        LocalDate from = to.minusMonths(clampedMonths - 1L).withDayOfMonth(1);

        List<MilkCollection> milkList = milkCollectionRepository
                .findDetailedForAdminAndFarmerBetween(admin, farmer.getId(), from, to);

        List<FeedPurchase> feedList = feedPurchaseRepository
                .findByAdminAndFarmer_IdAndFeedDateBetweenOrderByFeedDateDescCreatedAtDesc(
                        admin, farmer.getId(), from, to);

        Map<YearMonth, BigDecimal> milkLitersByMonth = new LinkedHashMap<>();
        Map<YearMonth, BigDecimal> milkIncomeByMonth = new LinkedHashMap<>();
        Map<YearMonth, BigDecimal> feedCostByMonth = new LinkedHashMap<>();

        YearMonth cursor = YearMonth.from(from);
        YearMonth endYm = YearMonth.from(to);
        while (!cursor.isAfter(endYm)) {
            milkLitersByMonth.put(cursor, BigDecimal.ZERO);
            milkIncomeByMonth.put(cursor, BigDecimal.ZERO);
            feedCostByMonth.put(cursor, BigDecimal.ZERO);
            cursor = cursor.plusMonths(1);
        }

        BigDecimal totalMilkLiters = BigDecimal.ZERO;
        BigDecimal totalMilkIncome = BigDecimal.ZERO;
        for (MilkCollection mc : milkList) {
            YearMonth ym = YearMonth.from(mc.getDate());
            milkLitersByMonth.merge(ym, mc.getQuantityLiters(), BigDecimal::add);
            milkIncomeByMonth.merge(ym, mc.getTotalAmount(), BigDecimal::add);
            totalMilkLiters = totalMilkLiters.add(mc.getQuantityLiters());
            totalMilkIncome = totalMilkIncome.add(mc.getTotalAmount());
        }

        BigDecimal totalFeedCost = BigDecimal.ZERO;
        Map<String, BigDecimal> spentByFeedType = new LinkedHashMap<>();
        for (FeedPurchase fp : feedList) {
            YearMonth ym = YearMonth.from(fp.getFeedDate());
            feedCostByMonth.merge(ym, fp.getTotalAmount(), BigDecimal::add);
            totalFeedCost = totalFeedCost.add(fp.getTotalAmount());

            String type = fp.getFeedType() != null && !fp.getFeedType().isBlank()
                    ? fp.getFeedType()
                    : "OTHER";
            spentByFeedType.merge(type, fp.getTotalAmount(), BigDecimal::add);
        }

        BigDecimal netProfit = totalMilkIncome.subtract(totalFeedCost);
        BigDecimal feedCostPerLiter = totalMilkLiters.compareTo(BigDecimal.ZERO) > 0
                ? totalFeedCost.divide(totalMilkLiters, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        BigDecimal returnPerRupeeFeed = totalFeedCost.compareTo(BigDecimal.ZERO) > 0
                ? totalMilkIncome.divide(totalFeedCost, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        BigDecimal feedToIncomePercent = totalMilkIncome.compareTo(BigDecimal.ZERO) > 0
                ? totalFeedCost.multiply(BigDecimal.valueOf(100))
                        .divide(totalMilkIncome, 1, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        String insightLevel;
        if (totalMilkIncome.compareTo(BigDecimal.ZERO) == 0 && totalFeedCost.compareTo(BigDecimal.ZERO) == 0) {
            insightLevel = "NO_DATA";
        } else if (feedToIncomePercent.compareTo(BigDecimal.valueOf(55)) > 0) {
            insightLevel = "HIGH_FEED_COST";
        } else {
            insightLevel = "HEALTHY";
        }

        List<MonthlyRoiRow> monthlyRows = new ArrayList<>();
        for (YearMonth ym : milkIncomeByMonth.keySet()) {
            BigDecimal mLiters = milkLitersByMonth.getOrDefault(ym, BigDecimal.ZERO);
            BigDecimal mIncome = milkIncomeByMonth.getOrDefault(ym, BigDecimal.ZERO);
            BigDecimal mFeed = feedCostByMonth.getOrDefault(ym, BigDecimal.ZERO);
            BigDecimal mProfit = mIncome.subtract(mFeed);
            BigDecimal mCostPerLiter = mLiters.compareTo(BigDecimal.ZERO) > 0
                    ? mFeed.divide(mLiters, 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            monthlyRows.add(MonthlyRoiRow.builder()
                    .monthLabel(ym.format(MONTH_LABEL_FMT))
                    .milkLiters(mLiters.setScale(2, RoundingMode.HALF_UP))
                    .milkIncome(mIncome.setScale(2, RoundingMode.HALF_UP))
                    .feedCost(mFeed.setScale(2, RoundingMode.HALF_UP))
                    .netProfit(mProfit.setScale(2, RoundingMode.HALF_UP))
                    .feedCostPerLiter(mCostPerLiter)
                    .build());
        }

        BigDecimal finalFeedTotal = totalFeedCost;
        List<FeedCategoryRow> categories = spentByFeedType.entrySet().stream()
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue(Comparator.reverseOrder()))
                .map(e -> {
                    BigDecimal share = finalFeedTotal.compareTo(BigDecimal.ZERO) > 0
                            ? e.getValue().multiply(BigDecimal.valueOf(100))
                                    .divide(finalFeedTotal, 1, RoundingMode.HALF_UP)
                            : BigDecimal.ZERO;
                    return FeedCategoryRow.builder()
                            .feedType(e.getKey())
                            .totalSpent(e.getValue().setScale(2, RoundingMode.HALF_UP))
                            .sharePercent(share)
                            .build();
                })
                .toList();

        return FarmerFeedRoiResponse.builder()
                .months(clampedMonths)
                .totalMilkLiters(totalMilkLiters.setScale(2, RoundingMode.HALF_UP))
                .totalMilkIncome(totalMilkIncome.setScale(2, RoundingMode.HALF_UP))
                .totalFeedCost(totalFeedCost.setScale(2, RoundingMode.HALF_UP))
                .netProfit(netProfit.setScale(2, RoundingMode.HALF_UP))
                .feedCostPerLiter(feedCostPerLiter)
                .returnPerRupeeFeed(returnPerRupeeFeed)
                .feedToIncomePercent(feedToIncomePercent)
                .insightLevel(insightLevel)
                .monthlyBreakdown(monthlyRows)
                .feedCategories(categories)
                .build();
    }
}
