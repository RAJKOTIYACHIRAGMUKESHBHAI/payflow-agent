package com.payflow.repository;
import com.payflow.entity.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.List;
public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
    Optional<UserAccount> findByEmail(String email);
    Optional<UserAccount> findByGoogleSubject(String googleSubject);
    boolean existsByEmail(String email);

    List<UserAccount> findAllByWorkspaceOwnerId(Long workspaceOwnerId);
    long countByWorkspaceOwnerId(Long workspaceOwnerId);
}
