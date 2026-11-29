package com.payflow.repository;
import com.payflow.entity.EmailVerificationOtp;
import com.payflow.entity.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface EmailVerificationOtpRepository extends JpaRepository<EmailVerificationOtp, Long> {
    Optional<EmailVerificationOtp> findTopByUserAndUsedFalseOrderByCreatedAtDesc(UserAccount user);
}
