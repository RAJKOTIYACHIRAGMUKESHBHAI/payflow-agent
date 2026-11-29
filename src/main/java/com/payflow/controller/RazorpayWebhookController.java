package com.payflow.controller;

import com.payflow.entity.WebhookEvent;
import com.payflow.repository.WebhookEventRepository;
import com.payflow.service.RazorpaySubscriptionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/webhooks/razorpay")
public class RazorpayWebhookController {

    private static final Logger log = LoggerFactory.getLogger(RazorpayWebhookController.class);

    private final String webhookSecret;
    private final WebhookEventRepository webhookEventRepository;
    private final RazorpaySubscriptionService razorpaySubscriptionService;
    private final ObjectMapper objectMapper;

    public RazorpayWebhookController(@Value("${razorpay.webhook-secret:}") String webhookSecret,
                                     @Value("${razorpay.key-secret:}") String keySecret,
                                     WebhookEventRepository webhookEventRepository,
                                     RazorpaySubscriptionService razorpaySubscriptionService,
                                     ObjectMapper objectMapper) {
        String resolvedSecret = (webhookSecret != null && !webhookSecret.isBlank())
                ? webhookSecret.trim()
                : (keySecret != null ? keySecret.trim() : "");
        this.webhookSecret = resolvedSecret;
        this.webhookEventRepository = webhookEventRepository;
        this.razorpaySubscriptionService = razorpaySubscriptionService;
        this.objectMapper = objectMapper;
    }

    @PostMapping
    public Map<String, Object> handleRazorpayWebhook(
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String headerEventId,
            @RequestBody String rawPayload) {

        if (webhookSecret.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Razorpay webhook secret is not configured.");
        }
        if (signature == null || signature.isBlank() || rawPayload == null || rawPayload.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing X-Razorpay-Signature or payload.");
        }

        String computedSig = hmacSha256Hex(rawPayload, webhookSecret);
        boolean valid = MessageDigest.isEqual(
                computedSig.getBytes(StandardCharsets.UTF_8),
                signature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8)
        );
        if (!valid) {
            log.warn("Rejected Razorpay webhook with invalid signature.");
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Razorpay webhook signature.");
        }

        try {
            JsonNode root = objectMapper.readTree(rawPayload);
            String event = root.path("event").asText("");
            JsonNode paymentEntity = root.path("payload").path("payment").path("entity");
            JsonNode orderEntity = root.path("payload").path("order").path("entity");

            String paymentId = paymentEntity.path("id").asText("");
            String orderId = !paymentEntity.path("order_id").asText("").isBlank()
                    ? paymentEntity.path("order_id").asText("")
                    : orderEntity.path("id").asText("");

            String dedupKey = "rzp_" + (headerEventId != null && !headerEventId.isBlank()
                    ? headerEventId.trim()
                    : event + "_" + (!paymentId.isBlank() ? paymentId : orderId));

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("event", event);
            resp.put("eventId", dedupKey);

            if (webhookEventRepository.existsByEventId(dedupKey)) {
                resp.put("status", "DUPLICATE_SKIPPED");
                return resp;
            }

            if ("payment.captured".equalsIgnoreCase(event) || "order.paid".equalsIgnoreCase(event)) {
                JsonNode notes = paymentEntity.has("notes") && paymentEntity.path("notes").isObject()
                        ? paymentEntity.path("notes")
                        : orderEntity.path("notes");

                String userIdStr = notes.path("userId").asText("");
                String planType = notes.path("planType").asText("");
                int amountPaise = paymentEntity.has("amount")
                        ? paymentEntity.path("amount").asInt(-1)
                        : orderEntity.path("amount").asInt(-1);

                if (!userIdStr.isBlank() && !planType.isBlank()) {
                    Long userId = Long.parseLong(userIdStr.trim());
                    razorpaySubscriptionService.activatePlanForUserByWebhook(
                            userId, planType, amountPaise, paymentId, orderId
                    );
                    resp.put("status", "PLAN_ACTIVATED");
                } else {
                    resp.put("status", "IGNORED_NO_SUBSCRIPTION_NOTES");
                }
            } else {
                resp.put("status", "EVENT_ACKNOWLEDGED");
            }

            webhookEventRepository.save(new WebhookEvent(dedupKey, event.isBlank() ? "UNKNOWN" : event, LocalDateTime.now()));
            return resp;
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to process Razorpay webhook: {}", e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Malformed Razorpay webhook payload.", e);
        }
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
}