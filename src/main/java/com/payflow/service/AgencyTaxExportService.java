package com.payflow.service;

import com.payflow.entity.Client;
import com.payflow.entity.Invoice;
import com.payflow.entity.MerchantSettings;
import com.payflow.entity.UserAccount;
import com.payflow.repository.ClientRepository;
import com.payflow.repository.InvoiceRepository;
import com.payflow.repository.MerchantSettingsRepository;
import com.payflow.repository.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class AgencyTaxExportService {

    private final CurrentUserService currentUserService;
    private final UserAccountRepository userAccountRepository;
    private final InvoiceRepository invoiceRepository;
    private final ClientRepository clientRepository;
    private final MerchantSettingsRepository merchantSettingsRepository;
    private final AuditLogService auditLogService;

    public AgencyTaxExportService(CurrentUserService currentUserService,
                                  UserAccountRepository userAccountRepository,
                                  InvoiceRepository invoiceRepository,
                                  ClientRepository clientRepository,
                                  MerchantSettingsRepository merchantSettingsRepository,
                                  AuditLogService auditLogService) {
        this.currentUserService = currentUserService;
        this.userAccountRepository = userAccountRepository;
        this.invoiceRepository = invoiceRepository;
        this.clientRepository = clientRepository;
        this.merchantSettingsRepository = merchantSettingsRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public byte[] generateGstr1CsvForCurrentUser() {
        Long userId = currentUserService.requireCurrentUserId();
        UserAccount user = userAccountRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        if (!isActiveAgencyPlan(user)) {
            throw new ResponseStatusException(
                    HttpStatus.PAYMENT_REQUIRED,
                    "One-click GSTR-1 / CA CSV export is an Agency plan feature. Upgrade to Agency in Billing & Plans."
            );
        }

        MerchantSettings settings = merchantSettingsRepository.findByUserId(userId).orElse(null);
        String supplierGstin = (settings != null && settings.getGstin() != null && !settings.getGstin().isBlank())
                ? settings.getGstin().trim()
                : "UNREGISTERED";
        String supplierName = (settings != null && settings.getBusinessName() != null && !settings.getBusinessName().isBlank())
                ? settings.getBusinessName().trim()
                : (user.getName() != null ? user.getName() : "PayFlow Merchant");

        Map<Long, Client> clientMap = clientRepository.findAll().stream()
                .filter(c -> userId.equals(c.getUserId()))
                .collect(Collectors.toMap(Client::getId, c -> c, (a, b) -> a));

        List<Invoice> invoices = invoiceRepository.findAll().stream()
                .filter(inv -> userId.equals(inv.getUserId()))
                .sorted(Comparator.comparing(Invoice::getIssueDate, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        StringBuilder csv = new StringBuilder();
        // UTF-8 BOM for clean Excel compatibility
        csv.append('\uFEFF');
        csv.append(String.join(",",
                "Supplier GSTIN",
                "Supplier Name",
                "Invoice Number",
                "Invoice Date",
                "Due Date",
                "Client Name",
                "Client Email",
                "Client Address",
                "Supply Type",
                "Description",
                "Currency",
                "Taxable Value",
                "CGST (9%)",
                "SGST (9%)",
                "Total Invoice Value",
                "Payment Status",
                "Paid At",
                "Payment Reference"
        )).append("\r\n");

        DateTimeFormatter dtFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

        for (Invoice inv : invoices) {
            Client client = clientMap.get(inv.getClientId());
            String clientName = client != null && client.getName() != null ? client.getName() : "Client #" + inv.getClientId();
            String clientEmail = client != null && client.getEmail() != null ? client.getEmail() : "";
            String clientAddr = client != null && client.getAddress() != null ? client.getAddress() : "";

            String currency = inv.getCurrency() != null ? inv.getCurrency().toUpperCase() : "INR";
            BigDecimal total = inv.getAmount() != null ? inv.getAmount().setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2);

            String supplyType;
            BigDecimal taxableValue;
            BigDecimal cgst;
            BigDecimal sgst;

            if ("INR".equals(currency)) {
                supplyType = "Domestic B2B/B2C (18% GST Incl.)";
                taxableValue = total.divide(new BigDecimal("1.18"), 2, RoundingMode.HALF_UP);
                BigDecimal totalTax = total.subtract(taxableValue);
                cgst = totalTax.divide(new BigDecimal("2"), 2, RoundingMode.HALF_UP);
                sgst = totalTax.subtract(cgst);
            } else {
                supplyType = "Export / Zero-Rated";
                taxableValue = total;
                cgst = BigDecimal.ZERO.setScale(2);
                sgst = BigDecimal.ZERO.setScale(2);
            }

            csv.append(String.join(",",
                    esc(supplierGstin),
                    esc(supplierName),
                    esc(inv.getInvoiceNumber()),
                    esc(inv.getIssueDate() != null ? inv.getIssueDate().toString() : ""),
                    esc(inv.getDueDate() != null ? inv.getDueDate().toString() : ""),
                    esc(clientName),
                    esc(clientEmail),
                    esc(clientAddr),
                    esc(supplyType),
                    esc(inv.getDescription() != null ? inv.getDescription() : ""),
                    esc(currency),
                    taxableValue.toPlainString(),
                    cgst.toPlainString(),
                    sgst.toPlainString(),
                    total.toPlainString(),
                    esc(inv.getStatus() != null ? inv.getStatus() : ""),
                    esc(inv.getPaidAt() != null ? inv.getPaidAt().format(dtFmt) : ""),
                    esc(inv.getPaypalOrderId() != null ? inv.getPaypalOrderId() : "")
            )).append("\r\n");
        }

        auditLogService.logAction(
                "MERCHANT",
                "EXPORT_GSTR1_CSV",
                "INVOICE",
                userId,
                "Exported GSTR-1 / CA CSV report (" + invoices.size() + " invoices)",
                "SUCCESS"
        );

        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private boolean isActiveAgencyPlan(UserAccount user) {
        if (user == null || user.getPlanType() == null) return false;
        if (!"AGENCY".equalsIgnoreCase(user.getPlanType().trim())) return false;
        return user.getPlanExpiresAt() == null || user.getPlanExpiresAt().isAfter(Instant.now());
    }

    private String esc(String val) {
        if (val == null) return "\"\"";
        String cleaned = val.replace("\r", " ").replace("\n", " ").replace("\"", "\"\"");
        return "\"" + cleaned + "\"";
    }
}