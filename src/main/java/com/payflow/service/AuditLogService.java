package com.payflow.service;

import com.payflow.entity.AuditLog;
import com.payflow.repository.AuditLogRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final CurrentUserService currentUserService;

    public AuditLogService(AuditLogRepository auditLogRepository, CurrentUserService currentUserService) {
        this.auditLogRepository = auditLogRepository;
        this.currentUserService = currentUserService;
    }

    public AuditLog logAction(String actor, String action, String targetType, Long targetId, String details, String outcome) {
        AuditLog log = new AuditLog(actor, action, targetType, targetId, details, outcome);
        log.setUserId(currentUserService.getCurrentUserIdOrNull());
        return auditLogRepository.save(log);
    }

    public List<AuditLog> getAllLogs() {
        Long userId = currentUserService.requireCurrentUserId();
        return auditLogRepository.findByUserIdOrderByTimestampDesc(userId);
    }

    public List<AuditLog> getLogsForTarget(String targetType, Long targetId) {
        Long userId = currentUserService.requireCurrentUserId();
        return auditLogRepository.findByUserIdAndTargetTypeAndTargetId(userId, targetType, targetId);
    }
}
