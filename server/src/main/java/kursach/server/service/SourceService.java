package kursach.server.service;

import kursach.server.domain.Codes;
import kursach.server.domain.DataSourceEntity;
import kursach.server.dto.Dtos;
import kursach.server.repository.DataSourceRepository;
import kursach.server.repository.StreamEventRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class SourceService {
    private static final Pattern CODE = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");
    private final DataSourceRepository sources;
    private final StreamEventRepository events;
    private final AuditService auditService;

    public SourceService(DataSourceRepository sources, StreamEventRepository events, AuditService auditService) {
        this.sources = sources;
        this.events = events;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Dtos.SourceResponse> list() {
        return sources.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public Dtos.SourceResponse get(UUID id) {
        return toResponse(required(id));
    }

    @Transactional
    public Dtos.SourceResponse create(Dtos.SourceRequest request) {
        String code = normalize(request.code());
        if (sources.existsByCode(code)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Источник с таким кодом уже существует");
        }
        DataSourceEntity source = new DataSourceEntity();
        source.setCode(code);
        source.setName(request.name().trim());
        source.setSourceType(type(request.sourceType()));
        source.setStatus(Codes.SourceStatus.ACTIVE);
        source.setDescription(request.description() == null ? null : request.description().trim());
        sources.save(source);
        auditService.record("SOURCE_CREATED", "SOURCE", source.getId().toString(), source.getCode());
        return toResponse(source);
    }

    @Transactional
    public Dtos.SourceResponse updateStatus(UUID id, String status) {
        DataSourceEntity source = required(id);
        try {
            source.setStatus(Codes.SourceStatus.valueOf(status.trim().toUpperCase()));
        } catch (Exception exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Статус источника: ACTIVE или DISABLED");
        }
        auditService.record("SOURCE_UPDATED", "SOURCE", source.getId().toString(), source.getStatus().name());
        return toResponse(source);
    }

    public DataSourceEntity required(UUID id) {
        return sources.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Источник данных не найден"));
    }

    public Dtos.EventIngestRequest testEvent(UUID id, String processCode, String metricCode) {
        DataSourceEntity source = required(id);
        if (source.getStatus() == Codes.SourceStatus.DISABLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Источник отключён");
        }
        return new Dtos.EventIngestRequest(
                "manual-" + UUID.randomUUID(),
                processCode,
                metricCode,
                source.getCode(),
                Instant.now(),
                "TEST",
                new BigDecimal("1"),
                null,
                java.util.Map.of("origin", "manual-test")
        );
    }

    private Dtos.SourceResponse toResponse(DataSourceEntity source) {
        var last = events.findFirstBySource_IdOrderByEventTimeDesc(source.getId()).map(event -> event.getEventTime())
                .orElse(source.getLastEventAt());
        String hint = "Отправьте POST /api/events с заголовком Authorization: Bearer <токен> и телом, "
                + "где sourceCode = \"" + source.getCode() + "\". Это локальный API, без внешнего подключения.";
        return new Dtos.SourceResponse(
                source.getId(),
                source.getCode(),
                source.getName(),
                source.getSourceType().name(),
                source.getStatus().name(),
                source.getDescription(),
                last,
                events.countBySource_Id(source.getId()),
                hint
        );
    }

    private static String normalize(String code) {
        String normalized = code == null ? "" : code.trim().toLowerCase();
        if (!CODE.matcher(normalized).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Код источника: строчные латинские буквы, цифры и дефис");
        }
        return normalized;
    }

    private static Codes.SourceType type(String raw) {
        try {
            return Codes.SourceType.valueOf(raw.trim().toUpperCase());
        } catch (Exception exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Тип источника: GENERATOR, API или MANUAL");
        }
    }
}
