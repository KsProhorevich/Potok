package kursach.server.bootstrap;

import kursach.server.domain.Codes;
import kursach.server.repository.StreamEventRepository;
import kursach.server.service.AnalysisOrchestrator;
import kursach.server.service.SettingsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Component
@Profile("!test")
public class MaintenanceJobs {
    private static final Logger log = LoggerFactory.getLogger(MaintenanceJobs.class);
    private final StreamEventRepository events;
    private final AnalysisOrchestrator orchestrator;
    private final SettingsService settings;

    public MaintenanceJobs(StreamEventRepository events, AnalysisOrchestrator orchestrator, SettingsService settings) {
        this.events = events;
        this.orchestrator = orchestrator;
        this.settings = settings;
    }

    @Scheduled(fixedDelay = 20000, initialDelay = 20000)
    public void retryAnalysis() {
        List<UUID> metricIds = events.findMetricIdsByStatuses(List.of(
                Codes.ProcessingStatus.STORED,
                Codes.ProcessingStatus.ANALYSIS_UNAVAILABLE
        ));
        for (UUID metricId : metricIds) {
            orchestrator.schedule(metricId, "RETRY", null);
        }
    }

    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public void retention() {
        int days = settings.getInt("retention.days", 90);
        if (days < 1) {
            return;
        }
        Instant cutoff = Instant.now().minus(days, ChronoUnit.DAYS);
        int removed = events.deleteOlderThan(cutoff);
        if (removed > 0) {
            log.info("Удалено устаревших событий: {}", removed);
        }
    }
}
