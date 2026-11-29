package com.payflow.service;

import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.payflow.entity.Client;
import com.payflow.entity.Invoice;
import com.payflow.entity.MerchantSettings;
import com.payflow.repository.ClientRepository;
import com.payflow.repository.InvoiceRepository;
import com.payflow.repository.MerchantSettingsRepository;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.util.Map;

@Service
public class InvoicePdfService {

    private final InvoiceRepository invoiceRepository;
    private final ClientRepository clientRepository;
    private final MerchantSettingsRepository merchantSettingsRepository;
    private final CurrentUserService currentUserService;
    private final SubscriptionService subscriptionService;

    public InvoicePdfService(InvoiceRepository invoiceRepository,
                             ClientRepository clientRepository,
                             MerchantSettingsRepository merchantSettingsRepository,
                             CurrentUserService currentUserService,
                             SubscriptionService subscriptionService) {
        this.invoiceRepository = invoiceRepository;
        this.clientRepository = clientRepository;
        this.merchantSettingsRepository = merchantSettingsRepository;
        this.currentUserService = currentUserService;
        this.subscriptionService = subscriptionService;
    }

    public byte[] generateInvoicePdf(Long invoiceId) {
        Long userId = currentUserService.requireCurrentUserId();
        Invoice invoice = invoiceRepository.findByIdAndUserId(invoiceId, userId)
                .orElseThrow(() -> new RuntimeException("Invoice not found with ID: " + invoiceId));

        Client client = clientRepository.findById(invoice.getClientId()).orElse(null);
        MerchantSettings settings = merchantSettingsRepository.findAll().stream()
                .filter(s -> userId.equals(s.getUserId()))
                .findFirst()
                .orElse(null);

        Map<String, Object> sub = subscriptionService.getCurrentSubscription();
        boolean isPaidPlan = Boolean.TRUE.equals(sub.get("isPaid"));

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 42, 42, 42, 42);
            PdfWriter.getInstance(document, out);
            document.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 20, new Color(29, 78, 216));
            Font headingFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, new Color(30, 41, 59));
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 10, new Color(51, 65, 85));
            Font mutedFont = FontFactory.getFont(FontFactory.HELVETICA, 9, new Color(100, 116, 139));
            Font badgeFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.WHITE);

            String businessName = (settings != null && settings.getBusinessName() != null && !settings.getBusinessName().isBlank())
                    ? settings.getBusinessName()
                    : "PayFlow Merchant";

            // Header Table
            PdfPTable headerTable = new PdfPTable(2);
            headerTable.setWidthPercentage(100);
            headerTable.setWidths(new float[]{60f, 40f});

            PdfPCell leftHeader = new PdfPCell();
            leftHeader.setBorder(Rectangle.NO_BORDER);
            leftHeader.addElement(new Paragraph(businessName, titleFont));
            if (settings != null && settings.getEmail() != null) {
                leftHeader.addElement(new Paragraph(settings.getEmail(), mutedFont));
            }
            if (isPaidPlan && settings != null) {
                if (settings.getGstin() != null && !settings.getGstin().isBlank()) {
                    leftHeader.addElement(new Paragraph("GSTIN / Tax ID: " + settings.getGstin(), bodyFont));
                }
                if (settings.getBusinessAddress() != null && !settings.getBusinessAddress().isBlank()) {
                    leftHeader.addElement(new Paragraph(settings.getBusinessAddress(), mutedFont));
                }
            }

            PdfPCell rightHeader = new PdfPCell();
            rightHeader.setBorder(Rectangle.NO_BORDER);
            rightHeader.setHorizontalAlignment(Element.ALIGN_RIGHT);
            Paragraph invLabel = new Paragraph("INVOICE", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, new Color(15, 23, 42)));
            invLabel.setAlignment(Element.ALIGN_RIGHT);
            rightHeader.addElement(invLabel);

            Paragraph invNum = new Paragraph("# " + invoice.getInvoiceNumber(), headingFont);
            invNum.setAlignment(Element.ALIGN_RIGHT);
            rightHeader.addElement(invNum);

            Paragraph statusPara = new Paragraph("Status: " + invoice.getStatus(), bodyFont);
            statusPara.setAlignment(Element.ALIGN_RIGHT);
            rightHeader.addElement(statusPara);

            headerTable.addCell(leftHeader);
            headerTable.addCell(rightHeader);
            document.add(headerTable);

            document.add(new Paragraph(" "));

            // Bill To & Dates Table
            PdfPTable metaTable = new PdfPTable(2);
            metaTable.setWidthPercentage(100);
            metaTable.setWidths(new float[]{55f, 45f});

            PdfPCell billToCell = new PdfPCell();
            billToCell.setBorderColor(new Color(226, 232, 240));
            billToCell.setPadding(10f);
            billToCell.addElement(new Paragraph("BILL TO", headingFont));
            billToCell.addElement(new Paragraph(client != null ? client.getName() : "Valued Client", bodyFont));
            if (client != null && client.getEmail() != null) {
                billToCell.addElement(new Paragraph(client.getEmail(), mutedFont));
            }

            PdfPCell dateCell = new PdfPCell();
            dateCell.setBorderColor(new Color(226, 232, 240));
            dateCell.setPadding(10f);
            dateCell.addElement(new Paragraph("INVOICE DATES", headingFont));
            dateCell.addElement(new Paragraph("Issue Date: " + invoice.getIssueDate(), bodyFont));
            dateCell.addElement(new Paragraph("Due Date: " + invoice.getDueDate(), bodyFont));

            metaTable.addCell(billToCell);
            metaTable.addCell(dateCell);
            document.add(metaTable);

            document.add(new Paragraph(" "));

            // Line Items Table
            PdfPTable itemTable = new PdfPTable(2);
            itemTable.setWidthPercentage(100);
            itemTable.setWidths(new float[]{72f, 28f});

            PdfPCell descHead = new PdfPCell(new Phrase("Description", badgeFont));
            descHead.setBackgroundColor(new Color(29, 78, 216));
            descHead.setPadding(9f);
            descHead.setBorder(Rectangle.NO_BORDER);

            PdfPCell amtHead = new PdfPCell(new Phrase("Amount", badgeFont));
            amtHead.setBackgroundColor(new Color(29, 78, 216));
            amtHead.setPadding(9f);
            amtHead.setHorizontalAlignment(Element.ALIGN_RIGHT);
            amtHead.setBorder(Rectangle.NO_BORDER);

            itemTable.addCell(descHead);
            itemTable.addCell(amtHead);

            String descText = (invoice.getDescription() != null && !invoice.getDescription().isBlank())
                    ? invoice.getDescription()
                    : "Professional Services (" + invoice.getInvoiceNumber() + ")";

            PdfPCell descBody = new PdfPCell(new Phrase(descText, bodyFont));
            descBody.setPadding(12f);
            descBody.setBorderColor(new Color(226, 232, 240));

            PdfPCell amtBody = new PdfPCell(new Phrase(invoice.getCurrency() + " " + invoice.getAmount(), headingFont));
            amtBody.setPadding(12f);
            amtBody.setHorizontalAlignment(Element.ALIGN_RIGHT);
            amtBody.setBorderColor(new Color(226, 232, 240));

            itemTable.addCell(descBody);
            itemTable.addCell(amtBody);

            // Total Row
            PdfPCell totalLabel = new PdfPCell(new Phrase("Total Due", headingFont));
            totalLabel.setPadding(10f);
            totalLabel.setHorizontalAlignment(Element.ALIGN_RIGHT);
            totalLabel.setBackgroundColor(new Color(248, 250, 252));
            totalLabel.setBorderColor(new Color(226, 232, 240));

            PdfPCell totalVal = new PdfPCell(new Phrase(invoice.getCurrency() + " " + invoice.getAmount(), titleFont));
            totalVal.setPadding(10f);
            totalVal.setHorizontalAlignment(Element.ALIGN_RIGHT);
            totalVal.setBackgroundColor(new Color(248, 250, 252));
            totalVal.setBorderColor(new Color(226, 232, 240));

            itemTable.addCell(totalLabel);
            itemTable.addCell(totalVal);
            document.add(itemTable);

            document.add(new Paragraph(" "));

            if (invoice.getPaypalPaymentLink() != null && !invoice.getPaypalPaymentLink().isBlank()) {
                document.add(new Paragraph("Online Payment Link: " + invoice.getPaypalPaymentLink(), bodyFont));
            }

            if (isPaidPlan && settings != null && settings.getPaymentNotes() != null && !settings.getPaymentNotes().isBlank()) {
                document.add(new Paragraph("Payment Instructions: " + settings.getPaymentNotes(), bodyFont));
            }

            document.add(new Paragraph(" "));
            document.add(new Paragraph(" "));

            if (!isPaidPlan) {
                Paragraph watermark = new Paragraph(
                        "Generated & Sent via PayFlow Agent (Free Tier) — Upgrade to Pro for White-Label PDFs & Custom GSTIN",
                        FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 8.5f, new Color(148, 163, 184))
                );
                watermark.setAlignment(Element.ALIGN_CENTER);
                document.add(watermark);
            } else {
                Paragraph thankYou = new Paragraph("Thank you for your business!", mutedFont);
                thankYou.setAlignment(Element.ALIGN_CENTER);
                document.add(thankYou);
            }

            document.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate invoice PDF: " + e.getMessage(), e);
        }
    }
}