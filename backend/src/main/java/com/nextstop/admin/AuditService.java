package com.nextstop.admin;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
public class AuditService {
    private final AuditLogRepository auditLogs;

    public AuditService(AuditLogRepository auditLogs) {
        this.auditLogs = auditLogs;
    }

    public void record(
            Authentication authentication,
            String action,
            String targetType,
            String targetId
    ) {
        String actor = authentication == null ? "system" : authentication.getName();
        auditLogs.save(new AuditLog(actor, action, targetType, targetId, null));
    }
}
