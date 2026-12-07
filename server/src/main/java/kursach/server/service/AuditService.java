package kursach.server.service;

import kursach.server.domain.AuditLog;
import kursach.server.domain.UserAccount;
import kursach.server.repository.AuditLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class AuditService {
    private static final Logger log = LoggerFactory.getLogger(AuditService.class);
    private final AuditLogRepository auditLogRepository;
    private final CurrentUserService currentUserService;

    public AuditService(AuditLogRepository auditLogRepository, CurrentUserService currentUserService) {
        this.auditLogRepository = auditLogRepository;
        this.currentUserService = currentUserService;
    }

    public void record(String action, String entityType, String entityId, String details) {
        UUID userId = currentUserService.optional().map(UserAccount::getId).orElse(null);
        record(userId, action, entityType, entityId, details);
    }

    public void record(UUID userId, String action, String entityType, String entityId, String details) {
        try {
            AuditLog entry = new AuditLog();
            entry.setUserId(userId);
            entry.setAction(action);
            entry.setEntityType(entityType);
            entry.setEntityId(entityId);
            entry.setDetails(Support.limit(details, 2000));
            auditLogRepository.save(entry);
        } catch (RuntimeException exception) {
            log.error("Не удалось записать действие {} в журнал", action, exception);
        }
    }
}
