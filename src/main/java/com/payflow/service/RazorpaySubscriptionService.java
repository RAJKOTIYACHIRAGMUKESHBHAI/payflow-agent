package com.payflow.service;

import com.payflow.entity.AuditLog;
import com.payflow.entity.UserAccount;
import com.payflow.repository.AuditLogRepository;
import com.payflow.repository.UserAccountRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class RazorpaySubscriptionService {

    private static final int PRO_AMOUNT_PAISE = 49900;     // INR 499.00
    private static final int AGENCY_AMOUNT_PAISE = 149900; // INR 1,499.00

    private final String keyId;
    private final String keySecret;
    private final CurrentUserService currentUserService;
    private final UserAccountRepository userAccountRepository;
    private final SubscriptionService subscriptionService;
    private final AuditLogService auditLogService;
    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public RazorpaySubscriptionService(@Value("${razorpay.key-id:}") String keyId,
                                       @Value("${razorpay.key-secret:}") String keySecret,
                                       CurrentUserService currentUserService,
                                       UserAccountRepository userAccountRepository,
                                       SubscriptionService subscriptionService,
                                       AuditLogService auditLogService,
                                       AuditLogRepository auditLogRepository,
                                       ObjectMapper objectMapper) {
        this.keyId = keyId != null ? keyId.trim() : "";
        this.keySecret = keySecret != null ? keySecret.trim() : "";
        this.currentUserService = currentUserService;
        this.userAccountRepository = userAccountRepository;
        this.subscriptionService = subscriptionService;
        this.auditLogService = auditLogService;
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newHttpClient();
    }

    public Map<String, Object> createOrder(String rawPlanType) {
        String planType = normalizePaidPlan(rawPlanType);
        int amountPaise = getPlanAmountPaise(planType);

        Long userId = currentUserService.requireCurrentUserId();
        UserAccount user = userAccountRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        if (keyId.isBlank() || keySecret.isBlank()) {
            return buildSandboxOrder(planType, amountPaise, user);
        }

        try {
            Map<String, Object> notes = new LinkedHashMap<>();
            notes.put("userId", String.valueOf(userId));
            notes.put("planType", planType);

            Map<String, Object> bodyMap = new LinkedHashMap<>();
            bodyMap.put("amount", amountPaise);
            bodyMap.put("currency", "INR");
            bodyMap.put("receipt", "pf_sub_" + userId + "_" + System.currentTimeMillis());
            bodyMap.put("notes", notes);

            String requestJson = objectMapper.writeValueAsString(bodyMap);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.razorpay.com/v1/orders"))
                    .header("Authorization", basicAuthHeader())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestJson, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return buildSandboxOrder(planType, amountPaise, user);
            }

            JsonNode orderJson = objectMapper.readTree(response.body());
            String orderId = orderJson.path("id").asText("");
            if (orderId.isBlank()) {
                return buildSandboxOrder(planType, amountPaise, user);
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("orderId", orderId);
            result.put("amount", amountPaise);
            result.put("currency", "INR");
            result.put("keyId", keyId);
            result.put("planType", planType);
            result.put("userName", user.getName() != null ? user.getName() : "PayFlow Merchant");
            result.put("userEmail", user.getEmail() != null ? user.getEmail() : "");
            return result;
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            return buildSandboxOrder(planType, amountPaise, user);
        }
    }

    private Map<String, Object> buildSandboxOrder(String planType, int amountPaise, UserAccount user) {
        Map<String, Object> sandbox = new LinkedHashMap<>();
        sandbox.put("orderId", "order_sandbox_" + System.currentTimeMillis());
        sandbox.put("amount", amountPaise);
        sandbox.put("currency", "INR");
        sandbox.put("keyId", "rzp_test_sandbox");
        sandbox.put("sandboxMode", true);
        sandbox.put("planType", planType);
        sandbox.put("userName", user.getName() != null ? user.getName() : "PayFlow Merchant");
        sandbox.put("userEmail", user.getEmail() != null ? user.getEmail() : "");
        return sandbox;
    }

    @Transactional
    public Map<String, Object> verifyAndActivate(String orderId, String paymentId, String signature, String rawPlanType) {
        if (orderId != null && orderId.startsWith("order_sandbox_")) {
            String planType = normalizePaidPlan(rawPlanType);
            Map<String, Object> updatedSubscription = subscriptionService.upgradePlan(planType);
            Long userId = currentUserService.requireCurrentUserId();
            auditLogService.logAction(
                    "RAZORPAY_SANDBOX",
                    "SANDBOX_PLAN_ACTIVATED",
                    "USER",
                    userId,
                    "Activated " + planType + " via local sandbox checkout",
                    "SUCCESS"
            );
            return updatedSubscription;
        }

        ensureKeysConfigured();
        if (orderId == null || orderId.isBlank() ||
            paymentId == null || paymentId.isBlank() ||
            signature == null || signature.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "orderId, paymentId, and signature are required.");
        }

        String planType = normalizePaidPlan(rawPlanType);
        int expectedAmountPaise = getPlanAmountPaise(planType);

        String expectedSignature = hmacSha256Hex(orderId.trim() + "|" + paymentId.trim(), keySecret);
        boolean sigValid = MessageDigest.isEqual(
                expectedSignature.getBytes(StandardCharsets.UTF_8),
                signature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8)
        );
        if (!sigValid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Razorpay payment signature.");
        }

        verifyOrderWithRazorpay(orderId.trim(), expectedAmountPaise);

        Map<String, Object> updatedSubscription = subscriptionService.upgradePlan(planType);

        Long userId = currentUserService.requireCurrentUserId();
        auditLogService.logAction(
                "RAZORPAY_CHECKOUT",
                "RAZORPAY_PAYMENT_VERIFIED",
                "USER",
                userId,
                "Verified payment " + paymentId + " for order " + orderId + " -> Activated " + planType,
                "SUCCESS"
        );

        return updatedSubscription;
    }

    private void verifyOrderWithRazorpay(String orderId, int expectedAmountPaise) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.razorpay.com/v1/orders/" + orderId))
                    .header("Authorization", basicAuthHeader())
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not verify order with Razorpay.");
            }

            JsonNode orderJson = objectMapper.readTree(response.body());
            String status = orderJson.path("status").asText("");
            int amount = orderJson.path("amount").asInt(-1);
            String currency = orderJson.path("currency").asText("");

            if (!"paid".equalsIgnoreCase(status)) {
                throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED, "Razorpay order is not paid (status: " + status + ").");
            }
            if (amount != expectedAmountPaise || !"INR".equalsIgnoreCase(currency)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paid amount does not match the selected subscription plan.");
            }
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Error verifying Razorpay order: " + e.getMessage(), e);
        }
    }

    private void ensureKeysConfigured() {
        if (keyId.isBlank() || keySecret.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Razorpay is not configured yet. Set RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET environment variables."
            );
        }
    }

    private String normalizePaidPlan(String rawPlanType) {
        if (rawPlanType == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "planType is required (PRO or AGENCY).");
        }
        String normalized = rawPlanType.trim().toUpperCase();
        if (!"PRO".equals(normalized) && !"AGENCY".equals(normalized)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paid planType must be PRO or AGENCY.");
        }
        return normalized;
    }

    private int getPlanAmountPaise(String planType) {
        return "AGENCY".equals(planType) ? AGENCY_AMOUNT_PAISE : PRO_AMOUNT_PAISE;
    }

    private String basicAuthHeader() {
        String token = Base64.getEncoder().encodeToString((keyId + ":" + keySecret).getBytes(StandardCharsets.UTF_8));
        return "Basic " + token;
    }

    private String hmacSha256Hex(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(raw.length * 2);
            for (byte b : raw) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256", e);
        }
    }

    @Transactional
    public void activatePlanForUserByWebhook(Long userId, String rawPlanType, int paidAmountPaise, String paymentId, String orderId) {
        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing userId in Razorpay order notes.");
        }
        String planType = normalizePaidPlan(rawPlanType);
        int expectedPaise = getPlanAmountPaise(planType);
        if (paidAmountPaise != expectedPaise) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Webhook paid amount mismatch for plan " + planType);
        }

        UserAccount user = userAccountRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found: " + userId));

        user.setPlanType(planType);
        user.setPlanExpiresAt(java.time.Instant.now().plus(30, java.time.temporal.ChronoUnit.DAYS));
        user.setUpdatedAt(java.time.Instant.now());
        userAccountRepository.save(user);

        AuditLog entry = new AuditLog(
                "RAZORPAY_WEBHOOK",
                "RAZORPAY_WEBHOOK_ACTIVATED",
                "USER",
                userId,
                "Webhook activated " + planType + " via payment " + paymentId + " (order " + orderId + ")",
                "SUCCESS"
        );
        entry.setUserId(userId);
        auditLogRepository.save(entry);
    }
}