package com.payflow.service;

import com.payflow.entity.UserAccount;
import com.payflow.repository.InvoiceRepository;
import com.payflow.repository.UserAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class SubscriptionService {

    public static final int FREE_MONTHLY_INVOICE_LIMIT = 5;
    public static final int FREE_MONTHLY_AI_LIMIT = 10;

    private final UserAccountRepository userAccountRepository;
    private final InvoiceRepository invoiceRepository;
    private final CurrentUserService currentUserService;
    private final AuditLogService auditLogService;

    public SubscriptionService(UserAccountRepository userAccountRepository,
                               InvoiceRepository invoiceRepository,
                               CurrentUserService currentUserService,
                               AuditLogService auditLogService) {
        this.userAccountRepository = userAccountRepository;
        this.invoiceRepository = invoiceRepository;
        this.currentUserService = currentUserService;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public Map<String, Object> getCurrentSubscription() {
        UserAccount user = requireUserWithCurrentMonthReset();
        String effectivePlan = resolveEffectivePlan(user);
        long invoicesUsedThisMonth = countInvoicesThisMonth(user.getId());

        boolean isPaid = "PRO".equals(effectivePlan) || "AGENCY".equals(effectivePlan);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("planType", effectivePlan);
        response.put("isPaid", isPaid);
        response.put("planExpiresAt", user.getPlanExpiresAt());
        response.put("invoicesUsed", invoicesUsedThisMonth);
        response.put("invoiceLimit", isPaid ? -1 : FREE_MONTHLY_INVOICE_LIMIT);
        response.put("aiCommandsUsed", user.getAiCommandsUsed());
        response.put("aiCommandLimit", isPaid ? -1 : FREE_MONTHLY_AI_LIMIT);
        return response;
    }

    @Transactional
    public void checkInvoiceQuota(Long userId) {
        UserAccount user = requireUserWithCurrentMonthReset(userId);
        String effectivePlan = resolveEffectivePlan(user);
        if ("PRO".equals(effectivePlan) || "AGENCY".equals(effectivePlan)) {
            return;
        }
        long used = countInvoicesThisMonth(userId);
        if (used >= FREE_MONTHLY_INVOICE_LIMIT) {
            throw new IllegalStateException("Free plan monthly limit reached (" + FREE_MONTHLY_INVOICE_LIMIT + " invoices/month). Upgrade to Pro for unlimited invoices.");
        }
    }

    @Transactional
    public void checkAndConsumeAiQuota(Long userId) {
        UserAccount user = requireUserWithCurrentMonthReset(userId);
        String effectivePlan = resolveEffectivePlan(user);
        if (!"PRO".equals(effectivePlan) && !"AGENCY".equals(effectivePlan)) {
            if (user.getAiCommandsUsed() >= FREE_MONTHLY_AI_LIMIT) {
                throw new IllegalStateException("Free plan monthly AI limit reached (" + FREE_MONTHLY_AI_LIMIT + " AI commands/month). Upgrade to Pro for unlimited AI Agent access.");
            }
        }
        user.setAiCommandsUsed(user.getAiCommandsUsed() + 1);
        user.setUpdatedAt(Instant.now());
        userAccountRepository.save(user);
    }

    @Transactional
    public Map<String, Object> upgradePlan(String targetPlan) {
        if (targetPlan == null) {
            throw new IllegalArgumentException("Plan type is required (FREE, PRO, or AGENCY)");
        }
        String normalized = targetPlan.trim().toUpperCase();
        if (!List.of("FREE", "PRO", "AGENCY").contains(normalized)) {
            throw new IllegalArgumentException("Invalid plan: " + targetPlan);
        }

        UserAccount user = requireUserWithCurrentMonthReset();
        user.setPlanType(normalized);
        if ("FREE".equals(normalized)) {
            user.setPlanExpiresAt(null);
        } else {
            user.setPlanExpiresAt(Instant.now().plus(30, ChronoUnit.DAYS));
        }
        user.setUpdatedAt(Instant.now());
        userAccountRepository.save(user);

        auditLogService.logAction(
            "MERCHANT",
            "CHANGE_SUBSCRIPTION_PLAN",
            "USER",
            user.getId(),
            "Switched subscription plan to " + normalized,
            "SUCCESS"
        );

        return getCurrentSubscription();
    }

    private UserAccount requireUserWithCurrentMonthReset() {
        return requireUserWithCurrentMonthReset(currentUserService.requireCurrentUserId());
    }

    private UserAccount requireUserWithCurrentMonthReset(Long userId) {
        UserAccount user = userAccountRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        String currentYm = YearMonth.now().toString();
        if (!currentYm.equals(user.getUsageMonth())) {
            user.setUsageMonth(currentYm);
            user.setAiCommandsUsed(0);
            userAccountRepository.save(user);
        }
        return user;
    }

    private String resolveEffectivePlan(UserAccount user) {
        String plan = user.getPlanType() != null ? user.getPlanType().toUpperCase() : "FREE";
        if (!"FREE".equals(plan) && user.getPlanExpiresAt() != null && user.getPlanExpiresAt().isBefore(Instant.now())) {
            user.setPlanType("FREE");
            user.setPlanExpiresAt(null);
            userAccountRepository.save(user);
            return "FREE";
        }
        return plan;
    }

    private long countInvoicesThisMonth(Long userId) {
        YearMonth currentYm = YearMonth.now();
        return invoiceRepository.findAllByUserId(userId).stream()
                .filter(inv -> inv.getIssueDate() != null && YearMonth.from(inv.getIssueDate()).equals(currentYm))
                .count();
    }
}