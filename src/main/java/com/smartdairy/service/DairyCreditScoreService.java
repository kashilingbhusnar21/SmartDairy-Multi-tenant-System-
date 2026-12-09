package com.smartdairy.service;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.smartdairy.dto.FarmerCreditScoreResponse;
import com.smartdairy.dto.FarmerCreditScoreResponse.MonthlyIncomeRow;
import com.smartdairy.entity.DairyProfile;
import com.smartdairy.entity.Farmer;
import com.smartdairy.entity.MilkCollection;
import com.smartdairy.entity.Payment;
import com.smartdairy.entity.User;
import com.smartdairy.repository.DairyProfileRepository;
import com.smartdairy.repository.MilkCollectionRepository;
import com.smartdairy.repository.PaymentRepository;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DairyCreditScoreService {

    private static final DateTimeFormatter MONTH_LABEL_FMT = DateTimeFormatter.ofPattern("MMM yyyy");

    private final MilkCollectionRepository milkCollectionRepository;
    private final PaymentRepository paymentRepository;
    private final FeedPurchaseService feedPurchaseService;
    private final DairyProfileRepository dairyProfileRepository;

    @Transactional(readOnly = true)
    public FarmerCreditScoreResponse calculateCreditScore(Farmer farmer) {
        User admin = farmer.getAdmin();
        LocalDate to = LocalDate.now();
        LocalDate from = to.minusMonths(5).withDayOfMonth(1);
        int windowDays = (int) ChronoUnit.DAYS.between(from, to) + 1;

        List<MilkCollection> collections = milkCollectionRepository
                .findDetailedForAdminAndFarmerBetween(admin, farmer.getId(), from, to);

        List<Payment> allPayments = paymentRepository
                .findByAdminAndFarmerIdWithDetailsOrderByCreatedAtDesc(admin, farmer.getId());

        Map<Long, Payment> paymentByCollectionId = new LinkedHashMap<>();
        for (Payment p : allPayments) {
            if (p.getMilkCollection() != null) {
                paymentByCollectionId.putIfAbsent(p.getMilkCollection().getId(), p);
            }
        }

        BigDecimal outstandingFeed = feedPurchaseService.getOutstandingForAdminAndFarmer(
                admin, farmer.getId());
        if (outstandingFeed == null) {
            outstandingFeed = BigDecimal.ZERO;
        }

        String dairyName = dairyProfileRepository.findByUser_Id(admin.getId())
                .map(DairyProfile::getDairyName)
                .filter(n -> n != null && !n.isBlank())
                .orElse("DAIRY360 Collection Center");

        // Group into 6 ordered months
        Map<YearMonth, List<MilkCollection>> byMonth = new LinkedHashMap<>();
        YearMonth cursor = YearMonth.from(from);
        YearMonth endYm = YearMonth.from(to);
        while (!cursor.isAfter(endYm)) {
            byMonth.put(cursor, new ArrayList<>());
            cursor = cursor.plusMonths(1);
        }
        for (MilkCollection mc : collections) {
            YearMonth ym = YearMonth.from(mc.getDate());
            byMonth.computeIfAbsent(ym, k -> new ArrayList<>()).add(mc);
        }

        BigDecimal totalLiters = BigDecimal.ZERO;
        BigDecimal weightedFatSum = BigDecimal.ZERO;
        BigDecimal weightedSnfSum = BigDecimal.ZERO;
        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalNetPaid = BigDecimal.ZERO;
        int activeMonths = 0;

        List<MonthlyIncomeRow> monthlyRows = new ArrayList<>();
        for (Map.Entry<YearMonth, List<MilkCollection>> entry : byMonth.entrySet()) {
            List<MilkCollection> list = entry.getValue();
            if (!list.isEmpty()) {
                activeMonths++;
            }

            Set<LocalDate> distinctDays = list.stream().map(MilkCollection::getDate).collect(Collectors.toSet());
            BigDecimal mLiters = BigDecimal.ZERO;
            BigDecimal mFatSum = BigDecimal.ZERO;
            BigDecimal mGross = BigDecimal.ZERO;
            BigDecimal mFeedDed = BigDecimal.ZERO;
            BigDecimal mNetPaid = BigDecimal.ZERO;

            for (MilkCollection mc : list) {
                BigDecimal qty = mc.getQuantityLiters();
                mLiters = mLiters.add(qty);
                mFatSum = mFatSum.add(mc.getFatPercentage().multiply(qty));
                weightedSnfSum = weightedSnfSum.add(mc.getSnfPercentage().multiply(qty));
                mGross = mGross.add(mc.getTotalAmount());

                Payment pay = paymentByCollectionId.get(mc.getId());
                if (pay != null) {
                    if (pay.getFeedDeductionAmount() != null) {
                        mFeedDed = mFeedDed.add(pay.getFeedDeductionAmount());
                    }
                    if (pay.getStatus() == Payment.PaymentStatus.PAID && pay.getAmount() != null) {
                        mNetPaid = mNetPaid.add(pay.getAmount());
                    }
                }
            }

            BigDecimal mAvgFat = mLiters.compareTo(BigDecimal.ZERO) > 0
                    ? mFatSum.divide(mLiters, 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            totalLiters = totalLiters.add(mLiters);
            weightedFatSum = weightedFatSum.add(mFatSum);
            totalGross = totalGross.add(mGross);
            totalNetPaid = totalNetPaid.add(mNetPaid);

            monthlyRows.add(MonthlyIncomeRow.builder()
                    .monthLabel(entry.getKey().format(MONTH_LABEL_FMT))
                    .deliveryDays(distinctDays.size())
                    .totalLiters(mLiters.setScale(2, RoundingMode.HALF_UP))
                    .avgFat(mAvgFat)
                    .grossAmount(mGross.setScale(2, RoundingMode.HALF_UP))
                    .feedDeduction(mFeedDed.setScale(2, RoundingMode.HALF_UP))
                    .netPaid(mNetPaid.setScale(2, RoundingMode.HALF_UP))
                    .build());
        }

        int activeDeliveryDays = (int) collections.stream().map(MilkCollection::getDate).distinct().count();
        BigDecimal avgFat = totalLiters.compareTo(BigDecimal.ZERO) > 0
                ? weightedFatSum.divide(totalLiters, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        BigDecimal avgSnf = totalLiters.compareTo(BigDecimal.ZERO) > 0
                ? weightedSnfSum.divide(totalLiters, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        int divisorMonths = Math.max(activeMonths, 1);
        BigDecimal avgMonthlyIncome = totalGross.divide(BigDecimal.valueOf(divisorMonths), 2, RoundingMode.HALF_UP);

        // Component scores (0-100)
        int consistencyScore = collections.isEmpty() ? 0
                : Math.min(100, (int) Math.round((activeDeliveryDays * 100.0) / Math.max(windowDays * 0.75, 1)));

        int qualityScore = 0;
        if (totalLiters.compareTo(BigDecimal.ZERO) > 0) {
            double fatFactor = Math.min(1.0, avgFat.doubleValue() / 4.5);
            double snfFactor = Math.min(1.0, avgSnf.doubleValue() / 8.5);
            qualityScore = (int) Math.round((fatFactor * 0.55 + snfFactor * 0.45) * 100.0);
        }

        int incomeStabilityScore = collections.isEmpty() ? 0
                : Math.min(100, (int) Math.round(
                        (Math.min(avgMonthlyIncome.doubleValue() / 15000.0, 1.0) * 0.6
                                + (activeMonths / 6.0) * 0.4) * 100.0));

        int repaymentScore;
        if (collections.isEmpty()) {
            repaymentScore = outstandingFeed.compareTo(BigDecimal.ZERO) == 0 ? 50 : 20;
        } else if (outstandingFeed.compareTo(BigDecimal.ZERO) <= 0) {
            repaymentScore = 100;
        } else {
            double debtRatio = outstandingFeed.doubleValue() / Math.max(totalGross.doubleValue(), 1.0);
            repaymentScore = Math.max(10, (int) Math.round((1.0 - Math.min(debtRatio, 0.9)) * 100.0));
        }

        double weighted = consistencyScore * 0.35
                + qualityScore * 0.25
                + incomeStabilityScore * 0.25
                + repaymentScore * 0.15;

        int creditScore = collections.isEmpty() ? 300 : (int) Math.min(900, Math.max(300, Math.round(300 + weighted * 6.0)));

        String grade;
        if (creditScore >= 750) {
            grade = "EXCELLENT";
        } else if (creditScore >= 650) {
            grade = "GOOD";
        } else if (creditScore >= 500) {
            grade = "FAIR";
        } else {
            grade = "BUILDING";
        }

        return FarmerCreditScoreResponse.builder()
                .farmerId(farmer.getId())
                .farmerName(farmer.getFullName())
                .phone(farmer.getMobileNumber())
                .village(farmer.getVillage())
                .dairyName(dairyName)
                .creditScore(creditScore)
                .grade(grade)
                .consistencyScore(consistencyScore)
                .qualityScore(qualityScore)
                .incomeStabilityScore(incomeStabilityScore)
                .repaymentScore(repaymentScore)
                .activeDeliveryDays(activeDeliveryDays)
                .totalWindowDays(windowDays)
                .totalLiters(totalLiters.setScale(2, RoundingMode.HALF_UP))
                .avgFat(avgFat)
                .avgSnf(avgSnf)
                .totalGrossIncome(totalGross.setScale(2, RoundingMode.HALF_UP))
                .totalNetPaid(totalNetPaid.setScale(2, RoundingMode.HALF_UP))
                .avgMonthlyIncome(avgMonthlyIncome)
                .outstandingFeedBalance(outstandingFeed.setScale(2, RoundingMode.HALF_UP))
                .eligibleForKcc(creditScore >= 600 && totalGross.compareTo(BigDecimal.ZERO) > 0)
                .monthlyBreakdown(monthlyRows)
                .build();
    }

    @Transactional(readOnly = true)
    public byte[] buildIncomeProofPdf(Farmer farmer) {
        FarmerCreditScoreResponse data = calculateCreditScore(farmer);
        DairyProfile profile = dairyProfileRepository.findByUser_Id(farmer.getAdmin().getId()).orElse(null);

        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            Document document = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(document, baos);
            document.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(6, 95, 70));
            Font subTitleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, Color.DARK_GRAY);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.BLACK);
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.BLACK);
            Font mutedFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.GRAY);

            document.add(new Paragraph(data.getDairyName() + " — Milk Income & Credit Certificate", titleFont));
            if (profile != null) {
                document.add(new Paragraph(
                        "Address: " + nullSafe(profile.getDairyAddress()) + " | Contact: " + nullSafe(profile.getContactNumber()),
                        mutedFont));
            }
            document.add(new Paragraph("Certificate Date: " + LocalDate.now() + " | Ref: DAIRY360-CR-" + data.getFarmerId(), mutedFont));
            document.add(new Paragraph(" ", bodyFont));

            // Farmer Info
            document.add(new Paragraph("Farmer Details", subTitleFont));
            document.add(new Paragraph(
                    "Name: " + data.getFarmerName() + " (Farmer ID: #" + data.getFarmerId() + ")", boldFont));
            document.add(new Paragraph(
                    "Phone: " + nullSafe(data.getPhone()) + " | Village: " + nullSafe(data.getVillage()), bodyFont));
            document.add(new Paragraph(" ", bodyFont));

            // Credit Score Summary Table
            document.add(new Paragraph("Dairy Creditworthiness Summary (Last 6 Months)", subTitleFont));
            PdfPTable summaryTable = new PdfPTable(2);
            summaryTable.setWidthPercentage(100);
            summaryTable.setSpacingBefore(6);
            summaryTable.setSpacingAfter(10);

            addSummaryRow(summaryTable, "Dairy Credit Score", data.getCreditScore() + " / 900 (" + data.getGrade() + ")", boldFont, boldFont);
            addSummaryRow(summaryTable, "Average Monthly Milk Income", "Rs. " + data.getAvgMonthlyIncome(), bodyFont, boldFont);
            addSummaryRow(summaryTable, "Total 6-Month Gross Milk Value", "Rs. " + data.getTotalGrossIncome(), bodyFont, bodyFont);
            addSummaryRow(summaryTable, "Total Milk Supplied", data.getTotalLiters() + " Liters (" + data.getActiveDeliveryDays() + " active days)", bodyFont, bodyFont);
            addSummaryRow(summaryTable, "Average Milk Quality", "FAT: " + data.getAvgFat() + "% | SNF: " + data.getAvgSnf() + "%", bodyFont, bodyFont);
            addSummaryRow(summaryTable, "Outstanding Feed Balance", "Rs. " + data.getOutstandingFeedBalance(), bodyFont, bodyFont);
            addSummaryRow(summaryTable, "KCC / Equipment Loan Readiness", data.isEligibleForKcc() ? "Recommended (Consistent Supply)" : "Building History", bodyFont, boldFont);
            document.add(summaryTable);

            // Monthly Breakdown Table
            document.add(new Paragraph("Month-by-Month Milk Supply & Income Statement", subTitleFont));
            PdfPTable table = new PdfPTable(6);
            table.setWidthPercentage(100);
            table.setSpacingBefore(6);
            table.setWidths(new float[]{2.0f, 1.0f, 1.5f, 1.2f, 2.0f, 2.0f});

            String[] headers = {"Month", "Days", "Liters", "Avg FAT", "Gross (Rs.)", "Net Paid (Rs.)"};
            for (String h : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(h, boldFont));
                cell.setBackgroundColor(new Color(236, 253, 245));
                cell.setPadding(6);
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(cell);
            }

            for (MonthlyIncomeRow row : data.getMonthlyBreakdown()) {
                table.addCell(paddedCell(row.getMonthLabel(), bodyFont, Element.ALIGN_LEFT));
                table.addCell(paddedCell(String.valueOf(row.getDeliveryDays()), bodyFont, Element.ALIGN_CENTER));
                table.addCell(paddedCell(String.valueOf(row.getTotalLiters()), bodyFont, Element.ALIGN_RIGHT));
                table.addCell(paddedCell(row.getAvgFat() + "%", bodyFont, Element.ALIGN_RIGHT));
                table.addCell(paddedCell(String.valueOf(row.getGrossAmount()), bodyFont, Element.ALIGN_RIGHT));
                table.addCell(paddedCell(String.valueOf(row.getNetPaid()), bodyFont, Element.ALIGN_RIGHT));
            }
            document.add(table);

            document.add(new Paragraph(" ", bodyFont));
            document.add(new Paragraph(
                    "Verification Note: This statement is digitally generated from verified milk collection and settlement records in DAIRY360 for bank / KCC / Setu Kendra reference.",
                    mutedFont));

            document.close();
            return baos.toByteArray();
        } catch (DocumentException e) {
            throw new IllegalStateException("Failed to generate dairy income proof PDF", e);
        }
    }

    private void addSummaryRow(PdfPTable table, String label, String value, Font labelFont, Font valueFont) {
        table.addCell(paddedCell(label, labelFont, Element.ALIGN_LEFT));
        table.addCell(paddedCell(value, valueFont, Element.ALIGN_LEFT));
    }

    private PdfPCell paddedCell(String text, Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setPadding(5);
        cell.setHorizontalAlignment(align);
        return cell;
    }

    private String nullSafe(String s) {
        return s != null && !s.isBlank() ? s : "-";
    }
}
