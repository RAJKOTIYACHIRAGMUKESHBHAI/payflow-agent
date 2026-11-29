package com.payflow.repository;

import com.payflow.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByInvoiceIdAndUserId(Long invoiceId, Long userId);

    Optional<Payment> findByPaypalOrderId(String paypalOrderId);
    Optional<Payment> findByIdAndUserId(Long id, Long userId);

    List<Payment> findByStatusAndUserId(String status, Long userId);
    List<Payment> findAllByUserId(Long userId);
}