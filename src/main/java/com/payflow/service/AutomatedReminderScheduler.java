package com.payflow.service;

import com.payflow.entity.AuditLog;
import com.payflow.entity.Client;
import com.payflow.entity.Invoice;
import com.payflow.entity.MerchantSettings;
import com.payflow.entity.UserAccount;
import com.payflow.repository.AuditLogRepository;
import com.payflow.repository.ClientRepository;
import com.payflow.repository.InvoiceRepository;
import com.payflow.repository.MerchantSettingsRepository;
import com.payflow.repository.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AutomatedReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(AutomatedReminderScheduler.class);

    private final UserAccountRepository userAccountRepository;
    private final InvoiceRepository invoiceRepository;
    private final ClientRepository clientRepository;
    private final MerchantSettingsRepository merchantSettingsRepository;
    private final AuditLogRepository auditLogRepository;
    private final EmailService emailService;
    private final CurrentUserService currentUserService;

    public AutomatedReminderScheduler(UserAccountRepository userAccountRepository,
                                      InvoiceRepository invoiceRepository,
                                      ClientRepository clientRepository,
                                      MerchantSettingsRepository merchantSettingsRepository,
                                      AuditLogRepository auditLogRepository,
                                      EmailService emailService,
                                      CurrentUserService currentUserService) {
        this.userAccountRepository = userAccountRepository;
        this.invoiceRepository = invoiceRepository;
        this.clientRepository = clientRepository;
        this.merchantSettingsRepository = merchantSettingsRepository;
        this.auditLogRepository = auditLogRepository;
        this.emailService = emailService;
        this.currentUserService = currentUserService;
    }

    @Scheduled(fixedDelay = 21600000, initialDelay = 60000)
    @Transactional
    public void runScheduledSweep() {
        List<UserAccount> users = userAccountRepository.findAll();
        int totalSent = 0;
        for (UserAccount user : users) {
            if (isPaidPlan(user)) {
                int[] counts = processUserInvoices(user);
                totalSent += counts[0];
            }
        }
        if (totalSent > 0) {
            log.info("Auto-reminder scheduler completed: {} reminder(s) sent across Pro/Agency accounts.", totalSent);
        }
    }

    @Transactional
    public Map<String, Object> runForCurrentUser() {
        Long userId = currentUserService.requireCurrentUserId();
        UserAccount user = userAccountRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        if (!isPaidPlan(user)) {
            throw new ResponseStatusException(
                    HttpStatus.PAYMENT_REQUIRED,
                    "Auto-scheduled payment reminders require a Pro or Agency plan. Upgrade in Billing & Plans."
            );
        }

        int[] counts = processUserInvoices(user);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "SUCCESS");
        result.put("sentCount", counts[0]);
        result.put("skippedCount", counts[1]);
        result.put("message", counts[0] > 0
                ? "Sent " + counts[0] + " automated payment reminder(s)."
                : "No eligible overdue invoices needed a reminder right now.");
        return result;
    }

    private boolean isPaidPlan(UserAccount user) {
        if (user == null || user.getPlanType() == null) return false;
        String plan = user.getPlanType().toUpperCase();
        boolean paidTier = "PRO".equals(plan) || "AGENCY".equals(plan);
        if (!paidTier) return false;
        return user.getPlanExpiresAt() == null || user.getPlanExpiresAt().isAfter(Instant.now());
    }

    private int[] processUserInvoices(UserAccount user) {
        Long userId = user.getId();
        MerchantSettings settings = merchantSettingsRepository.findByUserId(userId).orElse(null);
        int maxReminders = (settings != null && settings.getMaxReminders() != null) ? settings.getMaxReminders() : 3;
        int cooldownDays = (settings != null && settings.getCooldownDays() != null) ? settings.getCooldownDays() : 3;
        String businessName = (settings != null && settings.getBusinessName() != null && !settings.getBusinessName().isBlank())
                ? settings.getBusinessName()
                : (user.getName() != null ? user.getName() : "PayFlow Merchant");

        LocalDate today = LocalDate.now();
        LocalDateTime now = LocalDateTime.now();
        int sent = 0;
        int skipped = 0;

        List<Invoice> invoices = invoiceRepository.findAll().stream().filter(i -> userId.equals(i.getUserId())).toList();
        for (Invoice inv : invoices) {
            String status = inv.getStatus() != null ? inv.getStatus().toUpperCase() : "";
            if ("PAID".equals(status) || "CANCELLED".equals(status)) {
                continue;
            }
            if (inv.getDueDate() == null || inv.getDueDate().isAfter(today)) {
                skipped++;
                continue;
            }
            if (inv.getReminderCount() >= maxReminders) {
                skipped++;
                continue;
            }
            if (inv.getLastReminderSentAt() != null &&
                    ChronoUnit.DAYS.between(inv.getLastReminderSentAt(), now) < cooldownDays) {
                skipped++;
                continue;
            }

            Client client = clientRepository.findById(inv.getClientId()).orElse(null);
            if (client == null || client.getEmail() == null || client.getEmail().isBlank()) {
                skipped++;
                continue;
            }

            long overdueDays = Math.max(0, ChronoUnit.DAYS.between(inv.getDueDate(), today));
            String subject = "Payment Reminder: Invoice " + inv.getInvoiceNumber() + " from " + businessName;
            StringBuilder body = new StringBuilder();
            body.append("Hi ").append(client.getName() != null ? client.getName() : "there").append(",\n\n");
            body.append("This is a friendly automated reminder regarding invoice ")
                .append(inv.getInvoiceNumber())
                .append(" for ")
                .append(inv.getCurrency()).append(" ").append(inv.getAmount())
                .append(", which was due on ").append(inv.getDueDate());
            if (overdueDays > 0) {
                body.append(" (").append(overdueDays).append(" day(s) overdue)");
            }
            body.append(".\n\n");
            if (inv.getPaypalPaymentLink() != null && !inv.getPaypalPaymentLink().isBlank()) {
                body.append("You can complete your payment online here:\n")
                    .append(inv.getPaypalPaymentLink()).append("\n\n");
            }
            body.append("Thank you,\n").append(businessName);

            emailService.send(client.getEmail(), subject, body.toString());

            inv.setReminderCount(inv.getReminderCount() + 1);
            inv.setLastReminderSentAt(now);
            invoiceRepository.save(inv);

            AuditLog logEntry = new AuditLog(
                    "AUTO_SCHEDULER",
                    "AUTO_REMINDER_SENT",
                    "INVOICE",
                    inv.getId(),
                    "Auto-sent reminder #" + inv.getReminderCount() + " to " + client.getEmail(),
                    "SUCCESS"
            );
            logEntry.setUserId(userId);
            auditLogRepository.save(logEntry);

            sent++;
        }
        return new int[]{sent, skipped};
    }
}