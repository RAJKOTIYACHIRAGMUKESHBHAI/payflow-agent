package com.payflow.service.impl;

import com.payflow.dto.request.MerchantSettingsRequest;
import com.payflow.dto.response.MerchantSettingsResponse;
import com.payflow.entity.MerchantSettings;
import com.payflow.repository.MerchantSettingsRepository;
import com.payflow.service.CurrentUserService;
import com.payflow.service.MerchantSettingsService;
import org.springframework.stereotype.Service;

@Service
public class MerchantSettingsServiceImpl implements MerchantSettingsService {

    private final MerchantSettingsRepository repository;
    private final CurrentUserService currentUserService;

    public MerchantSettingsServiceImpl(MerchantSettingsRepository repository, CurrentUserService currentUserService) {
        this.repository = repository;
        this.currentUserService = currentUserService;
    }

    @Override
    public MerchantSettingsResponse getSettings() {
        Long userId = currentUserService.requireCurrentUserId();
        MerchantSettings settings = repository.findByUserId(userId).orElseGet(() -> createDefaultSettings(userId));
        return mapToResponse(settings);
    }

    @Override
    public MerchantSettingsResponse updateSettings(MerchantSettingsRequest request) {
        Long userId = currentUserService.requireCurrentUserId();
        MerchantSettings settings = repository.findByUserId(userId).orElseGet(() -> {
            MerchantSettings fresh = new MerchantSettings();
            fresh.setUserId(userId);
            return fresh;
        });
        settings.setBusinessName(request.getBusinessName());
        settings.setEmail(request.getEmail());
        settings.setDefaultCurrency(request.getDefaultCurrency().toUpperCase());
        settings.setTimezone(request.getTimezone());
        settings.setMaxReminders(request.getMaxReminders());
        settings.setCooldownDays(request.getCooldownDays());
        settings.setGstin(request.getGstin());
        settings.setBusinessAddress(request.getBusinessAddress());
        settings.setPaymentNotes(request.getPaymentNotes());
        settings.setUserId(userId);

        MerchantSettings saved = repository.save(settings);
        return mapToResponse(saved);
    }

    private MerchantSettings createDefaultSettings(Long userId) {
        MerchantSettings defaults = new MerchantSettings(
                null,
                "PayFlow Merchant Co.",
                "merchant@payflow.com",
                "USD",
                "UTC",
                3,
                3
        );
        defaults.setUserId(userId);
        return repository.save(defaults);
    }

    private MerchantSettingsResponse mapToResponse(MerchantSettings settings) {
        MerchantSettingsResponse resp = new MerchantSettingsResponse(
                settings.getId(),
                settings.getBusinessName(),
                settings.getEmail(),
                settings.getDefaultCurrency(),
                settings.getTimezone(),
                settings.getMaxReminders(),
                settings.getCooldownDays()
        );
        resp.setGstin(settings.getGstin());
        resp.setBusinessAddress(settings.getBusinessAddress());
        resp.setPaymentNotes(settings.getPaymentNotes());
        return resp;
    }
}