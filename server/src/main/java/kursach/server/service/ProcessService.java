package kursach.server.service;

import kursach.server.domain.BusinessProcess;
import kursach.server.domain.Codes;
import kursach.server.dto.Dtos;
import kursach.server.repository.AnomalyRepository;
import kursach.server.repository.BusinessProcessRepository;
import kursach.server.repository.ProcessMetricRepository;
import kursach.server.repository.StreamEventRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class ProcessService {
    private static final Pattern CODE = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");
    private final BusinessProcessRepository processes;
    private final ProcessMetricRepository metrics;
    private final StreamEventRepository events;
    private final AnomalyRepository anomalies;
    private final AuditService auditService;

    public ProcessService(BusinessProcessRepository processes, ProcessMetricRepository metrics,
                          StreamEventRepository events, AnomalyRepository anomalies, AuditService auditService) {
        this.processes = processes;
        this.metrics = metrics;
        this.events = events;
        this.anomalies = anomalies;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Dtos.ProcessResponse> list() {
        return processes.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public Dtos.ProcessResponse get(UUID id) {
        return toResponse(required(id));
    }

    @Transactional
    public Dtos.ProcessResponse create(Dtos.ProcessRequest request) {
        String code = normalizeCode(request.code());
        if (processes.existsByCode(code)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Процесс с таким кодом уже существует");
        }
        BusinessProcess process = new BusinessProcess();
        process.setCode(code);
        process.setName(request.name().trim());
        process.setDescription(blankToNull(request.description()));
        process.setStatus(status(request.status(), Codes.ProcessStatus.ACTIVE));
        processes.save(process);
        auditService.record("PROCESS_CREATED", "PROCESS", process.getId().toString(), process.getName());
        return toResponse(process);
    }

    @Transactional
    public Dtos.ProcessResponse update(UUID id, Dtos.ProcessRequest request) {
        BusinessProcess process = required(id);
        process.setName(request.name().trim());
        process.setDescription(blankToNull(request.description()));
        if (request.status() != null && !request.status().isBlank()) {
            process.setStatus(status(request.status(), process.getStatus()));
        }
        auditService.record("PROCESS_UPDATED", "PROCESS", process.getId().toString(), process.getName());
        return toResponse(process);
    }

    @Transactional
    public void delete(UUID id) {
        BusinessProcess process = required(id);
        if (events.countByProcess_Id(id) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Нельзя удалить процесс, у которого есть события");
        }
        processes.delete(process);
        auditService.record("PROCESS_DELETED", "PROCESS", id.toString(), process.getCode());
    }

    public BusinessProcess required(UUID id) {
        return processes.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Бизнес-процесс не найден"));
    }

    private Dtos.ProcessResponse toResponse(BusinessProcess process) {
        return new Dtos.ProcessResponse(
                process.getId(),
                process.getCode(),
                process.getName(),
                process.getDescription(),
                process.getStatus().name(),
                events.countByProcess_Id(process.getId()),
                anomalies.countByMetric_Process_Id(process.getId()),
                metrics.findByProcess_IdOrderByNameAsc(process.getId()).size(),
                process.getCreatedAt()
        );
    }

    private static String normalizeCode(String code) {
        String normalized = code == null ? "" : code.trim().toLowerCase();
        if (!CODE.matcher(normalized).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Код процесса: строчные латинские буквы, цифры и дефис");
        }
        return normalized;
    }

    private static Codes.ProcessStatus status(String raw, Codes.ProcessStatus fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Codes.ProcessStatus.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Статус процесса: ACTIVE, PAUSED или ARCHIVED");
        }
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
