package com.payflow.repository;

import com.payflow.entity.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    Optional<Invoice> findByInvoiceNumberAndUserId(String invoiceNumber, Long userId);
    Optional<Invoice> findByPaypalOrderId(String paypalOrderId);
    Optional<Invoice> findByIdAndUserId(Long id, Long userId);

    List<Invoice> findAllByUserId(Long userId);
    List<Invoice> findByClientIdAndUserId(Long clientId, Long userId);
}