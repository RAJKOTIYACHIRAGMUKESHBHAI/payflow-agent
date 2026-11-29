package com.payflow.repository;
import com.payflow.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import com.payflow.entity.UserAccount;
import java.util.Optional;
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {
    Optional<PasswordResetToken> findByTokenHashAndUsedFalse(String tokenHash);
    Optional<PasswordResetToken> findTopByUserAndUsedFalseOrderByCreatedAtDesc(UserAccount user);
}
