package com.payflow.repository;

import com.payflow.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    List<AuditLog> findByUserIdAndTargetTypeAndTargetId(Long userId, String targetType, Long targetId);

    List<AuditLog> findByUserIdAndAction(Long userId, String action);

    List<AuditLog> findByUserIdOrderByTimestampDesc(Long userId);
}
