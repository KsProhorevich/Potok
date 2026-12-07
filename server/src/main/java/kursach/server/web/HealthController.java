package kursach.server.web;

import kursach.server.ai.AiGateway;
import kursach.server.dto.Dtos;
import kursach.server.service.SettingsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Instant;

@RestController
@RequestMapping("/api/health")
public class HealthController {
    private final DataSource dataSource;
    private final AiGateway aiGateway;
    private final SettingsService settingsService;

    public HealthController(DataSource dataSource, AiGateway aiGateway, SettingsService settingsService) {
        this.dataSource = dataSource;
        this.aiGateway = aiGateway;
        this.settingsService = settingsService;
    }

    @GetMapping
    public Dtos.HealthResponse health() {
        String database = "UP";
        try (Connection connection = dataSource.getConnection()) {
            if (!connection.isValid(2)) {
                database = "DOWN";
            }
        } catch (Exception exception) {
            database = "DOWN";
        }
        String analysis = aiGateway.status();
        String generator = settingsService.isTrue("generator.enabled") ? "ENABLED" : "DISABLED";
        String status = "DOWN".equals(database) ? "DOWN" : ("DOWN".equals(analysis) ? "DEGRADED" : "UP");
        return new Dtos.HealthResponse(status, database, analysis, generator, Instant.now());
    }
}
