package kursach.server.web;

import kursach.server.domain.AuditLog;
import kursach.server.dto.Dtos;
import kursach.server.repository.AuditLogRepository;
import kursach.server.service.Support;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final AuditLogRepository auditLogRepository;

    public AdminController(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @GetMapping("/audit")
    public Page<Dtos.AuditResponse> audit(@RequestParam(required = false) Integer page,
                                          @RequestParam(required = false) Integer size) {
        return auditLogRepository.findAllByOrderByCreatedAtDesc(Support.page(page, size, "createdAt", "desc", Set.of("createdAt"), "createdAt"))
                .map(this::toResponse);
    }

    private Dtos.AuditResponse toResponse(AuditLog entry) {
        return new Dtos.AuditResponse(entry.getId(), entry.getUserId(), entry.getAction(), entry.getEntityType(),
                entry.getEntityId(), entry.getDetails(), entry.getCreatedAt());
    }
}
