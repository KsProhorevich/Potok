package kursach.server.bootstrap;

import kursach.server.domain.ProcessMetric;
import kursach.server.dto.Dtos;
import kursach.server.repository.DataSourceRepository;
import kursach.server.repository.ProcessMetricRepository;
import kursach.server.service.EventIngestionService;
import kursach.server.service.SettingsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class EventGenerator {
    private static final Logger log = LoggerFactory.getLogger(EventGenerator.class);
    private final SettingsService settings;
    private final ProcessMetricRepository metrics;
    private final DataSourceRepository sources;
    private final EventIngestionService ingestionService;
    private final Random random = new Random();
    private final AtomicLong sequence = new AtomicLong();
    private int gradualStep;
    private String previousScenario = "NORMAL";

    public EventGenerator(SettingsService settings, ProcessMetricRepository metrics, DataSourceRepository sources,
                          EventIngestionService ingestionService) {
        this.settings = settings;
        this.metrics = metrics;
        this.sources = sources;
        this.ingestionService = ingestionService;
    }

    @Scheduled(initialDelayString = "15000", fixedDelayString = "${app.generator.interval-ms:5000}")
    public void tick() {
        if (!settings.isTrue("generator.enabled") || sources.findByCode("demo-generator").isEmpty()) {
            return;
        }
        String scenario = settings.get("generator.scenario", "NORMAL");
        String intensity = settings.get("generator.intensity", "MEDIUM");
        if (!scenario.equals(previousScenario)) {
            gradualStep = 0;
            previousScenario = scenario;
        }
        if ("GRADUAL_DELAY".equals(scenario)) {
            gradualStep++;
        }
        int repeats = "HIGH".equals(intensity) ? 2 : 1;
        List<ProcessMetric> selected = metrics.findAllWithProcess().stream()
                .filter(metric -> !"LOW".equals(intensity) || "order_processing_time".equals(metric.getCode()))
                .toList();
        List<Dtos.EventIngestRequest> batch = new ArrayList<>();
        Instant now = Instant.now();
        for (ProcessMetric metric : selected) {
            for (int copy = 0; copy < repeats; copy++) {
                long number = sequence.incrementAndGet();
                batch.add(new Dtos.EventIngestRequest(
                        "gen-" + metric.getCode() + "-" + now.toEpochMilli() + "-" + number,
                        metric.getProcess().getCode(),
                        metric.getCode(),
                        "demo-generator",
                        now.minusSeconds(copy),
                        scenario,
                        value(metric.getCode(), scenario, gradualStep),
                        metric.getUnit(),
                        Map.of("scenario", scenario, "generator", true)
                ));
            }
        }
        if (batch.isEmpty()) {
            return;
        }
        ingestionService.ingestBatch(batch);
        log.info("Генератор сохранил {} событий, сценарий {}", batch.size(), scenario);
    }

    private BigDecimal value(String code, String scenario, int step) {
        double raw = switch (code) {
            case "order_processing_time" -> switch (scenario) {
                case "SPIKE_LATENCY" -> 160 + random.nextDouble() * 25;
                case "GRADUAL_DELAY" -> 40 + step * 7.0;
                default -> clamp(40 + random.nextGaussian() * 3, 10, 75);
            };
            case "orders_per_minute" -> "PERF_DROP".equals(scenario) ? 0.8 : clamp(14 + random.nextGaussian(), 6, 28);
            case "error_count" -> switch (scenario) {
                case "ERROR_BURST", "THRESHOLD_BREACH" -> 10 + random.nextInt(8);
                default -> random.nextDouble() < 0.1 ? 1 : 0;
            };
            case "failed_ratio" -> switch (scenario) {
                case "ERROR_BURST" -> 0.24;
                case "THRESHOLD_BREACH" -> 0.42;
                default -> clamp(0.02 + Math.abs(random.nextGaussian()) * 0.004, 0, 0.06);
            };
            case "delayed_orders" -> switch (scenario) {
                case "SPIKE_LATENCY", "GRADUAL_DELAY" -> 12 + Math.min(step, 20);
                default -> random.nextDouble() < 0.3 ? 2 : 1;
            };
            case "processing_load" -> switch (scenario) {
                case "SPIKE_LATENCY" -> 0.97;
                case "PERF_DROP" -> 0.12;
                default -> clamp(0.55 + random.nextGaussian() * 0.04, 0.25, 0.85);
            };
            case "picking_time" -> clamp(80 + random.nextGaussian() * 5, 35, 140);
            case "stock_discrepancy" -> random.nextDouble() < 0.2 ? 1 : 0;
            default -> 1;
        };
        return BigDecimal.valueOf(Math.max(0, raw)).setScale(6, RoundingMode.HALF_UP);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
