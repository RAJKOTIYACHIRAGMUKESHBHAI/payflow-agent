package com.payflow.repository;

import com.payflow.entity.TeamInvitation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TeamInvitationRepository extends JpaRepository<TeamInvitation, Long> {
    Optional<TeamInvitation> findByToken(String token);
    List<TeamInvitation> findAllByOwnerUserIdAndStatusOrderByCreatedAtDesc(Long ownerUserId, String status);
    Optional<TeamInvitation> findFirstByOwnerUserIdAndInviteeEmailIgnoreCaseAndStatus(Long ownerUserId, String inviteeEmail, String status);
    long countByOwnerUserIdAndStatus(Long ownerUserId, String status);
}