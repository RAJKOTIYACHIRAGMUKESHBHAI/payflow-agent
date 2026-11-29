package com.payflow.repository;

import com.payflow.entity.MerchantSettings;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface MerchantSettingsRepository extends JpaRepository<MerchantSettings, Long> {
    Optional<MerchantSettings> findByUserId(Long userId);
}
