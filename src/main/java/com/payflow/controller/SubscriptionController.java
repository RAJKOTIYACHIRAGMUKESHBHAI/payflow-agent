package com.payflow.controller;

import com.payflow.service.RazorpaySubscriptionService;
import com.payflow.service.SubscriptionService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/subscription")
public class SubscriptionController {

    private final SubscriptionService subscriptionService;
    private final RazorpaySubscriptionService razorpaySubscriptionService;

    public SubscriptionController(SubscriptionService subscriptionService,
                                  RazorpaySubscriptionService razorpaySubscriptionService) {
        this.subscriptionService = subscriptionService;
        this.razorpaySubscriptionService = razorpaySubscriptionService;
    }

    @GetMapping
    public Map<String, Object> getSubscription() {
        return subscriptionService.getCurrentSubscription();
    }

    @PostMapping("/upgrade")
    public Map<String, Object> upgrade(@RequestBody Map<String, String> requestBody) {
        String plan = requestBody != null ? requestBody.get("planType") : null;
        if (plan == null || !"FREE".equalsIgnoreCase(plan.trim())) {
            throw new ResponseStatusException(
                    HttpStatus.PAYMENT_REQUIRED,
                    "Upgrading to PRO or AGENCY requires completed Razorpay checkout."
            );
        }
        return subscriptionService.upgradePlan("FREE");
    }

    @PostMapping("/razorpay/order")
    public Map<String, Object> createRazorpayOrder(@RequestBody Map<String, String> requestBody) {
        String plan = requestBody != null ? requestBody.get("planType") : null;
        return razorpaySubscriptionService.createOrder(plan);
    }

    @PostMapping("/razorpay/verify")
    public Map<String, Object> verifyRazorpayPayment(@RequestBody Map<String, String> requestBody) {
        if (requestBody == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Verification payload is required.");
        }
        return razorpaySubscriptionService.verifyAndActivate(
                requestBody.get("razorpayOrderId"),
                requestBody.get("razorpayPaymentId"),
                requestBody.get("razorpaySignature"),
                requestBody.get("planType")
        );
    }
}