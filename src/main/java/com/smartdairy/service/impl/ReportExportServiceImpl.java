package com.smartdairy.service.impl;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.smartdairy.dto.DairyProfileResponse;
import com.smartdairy.entity.Farmer;
import com.smartdairy.entity.MilkCollection;
import com.smartdairy.entity.User;
import com.smartdairy.exception.ResourceNotFoundException;
import com.smartdairy.repository.FarmerRepository;
import com.smartdairy.repository.FeedPurchaseRepository;
import com.smartdairy.repository.MilkCollectionRepository;
import com.smartdairy.service.ReportExportService;
import com.smartdairy.service.UserService;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReportExportServiceImpl implements ReportExportService {

    private enum ExportFormat {
        PDF,
        XLSX
    }

    private final MilkCollectionRepository milkCollectionRepository;
    private final FarmerRepository farmerRepository;
    private final FeedPurchaseRepository feedPurchaseRepository;
    private final com.smartdairy.service.DairyProfileService dairyProfileService;
    private final UserService userService;

    @Override
    @Transactional(readOnly = true)
    public byte[] exportDailyMilk(LocalDate date, String format) {
        User admin = userService.getLoggedInUser();
        List<MilkCollection> rows = milkCollectionRepository.findByAdminAndDateWithFarmerOrdered(admin, date);
        ExportFormat f = parseFormat(format);
        String title = "Daily Milk Collection — " + date;
        if (f == ExportFormat.PDF) {
            return buildPdfDetail("Daily Milk Collection", "Date: " + date, null, rows, false);
        }
        return buildExcelDetail(title, rows, false);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportWeeklyMilk(LocalDate from, LocalDate to, String format) {
        return exportRangeMilk("Weekly Milk Collection", "Period: " + from + " to " + to, from, to, format);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportMonthlyMilk(int year, int month, String format) {
        YearMonth ym = YearMonth.of(year, month);
        LocalDate from = ym.atDay(1);
        LocalDate to = ym.atEndOfMonth();
        String monthLabel = ym.format(DateTimeFormatter.ofPattern("MMM yyyy"));
        return exportRangeMilk(
                "Monthly Milk Collection — " + monthLabel,
                "Period: " + from + " to " + to,
                from,
                to,
                format);
    }

    private byte[] exportRangeMilk(
            String reportTitle, String periodText, LocalDate from, LocalDate to, String format) {
        User admin = userService.getLoggedInUser();
        List<MilkCollection> rows =
                milkCollectionRepository.findByAdminAndDateBetweenOrderByDateAscFarmer_FullNameAsc(admin, from, to);
        ExportFormat f = parseFormat(format);
        BigDecimal feedDeduction = feedPurchaseRepository.sumTotalAmountBetweenForAdmin(admin, from, to);
        if (f == ExportFormat.PDF) {
            return buildPdfDetail(reportTitle, periodText, feedDeduction, rows, true);
        }
        return buildExcelDetail(reportTitle + " — " + from + " to " + to + " | Feed deduction ₹ " + feedDeduction, rows, true);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportFarmerMilk(Long farmerId, LocalDate from, LocalDate to, String format) {
        User admin = userService.getLoggedInUser();
        Farmer farmer = farmerRepository.findByIdAndAdmin(farmerId, admin)
                .orElseThrow(() -> new ResourceNotFoundException("Farmer not found"));
        List<MilkCollection> rows =
                milkCollectionRepository.findByAdminAndFarmer_IdAndDateBetweenOrderByDateAsc(admin, farmerId, from, to);
        ExportFormat f = parseFormat(format);
        String title = "Farmer Milk Report — " + farmer.getFullName() + " (" + from + " to " + to + ")";
        BigDecimal feedDeduction =
                feedPurchaseRepository.sumTotalAmountBetweenForAdminAndFarmer(admin, from, to, farmerId);
        if (f == ExportFormat.PDF) {
            return buildPdfDetail(
                    "Farmer Milk Report — " + farmer.getFullName() + " (ID: " + farmer.getId() + ")",
                    "Period: " + from + " to " + to,
                    feedDeduction,
                    rows,
                    true);
        }
        return buildExcelDetail(title + " | Feed deduction ₹ " + feedDeduction, rows, true);
    }

    private static ExportFormat parseFormat(String format) {
        if (format == null || format.isBlank() || format.equalsIgnoreCase("pdf")) {
            return ExportFormat.PDF;
        }
        if (format.equalsIgnoreCase("xlsx") || format.equalsIgnoreCase("excel")) {
            return ExportFormat.XLSX;
        }
        throw new IllegalArgumentException("Unsupported format. Use pdf or xlsx.");
    }

    private byte[] buildPdfDetail(
            String reportTitle,
            String periodText,
            BigDecimal feedDeduction,
            List<MilkCollection> rows,
            boolean includeDateColumn) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            Document document = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(document, baos);
            document.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(6, 95, 70));
            Font sectionFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, new Color(30, 41, 59));
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.BLACK);
            Font mutedFont = FontFactory.getFont(FontFactory.HELVETICA, 8.5f, new Color(71, 85, 105));

            DairyProfileResponse dairy = dairyProfileService.getCurrentUserProfile();

            // 1. Clean 2-Column Header: Logo (Left) | Dairy & Owner Info (Right)
            PdfPTable headerTable = new PdfPTable(2);
            headerTable.setWidthPercentage(100);
            headerTable.setWidths(new float[]{1.2f, 4.8f});
            headerTable.setSpacingAfter(10);

            PdfPCell logoCell = new PdfPCell();
            logoCell.setBorder(Rectangle.NO_BORDER);
            logoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            Image logoImg = loadLogoImage(dairy.getDairyLogo());
            if (logoImg != null) {
                logoImg.scaleToFit(60, 60);
                logoCell.addElement(logoImg);
            }
            headerTable.addCell(logoCell);

            PdfPCell infoCell = new PdfPCell();
            infoCell.setBorder(Rectangle.NO_BORDER);
            infoCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            infoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);

            Paragraph dairyTitle = new Paragraph(nullSafeText(dairy.getDairyName(), "DAIRY360"), titleFont);
            dairyTitle.setAlignment(Element.ALIGN_RIGHT);
            infoCell.addElement(dairyTitle);

            Paragraph ownerLine = new Paragraph("Owner: " + nullSafeText(dairy.getOwnerName(), "-"), boldFont);
            ownerLine.setAlignment(Element.ALIGN_RIGHT);
            infoCell.addElement(ownerLine);

            Paragraph addrLine = new Paragraph("Address: " + nullSafeText(dairy.getDairyAddress(), "-"), mutedFont);
            addrLine.setAlignment(Element.ALIGN_RIGHT);
            infoCell.addElement(addrLine);

            Paragraph contactLine = new Paragraph("Contact: " + nullSafeText(dairy.getContactNumber(), "-"), mutedFont);
            contactLine.setAlignment(Element.ALIGN_RIGHT);
            infoCell.addElement(contactLine);

            headerTable.addCell(infoCell);
            document.add(headerTable);

            // 2. Report Metadata Strip
            PdfPTable metaTable = new PdfPTable(2);
            metaTable.setWidthPercentage(100);
            metaTable.setWidths(new float[]{1.6f, 1.0f});
            metaTable.setSpacingAfter(12);

            PdfPCell leftMeta = new PdfPCell();
            leftMeta.setBackgroundColor(new Color(248, 250, 252));
            leftMeta.setBorderColor(new Color(226, 232, 240));
            leftMeta.setPadding(8);
            leftMeta.addElement(new Paragraph(reportTitle, boldFont));
            leftMeta.addElement(new Paragraph(periodText, mutedFont));
            metaTable.addCell(leftMeta);

            PdfPCell rightMeta = new PdfPCell();
            rightMeta.setBackgroundColor(new Color(248, 250, 252));
            rightMeta.setBorderColor(new Color(226, 232, 240));
            rightMeta.setPadding(8);
            Paragraph genP = new Paragraph("Generated: " + LocalDate.now(), mutedFont);
            genP.setAlignment(Element.ALIGN_RIGHT);
            rightMeta.addElement(genP);
            if (feedDeduction != null) {
                Paragraph feedP = new Paragraph("Feed Deduction: Rs. " + scale2(feedDeduction), boldFont);
                feedP.setAlignment(Element.ALIGN_RIGHT);
                rightMeta.addElement(feedP);
            }
            metaTable.addCell(rightMeta);
            document.add(metaTable);

            // 3. Properly Proportioned & Aligned Milk Table
            int cols = includeDateColumn ? 8 : 7;
            PdfPTable table = new PdfPTable(cols);
            table.setWidthPercentage(100);
            table.setHeaderRows(1);
            table.setSpacingAfter(14);
            if (includeDateColumn) {
                table.setWidths(new float[]{1.4f, 2.2f, 1.2f, 1.0f, 0.9f, 0.9f, 1.1f, 1.3f});
            } else {
                table.setWidths(new float[]{2.4f, 1.3f, 1.1f, 1.0f, 1.0f, 1.2f, 1.4f});
            }

            if (includeDateColumn) {
                addStyledHeaderCell(table, "Date", boldFont, Element.ALIGN_LEFT);
            }
            addStyledHeaderCell(table, "Farmer", boldFont, Element.ALIGN_LEFT);
            addStyledHeaderCell(table, "Shift", boldFont, Element.ALIGN_LEFT);
            addStyledHeaderCell(table, "Qty (L)", boldFont, Element.ALIGN_RIGHT);
            addStyledHeaderCell(table, "Fat %", boldFont, Element.ALIGN_RIGHT);
            addStyledHeaderCell(table, "SNF %", boldFont, Element.ALIGN_RIGHT);
            addStyledHeaderCell(table, "Rate (Rs.)", boldFont, Element.ALIGN_RIGHT);
            addStyledHeaderCell(table, "Amount (Rs.)", boldFont, Element.ALIGN_RIGHT);

            BigDecimal totalQty = BigDecimal.ZERO;
            BigDecimal weightedFat = BigDecimal.ZERO;
            BigDecimal weightedSnf = BigDecimal.ZERO;
            BigDecimal totalAmount = BigDecimal.ZERO;

            int rowIdx = 0;
            for (MilkCollection m : rows) {
                Color rowBg = (rowIdx % 2 == 0) ? Color.WHITE : new Color(248, 250, 252);
                BigDecimal qty = m.getQuantityLiters() != null ? m.getQuantityLiters() : BigDecimal.ZERO;
                BigDecimal fat = m.getFatPercentage() != null ? m.getFatPercentage() : BigDecimal.ZERO;
                BigDecimal snf = m.getSnfPercentage() != null ? m.getSnfPercentage() : BigDecimal.ZERO;
                BigDecimal rate = m.getRatePerLiter() != null ? m.getRatePerLiter() : BigDecimal.ZERO;
                BigDecimal amt = m.getTotalAmount() != null ? m.getTotalAmount() : BigDecimal.ZERO;

                totalQty = totalQty.add(qty);
                weightedFat = weightedFat.add(fat.multiply(qty));
                weightedSnf = weightedSnf.add(snf.multiply(qty));
                totalAmount = totalAmount.add(amt);

                if (includeDateColumn) {
                    table.addCell(styledCell(m.getDate() != null ? m.getDate().toString() : "-", bodyFont, Element.ALIGN_LEFT, rowBg));
                }
                table.addCell(styledCell(m.getFarmer() != null ? nullSafeText(m.getFarmer().getFullName(), "-") : "-", bodyFont, Element.ALIGN_LEFT, rowBg));
                table.addCell(styledCell(m.getShift() != null ? m.getShift().name() : "-", bodyFont, Element.ALIGN_LEFT, rowBg));
                table.addCell(styledCell(scale2(qty).toString(), bodyFont, Element.ALIGN_RIGHT, rowBg));
                table.addCell(styledCell(scale2(fat).toString(), bodyFont, Element.ALIGN_RIGHT, rowBg));
                table.addCell(styledCell(scale2(snf).toString(), bodyFont, Element.ALIGN_RIGHT, rowBg));
                table.addCell(styledCell(scale2(rate).toString(), bodyFont, Element.ALIGN_RIGHT, rowBg));
                table.addCell(styledCell(scale2(amt).toString(), boldFont, Element.ALIGN_RIGHT, rowBg));
                rowIdx++;
            }

            if (rows.isEmpty()) {
                PdfPCell empty = new PdfPCell(new Phrase("No records found for this period.", mutedFont));
                empty.setColspan(cols);
                empty.setPadding(10);
                empty.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(empty);
            }

            document.add(table);

            // 4. Clean Summary Box
            Paragraph summaryHeading = new Paragraph("Summary", sectionFont);
            summaryHeading.setSpacingAfter(6);
            document.add(summaryHeading);

            BigDecimal avgFat = totalQty.compareTo(BigDecimal.ZERO) > 0
                    ? weightedFat.divide(totalQty, 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal avgSnf = totalQty.compareTo(BigDecimal.ZERO) > 0
                    ? weightedSnf.divide(totalQty, 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

            PdfPTable summaryTable = new PdfPTable(2);
            summaryTable.setWidthPercentage(50);
            summaryTable.setHorizontalAlignment(Element.ALIGN_LEFT);
            summaryTable.setWidths(new float[]{1.5f, 1.1f});

            summaryTable.addCell(styledCell("Total Entries", bodyFont, Element.ALIGN_LEFT, Color.WHITE));
            summaryTable.addCell(styledCell(String.valueOf(rows.size()), boldFont, Element.ALIGN_RIGHT, Color.WHITE));
            summaryTable.addCell(styledCell("Total Milk Quantity", bodyFont, Element.ALIGN_LEFT, new Color(248, 250, 252)));
            summaryTable.addCell(styledCell(scale2(totalQty) + " L", boldFont, Element.ALIGN_RIGHT, new Color(248, 250, 252)));
            summaryTable.addCell(styledCell("Average Fat / SNF", bodyFont, Element.ALIGN_LEFT, Color.WHITE));
            summaryTable.addCell(styledCell(avgFat + "% / " + avgSnf + "%", bodyFont, Element.ALIGN_RIGHT, Color.WHITE));
            summaryTable.addCell(styledCell("Total Milk Amount", boldFont, Element.ALIGN_LEFT, new Color(236, 253, 245)));
            summaryTable.addCell(styledCell("Rs. " + scale2(totalAmount), boldFont, Element.ALIGN_RIGHT, new Color(236, 253, 245)));
            if (feedDeduction != null) {
                summaryTable.addCell(styledCell("Feed Deduction", bodyFont, Element.ALIGN_LEFT, Color.WHITE));
                summaryTable.addCell(styledCell("Rs. " + scale2(feedDeduction), bodyFont, Element.ALIGN_RIGHT, Color.WHITE));
            }
            document.add(summaryTable);

            document.close();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("PDF export failed", e);
        }
    }

    private void addStyledHeaderCell(PdfPTable table, String text, Font font, int align) {
        PdfPCell c = new PdfPCell(new Phrase(text, font));
        c.setBackgroundColor(new Color(236, 253, 245));
        c.setBorderColor(new Color(203, 213, 225));
        c.setPadding(6);
        c.setHorizontalAlignment(align);
        table.addCell(c);
    }

    private PdfPCell styledCell(String text, Font font, int align, Color bg) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(bg);
        cell.setBorderColor(new Color(226, 232, 240));
        cell.setPadding(5);
        cell.setHorizontalAlignment(align);
        return cell;
    }

    private static BigDecimal scale2(BigDecimal x) {
        return x == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : x.setScale(2, RoundingMode.HALF_UP);
    }

    private static String nullSafeText(String value, String fallback) {
        return value != null && !value.isBlank() ? value : fallback;
    }

    private static Image loadLogoImage(String base64DataUrl) {
        try {
            if (base64DataUrl == null || base64DataUrl.isBlank() || !base64DataUrl.contains(",")) return null;
            String b64 = base64DataUrl.substring(base64DataUrl.indexOf(",") + 1);
            byte[] bytes = Base64.getDecoder().decode(b64);
            return Image.getInstance(bytes);
        } catch (Exception ignored) {
            return null;
        }
    }

    private byte[] buildExcelDetail(String title, List<MilkCollection> rows, boolean includeDateColumn) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Report");
            int r = 0;
            Row titleRow = sheet.createRow(r++);
            titleRow.createCell(0).setCellValue(title);
            DairyProfileResponse dairy = dairyProfileService.getCurrentUserProfile();
            r++;
            Row dairyRow = sheet.createRow(r++);
            dairyRow.createCell(0).setCellValue(
                    dairy.getDairyName() + " | Owner: " + dairy.getOwnerName() + " | Contact: " + dairy.getContactNumber());

            Row header = sheet.createRow(r++);
            int c = 0;
            if (includeDateColumn) {
                header.createCell(c++).setCellValue("Date");
            }
            header.createCell(c++).setCellValue("Farmer");
            header.createCell(c++).setCellValue("Shift");
            header.createCell(c++).setCellValue("Qty (L)");
            header.createCell(c++).setCellValue("Fat %");
            header.createCell(c++).setCellValue("SNF %");
            header.createCell(c++).setCellValue("Rate");
            header.createCell(c++).setCellValue("Amount");

            for (MilkCollection m : rows) {
                Row row = sheet.createRow(r++);
                c = 0;
                if (includeDateColumn) {
                    row.createCell(c++).setCellValue(m.getDate().toString());
                }
                row.createCell(c++).setCellValue(m.getFarmer().getFullName());
                row.createCell(c++).setCellValue(m.getShift().name());
                row.createCell(c++).setCellValue(m.getQuantityLiters().doubleValue());
                row.createCell(c++).setCellValue(m.getFatPercentage().doubleValue());
                row.createCell(c++).setCellValue(m.getSnfPercentage().doubleValue());
                row.createCell(c++).setCellValue(m.getRatePerLiter().doubleValue());
                row.createCell(c++).setCellValue(m.getTotalAmount().doubleValue());
            }

            if (rows.isEmpty()) {
                Row row = sheet.createRow(r);
                row.createCell(0).setCellValue("No records.");
            }

            int colCount = includeDateColumn ? 8 : 7;
            for (int i = 0; i < colCount; i++) {
                sheet.autoSizeColumn(i);
            }

            wb.write(baos);
            return baos.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Excel export failed", e);
        }
    }
}
