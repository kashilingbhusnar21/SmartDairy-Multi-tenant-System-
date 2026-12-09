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
import com.smartdairy.dto.FarmerBillLineItemResponse;
import com.smartdairy.dto.FarmerBillResponse;
import com.smartdairy.entity.Farmer;
import com.smartdairy.entity.FarmerFinancialAccount;
import com.smartdairy.entity.FarmerFinancialTransaction;
import com.smartdairy.entity.MilkCollection;
import com.smartdairy.entity.User;
import com.smartdairy.exception.ResourceNotFoundException;
import com.smartdairy.entity.FarmerBill;
import com.smartdairy.repository.FarmerBillRepository;
import com.smartdairy.repository.FarmerFinancialAccountRepository;
import com.smartdairy.repository.FarmerFinancialTransactionRepository;
import com.smartdairy.repository.FarmerRepository;
import com.smartdairy.repository.FeedPurchaseRepository;
import com.smartdairy.repository.MilkCollectionRepository;
import com.smartdairy.config.CloudinaryFolders;
import com.smartdairy.service.CloudinaryService;
import com.smartdairy.service.DairyProfileService;
import com.smartdairy.service.FarmerFinancialAccountService;
import com.smartdairy.service.FarmerBillService;
import com.smartdairy.service.FinancialCalculationService;
import com.smartdairy.service.FinancialRecoveryService;
import com.smartdairy.service.UserService;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class FarmerBillServiceImpl implements FarmerBillService {

    private final FarmerRepository farmerRepository;
    private final MilkCollectionRepository milkCollectionRepository;
    private final FeedPurchaseRepository feedPurchaseRepository;
    private final FarmerBillRepository farmerBillRepository;
    private final FarmerFinancialAccountRepository financialAccountRepository;
    private final FarmerFinancialAccountService financialAccountService;
    private final FarmerFinancialTransactionRepository financialTransactionRepository;
    private final DairyProfileService dairyProfileService;
    private final UserService userService;
    private final FinancialCalculationService financialCalculationService;
    private final FinancialRecoveryService financialRecoveryService;
    private final CloudinaryService cloudinaryService;

    @Override
    @Transactional
    public FarmerBillResponse preview(
            Long farmerId,
            LocalDate from,
            LocalDate to) {
        User admin = userService.getLoggedInUser();
        Farmer farmer = farmerRepository.findByIdAndAdmin(farmerId, admin)
                .orElseThrow(() -> new ResourceNotFoundException("Farmer not found with id: " + farmerId));
        List<MilkCollection> rows =
                milkCollectionRepository.findDetailedForAdminAndFarmerBetween(admin, farmerId, from, to);
        var dairy = dairyProfileService.getCurrentUserProfile();

        FarmerFinancialAccount financialAccount = financialAccountRepository.findByAdminAndFarmer(admin, farmer)
                .orElse(null);

        BigDecimal pendingAdvance = financialAccount != null ? financialAccount.getPendingAdvance() : BigDecimal.ZERO;
        BigDecimal pendingLoan = financialAccount != null ? financialAccount.getPendingLoan() : BigDecimal.ZERO;
        BigDecimal pendingOther = financialAccount != null ? financialAccount.getPendingOther() : BigDecimal.ZERO;

        BigDecimal adv = pendingAdvance;
        BigDecimal loan = pendingLoan;
        BigDecimal other = pendingOther;

        var existingBills = farmerBillRepository.findByAdminAndFarmerIdAndFromDateAndToDate(admin, farmerId, from, to);
        FarmerBill existingBill = null;
        if (!existingBills.isEmpty()) {
            existingBill = existingBills.get(0);
            adv = existingBill.getAdvancePayment();
            loan = existingBill.getLoanAmount();
            other = existingBill.getOtherDeductions();
            if (existingBills.size() > 1) {
                List<Long> duplicateIds = new java.util.ArrayList<>();
                for (int i = 1; i < existingBills.size(); i++) {
                    duplicateIds.add(existingBills.get(i).getId());
                }
                if (!duplicateIds.isEmpty()) {
                    farmerBillRepository.deleteAllById(duplicateIds);
                }
            }
        }

        BigDecimal totalLiters = BigDecimal.ZERO;
        BigDecimal totalAmount = BigDecimal.ZERO;
        BigDecimal fatWeighted = BigDecimal.ZERO;
        BigDecimal snfWeighted = BigDecimal.ZERO;

        List<FarmerBillLineItemResponse> items = rows.stream().map(m -> {
            return FarmerBillLineItemResponse.builder()
                    .date(m.getDate())
                    .milkType(m.getShift() == null ? "Milk" : m.getShift().name())
                    .liters(m.getQuantityLiters())
                    .fat(m.getFatPercentage())
                    .snf(m.getSnfPercentage())
                    .rate(m.getRatePerLiter())
                    //.amount(m.getTotalAmount())
                    .build();
        }).toList();

        for (MilkCollection m : rows) {
            totalLiters = totalLiters.add(m.getQuantityLiters());
            totalAmount = totalAmount.add(m.getTotalAmount());
            fatWeighted = fatWeighted.add(m.getFatPercentage().multiply(m.getQuantityLiters()));
            snfWeighted = snfWeighted.add(m.getSnfPercentage().multiply(m.getQuantityLiters()));
        }

        var calculation = financialCalculationService.calculateBill(
                farmerId, from, to, totalAmount, adv, loan, other);
        
        BigDecimal feedDeduction = calculation.feedDeduction();
        BigDecimal finalPayable = calculation.netPayable();

        FarmerBill bill;
        if (existingBill != null) {
            bill = existingBill;
            bill.setTotalAmount(calculation.milkBillAmount());
            bill.setFeedDeduction(feedDeduction);
            bill.setAdvancePayment(adv);
            bill.setLoanAmount(loan);
            bill.setOtherDeductions(other);
            bill.setFinalPayableAmount(finalPayable);
            farmerBillRepository.save(bill);
        } else {
            bill = FarmerBill.builder()
                    .admin(admin)
                    .farmer(farmer)
                    .fromDate(from)
                    .toDate(to)
                    .totalAmount(calculation.milkBillAmount())
                    .feedDeduction(feedDeduction)
                    .advancePayment(adv)
                    .loanAmount(loan)
                    .otherDeductions(other)
                    .finalPayableAmount(finalPayable)
                    .build();
            farmerBillRepository.save(bill);
        }

        return FarmerBillResponse.builder()
                .invoiceNumber("INV-" + farmerId + "-" + from.toString().replace("-", "") + "-" + to.toString().replace("-", ""))
                .from(from)
                .to(to)
                .farmerId(farmerId)
                .farmerName(farmer.getFullName())
                .dairyName(dairy.getDairyName())
                .ownerName(dairy.getOwnerName())
                .dairyAddress(dairy.getDairyAddress())
                .contactNumber(dairy.getContactNumber())
                .dairyLogo(dairy.getDairyLogo())
                .items(items)
                .totalMilkQuantity(totalLiters.setScale(2, RoundingMode.HALF_UP))
                .averageFat(div(totalLiters, fatWeighted))
                .averageSnf(div(totalLiters, snfWeighted))
                .averageRate(div(totalLiters, totalAmount))
                .totalAmount(calculation.milkBillAmount())
                .feedDeduction(feedDeduction)
                .advancePayment(adv)
                .loanAmount(loan)
                .otherDeductions(other)
                .finalPayableAmount(finalPayable)
                .pendingAdvance(calculation.pendingAdvanceBefore())
                .pendingLoan(calculation.pendingLoanBefore())
                .pendingOther(calculation.pendingOtherBefore())
                .build();
    }

    @Override
    @Transactional
    public FarmerBillResponse generateFinalBill(
            Long farmerId,
            LocalDate from,
            LocalDate to) {
        User admin = userService.getLoggedInUser();
        Farmer farmer = farmerRepository.findByIdAndAdmin(farmerId, admin)
                .orElseThrow(() -> new ResourceNotFoundException("Farmer not found with id: " + farmerId));

        FarmerFinancialAccount financialAccount = financialAccountService.getOrCreateAccountByFarmer(farmerId);

        BigDecimal adv = financialAccount.getPendingAdvance();
        BigDecimal loan = financialAccount.getPendingLoan();
        BigDecimal other = financialAccount.getPendingOther();

        var calculation = financialCalculationService.calculateBill(
                farmerId, from, to, BigDecimal.ZERO, adv, loan, other);
        
        BigDecimal feedDeduction = calculation.feedDeduction();
        BigDecimal totalOtherRecovery = other;
        
        if (adv.compareTo(financialAccount.getPendingAdvance()) > 0) {
            throw new IllegalArgumentException("Advance payment cannot exceed pending advance. Pending: " + financialAccount.getPendingAdvance() + ", Requested: " + adv);
        }
        if (loan.compareTo(financialAccount.getPendingLoan()) > 0) {
            throw new IllegalArgumentException("Loan recovery cannot exceed pending loan. Pending: " + financialAccount.getPendingLoan() + ", Requested: " + loan);
        }
        if (totalOtherRecovery.compareTo(financialAccount.getPendingOther()) > 0) {
            throw new IllegalArgumentException("Total other deduction recovery cannot exceed pending other. Pending: " + financialAccount.getPendingOther() + ", Requested: " + totalOtherRecovery);
        }

        FarmerBill bill = FarmerBill.builder()
                .admin(admin)
                .farmer(farmer)
                .fromDate(from)
                .toDate(to)
                .totalAmount(calculation.milkBillAmount())
                .feedDeduction(feedDeduction)
                .advancePayment(adv)
                .loanAmount(loan)
                .otherDeductions(other)
                .finalPayableAmount(calculation.netPayable())
                .finalized(true)
                .finalizedAt(java.time.Instant.now())
                .build();
        bill = farmerBillRepository.save(bill);

        financialRecoveryService.recoverBillDeductions(admin, farmer, financialAccount, bill);

        FarmerBillResponse response = preview(farmerId, from, to);

        return response;
    }

    @Override
    @Transactional
    public byte[] export(
            Long farmerId,
            LocalDate from,
            LocalDate to,
            String format) {
        FarmerBillResponse bill = preview(farmerId, from, to);
        boolean xlsx = format != null && (format.equalsIgnoreCase("xlsx") || format.equalsIgnoreCase("excel"));
        
        if (xlsx) {
            return excel(bill);
        }
        
        // PDF generation
        byte[] pdfBytes = pdf(bill);
        
        // Validate PDF
        if (pdfBytes == null || pdfBytes.length < 100) {
            throw new IllegalArgumentException("Invalid Farmer Bill PDF");
        }
        
        log.info("PDF generated. Size: {} bytes", pdfBytes.length);
        
        // Upload to Cloudinary only if needed
        User admin = userService.getLoggedInUser();
        var existingBills = farmerBillRepository.findByAdminAndFarmerIdAndFromDateAndToDate(admin, farmerId, from, to);
        if (!existingBills.isEmpty()) {
            FarmerBill farmerBill = existingBills.get(0);
            
            // Idempotency check - skip if already uploaded
            if (!shouldUpload(farmerBill)) {
                log.info("PDF already uploaded. Skipping Cloudinary upload.");
                return pdfBytes;
            }
            
            // Upload to Cloudinary BEFORE DB save
            String secureUrl = null;
            try {
                String prefix = "farmer-bill-" + farmerBill.getId();
                String folder = CloudinaryFolders.FARMER_BILLS;

                log.info("Uploading Farmer Bill to Cloudinary...");
                secureUrl = cloudinaryService.uploadPdf(pdfBytes, prefix, folder);

                log.info("Upload success: {}", secureUrl);

            } catch (Exception e) {
                log.error("Cloudinary upload failed, continuing without storing URL", e);
            }
            
            // Save URL to DB only if upload successful
            if (secureUrl != null) {
                farmerBill.setPdfUrl(secureUrl);
                farmerBillRepository.save(farmerBill);
            }
        }
        
        return pdfBytes;
    }

    private boolean shouldUpload(FarmerBill bill) {
        return bill.getPdfUrl() == null || bill.getPdfUrl().isBlank();
    }

    private byte[] pdf(FarmerBillResponse b) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(doc, baos);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(6, 95, 70));
            Font sectionFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, new Color(30, 41, 59));
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 9.5f, Color.BLACK);
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9.5f, Color.BLACK);
            Font mutedFont = FontFactory.getFont(FontFactory.HELVETICA, 9, new Color(71, 85, 105));

            // 1. Clean 2-Column Header: Logo (Left) | Dairy & Owner Info (Right)
            PdfPTable headerTable = new PdfPTable(2);
            headerTable.setWidthPercentage(100);
            headerTable.setWidths(new float[]{1.2f, 4.8f});
            headerTable.setSpacingAfter(10);

            PdfPCell logoCell = new PdfPCell();
            logoCell.setBorder(Rectangle.NO_BORDER);
            logoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            Image logoImg = loadLogoImage(b.getDairyLogo());
            if (logoImg != null) {
                logoImg.scaleToFit(64, 64);
                logoCell.addElement(logoImg);
            }
            headerTable.addCell(logoCell);

            PdfPCell infoCell = new PdfPCell();
            infoCell.setBorder(Rectangle.NO_BORDER);
            infoCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            infoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);

            Paragraph dairyTitle = new Paragraph(nullSafeText(b.getDairyName(), "Dairy Bill"), titleFont);
            dairyTitle.setAlignment(Element.ALIGN_RIGHT);
            infoCell.addElement(dairyTitle);

            Paragraph ownerLine = new Paragraph("Owner: " + nullSafeText(b.getOwnerName(), "-"), boldFont);
            ownerLine.setAlignment(Element.ALIGN_RIGHT);
            infoCell.addElement(ownerLine);

            Paragraph addrLine = new Paragraph("Address: " + nullSafeText(b.getDairyAddress(), "-"), mutedFont);
            addrLine.setAlignment(Element.ALIGN_RIGHT);
            infoCell.addElement(addrLine);

            Paragraph contactLine = new Paragraph("Contact: " + nullSafeText(b.getContactNumber(), "-"), mutedFont);
            contactLine.setAlignment(Element.ALIGN_RIGHT);
            infoCell.addElement(contactLine);

            headerTable.addCell(infoCell);
            doc.add(headerTable);

            // 2. Farmer & Invoice Metadata Strip
            PdfPTable metaTable = new PdfPTable(2);
            metaTable.setWidthPercentage(100);
            metaTable.setWidths(new float[]{1f, 1f});
            metaTable.setSpacingAfter(12);

            PdfPCell farmerMeta = new PdfPCell();
            farmerMeta.setBackgroundColor(new Color(248, 250, 252));
            farmerMeta.setBorderColor(new Color(226, 232, 240));
            farmerMeta.setPadding(8);
            farmerMeta.addElement(new Paragraph("Farmer: " + nullSafeText(b.getFarmerName(), "-") + " (ID: " + b.getFarmerId() + ")", boldFont));
            metaTable.addCell(farmerMeta);

            PdfPCell invoiceMeta = new PdfPCell();
            invoiceMeta.setBackgroundColor(new Color(248, 250, 252));
            invoiceMeta.setBorderColor(new Color(226, 232, 240));
            invoiceMeta.setPadding(8);
            Paragraph invP = new Paragraph("Invoice: " + nullSafeText(b.getInvoiceNumber(), "-"), boldFont);
            invP.setAlignment(Element.ALIGN_RIGHT);
            invoiceMeta.addElement(invP);
            Paragraph rangeP = new Paragraph("Period: " + b.getFrom() + " to " + b.getTo(), mutedFont);
            rangeP.setAlignment(Element.ALIGN_RIGHT);
            invoiceMeta.addElement(rangeP);
            metaTable.addCell(invoiceMeta);

            doc.add(metaTable);

            // 3. Properly Aligned 7-Column Milk Collection Table
            PdfPTable t = new PdfPTable(7);
            t.setWidthPercentage(100);
            t.setWidths(new float[]{1.7f, 1.4f, 1.2f, 1.0f, 1.0f, 1.3f, 1.5f});
            t.setHeaderRows(1);
            t.setSpacingAfter(14);

            List<String> headers = List.of("Date", "Milk Type", "Liters", "Fat (%)", "SNF (%)", "Rate (Rs.)", "Amount (Rs.)");
            for (int i = 0; i < headers.size(); i++) {
                PdfPCell c = new PdfPCell(new Phrase(headers.get(i), boldFont));
                c.setBackgroundColor(new Color(236, 253, 245));
                c.setBorderColor(new Color(203, 213, 225));
                c.setPadding(6);
                c.setHorizontalAlignment(i >= 2 ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
                t.addCell(c);
            }

            int rowIdx = 0;
            for (FarmerBillLineItemResponse r : b.getItems()) {
                Color rowBg = (rowIdx % 2 == 0) ? Color.WHITE : new Color(248, 250, 252);
                BigDecimal amount = r.getAmount() != null
                        ? r.getAmount()
                        : n(r.getLiters()).multiply(n(r.getRate())).setScale(2, RoundingMode.HALF_UP);

                t.addCell(billCell(r.getDate() != null ? r.getDate().toString() : "-", bodyFont, Element.ALIGN_LEFT, rowBg));
                t.addCell(billCell(nullSafeText(r.getMilkType(), "-"), bodyFont, Element.ALIGN_LEFT, rowBg));
                t.addCell(billCell(n(r.getLiters()).toString(), bodyFont, Element.ALIGN_RIGHT, rowBg));
                t.addCell(billCell(n(r.getFat()).toString(), bodyFont, Element.ALIGN_RIGHT, rowBg));
                t.addCell(billCell(n(r.getSnf()).toString(), bodyFont, Element.ALIGN_RIGHT, rowBg));
                t.addCell(billCell(n(r.getRate()).toString(), bodyFont, Element.ALIGN_RIGHT, rowBg));
                t.addCell(billCell(n(amount).toString(), boldFont, Element.ALIGN_RIGHT, rowBg));
                rowIdx++;
            }
            doc.add(t);

            // 4. Summary Only (No Deductions Table)
            Paragraph summaryHeading = new Paragraph("Summary", sectionFont);
            summaryHeading.setSpacingAfter(6);
            doc.add(summaryHeading);

            PdfPTable summaryTable = new PdfPTable(2);
            summaryTable.setWidthPercentage(55);
            summaryTable.setHorizontalAlignment(Element.ALIGN_LEFT);
            summaryTable.setWidths(new float[]{1.6f, 1.2f});
            summaryTable.setSpacingAfter(24);

            addSummaryRow(summaryTable, "Total Milk Quantity", n(b.getTotalMilkQuantity()) + " L", bodyFont, boldFont, Color.WHITE);
            addSummaryRow(summaryTable, "Average Fat", n(b.getAverageFat()) + " %", bodyFont, bodyFont, new Color(248, 250, 252));
            addSummaryRow(summaryTable, "Average SNF", n(b.getAverageSnf()) + " %", bodyFont, bodyFont, Color.WHITE);
            addSummaryRow(summaryTable, "Average Rate", "Rs. " + n(b.getAverageRate()) + " / L", bodyFont, bodyFont, new Color(248, 250, 252));
            addSummaryRow(summaryTable, "Total Amount", "Rs. " + n(b.getTotalAmount()), boldFont, boldFont, new Color(236, 253, 245));
            doc.add(summaryTable);

            // 5. Signatures
            PdfPTable sigTable = new PdfPTable(2);
            sigTable.setWidthPercentage(100);
            PdfPCell fSig = new PdfPCell(new Phrase("Farmer Signature: ______________________", bodyFont));
            fSig.setBorder(Rectangle.NO_BORDER);
            sigTable.addCell(fSig);

            PdfPCell oSig = new PdfPCell(new Phrase("Dairy Owner Signature: ______________________", bodyFont));
            oSig.setBorder(Rectangle.NO_BORDER);
            oSig.setHorizontalAlignment(Element.ALIGN_RIGHT);
            sigTable.addCell(oSig);
            doc.add(sigTable);

            doc.close();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Farmer bill PDF export failed", e);
        }
    }

    private byte[] excel(FarmerBillResponse b) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Sheet sh = wb.createSheet("Farmer Bill");
            int r = 0;
            sh.createRow(r++).createCell(0).setCellValue(b.getDairyName());
            sh.createRow(r++).createCell(0).setCellValue("Owner: " + b.getOwnerName());
            sh.createRow(r++).createCell(0).setCellValue("Address: " + b.getDairyAddress());
            sh.createRow(r++).createCell(0).setCellValue("Contact: " + b.getContactNumber());
            sh.createRow(r++).createCell(0).setCellValue("Invoice: " + b.getInvoiceNumber());
            sh.createRow(r++).createCell(0).setCellValue("Date Range: " + b.getFrom() + " to " + b.getTo());
            sh.createRow(r++).createCell(0).setCellValue("Farmer: " + b.getFarmerName() + " (ID: " + b.getFarmerId() + ")");
            r++;
            Row h = sh.createRow(r++);
            String[] cols = {"Date", "Milk Type", "Liters", "Fat", "SNF", "Rate", "Amount"};
            for (int i = 0; i < cols.length; i++) h.createCell(i).setCellValue(cols[i]);
            for (FarmerBillLineItemResponse x : b.getItems()) {
                Row row = sh.createRow(r++);
                row.createCell(0).setCellValue(x.getDate().toString());
                row.createCell(1).setCellValue(x.getMilkType());
                row.createCell(2).setCellValue(x.getLiters().doubleValue());
                row.createCell(3).setCellValue(x.getFat().doubleValue());
                row.createCell(4).setCellValue(x.getSnf().doubleValue());
                row.createCell(5).setCellValue(x.getRate().doubleValue());
                row.createCell(6).setCellValue(x.getAmount().doubleValue());
            }
            r++;
            sh.createRow(r++).createCell(0).setCellValue("Total Milk Quantity: " + b.getTotalMilkQuantity());
            sh.createRow(r++).createCell(0).setCellValue("Average Fat: " + b.getAverageFat());
            sh.createRow(r++).createCell(0).setCellValue("Average SNF: " + b.getAverageSnf());
            sh.createRow(r++).createCell(0).setCellValue("Average Rate: " + b.getAverageRate());
            sh.createRow(r++).createCell(0).setCellValue("Total Amount: " + b.getTotalAmount());
            sh.createRow(r++).createCell(0).setCellValue("Feed Deduction: " + b.getFeedDeduction());
            sh.createRow(r++).createCell(0).setCellValue("Advance Payment: " + b.getAdvancePayment());
            sh.createRow(r++).createCell(0).setCellValue("Loan Amount: " + b.getLoanAmount());
            sh.createRow(r++).createCell(0).setCellValue("Other Deductions: " + b.getOtherDeductions());
            sh.createRow(r++).createCell(0).setCellValue("Final Payable Amount: " + b.getFinalPayableAmount());
            sh.createRow(r++).createCell(0).setCellValue("Farmer Signature: ____________________");
            sh.createRow(r++).createCell(0).setCellValue("Dairy Owner Signature: ____________________");
            for (int i = 0; i < 7; i++) sh.autoSizeColumn(i);
            wb.write(baos);
            return baos.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Farmer bill Excel export failed", e);
        }
    }

    private static BigDecimal div(BigDecimal qty, BigDecimal amount) {
        if (qty.compareTo(BigDecimal.ZERO) == 0) return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        return amount.divide(qty, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal n(BigDecimal x) {
        return x == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : x.setScale(2, RoundingMode.HALF_UP);
    }

    private static PdfPCell billCell(String text, Font font, int align, Color bg) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(bg);
        cell.setBorderColor(new Color(226, 232, 240));
        cell.setPadding(5);
        cell.setHorizontalAlignment(align);
        return cell;
    }

    private static void addSummaryRow(
            PdfPTable table, String label, String value, Font labelFont, Font valueFont, Color bg) {
        table.addCell(billCell(label, labelFont, Element.ALIGN_LEFT, bg));
        table.addCell(billCell(value, valueFont, Element.ALIGN_RIGHT, bg));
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
            // keep bill generation resilient even when logo payload is malformed
            return null;
        }
    }

}
