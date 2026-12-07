package kursach.server.bootstrap;

import kursach.server.config.AppProperties;
import kursach.server.domain.ProcessMetric;
import kursach.server.dto.Dtos;
import kursach.server.repository.DataSourceRepository;
import kursach.server.repository.ProcessMetricRepository;
import kursach.server.repository.StreamEventRepository;
import kursach.server.service.EventIngestionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

@Component
@Order(30)
public class DemoDataSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private final AppProperties properties;
    private final StreamEventRepository events;
    private final ProcessMetricRepository metrics;
    private final DataSourceRepository sources;
    private final EventIngestionService ingestionService;

    public DemoDataSeeder(AppProperties properties, StreamEventRepository events, ProcessMetricRepository metrics,
                          DataSourceRepository sources, EventIngestionService ingestionService) {
        this.properties = properties;
        this.events = events;
        this.metrics = metrics;
        this.sources = sources;
        this.ingestionService = ingestionService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.getSeed().isEnabled() || events.count() > 0 || sources.findByCode("demo-generator").isEmpty()) {
            return;
        }
        Random random = new Random(42);
        Instant end = Instant.now().truncatedTo(ChronoUnit.MINUTES);
        List<Dtos.EventIngestRequest> batch = new ArrayList<>();
        for (ProcessMetric metric : metrics.findAllWithProcess()) {
            int total = "order-processing".equals(metric.getProcess().getCode()) ? 240 : 120;
            for (int index = 0; index < total; index++) {
                Instant time = end.minus(total - 1L - index, ChronoUnit.MINUTES);
                batch.add(new Dtos.EventIngestRequest(
                        "seed-" + metric.getCode() + "-" + time.getEpochSecond(),
                        metric.getProcess().getCode(),
                        metric.getCode(),
                        "demo-generator",
                        time,
                        "SEED",
                        value(metric.getCode(), index, total, random),
                        metric.getUnit(),
                        Map.of("origin", "seed")
                ));
                if (batch.size() == 400) {
                    ingestionService.ingestBatch(batch);
                    batch.clear();
                }
            }
        }
        if (!batch.isEmpty()) {
            ingestionService.ingestBatch(batch);
        }
        log.info("Загружены демонстрационные события: {}", events.count());
    }

    public static BigDecimal value(String code, int index, int total, Random random) {
        boolean late = index >= total - 40;
        double raw = switch (code) {
            case "order_processing_time" -> index >= 200 && index <= 206 ? 155 + (index - 200) * 4
                    : clamp(40 + random.nextGaussian() * 2.5, 12, 70);
            case "orders_per_minute" -> index >= 220 && index <= 232 ? 1.2 : clamp(14 + random.nextGaussian() * 1.1, 7, 24);
            case "error_count" -> index >= 210 && index <= 218 ? 12 : (random.nextDouble() < 0.12 ? 1 : 0);
            case "failed_ratio" -> index >= 210 && index <= 218 ? 0.28 : clamp(0.018 + Math.abs(random.nextGaussian()) * 0.004, 0, 0.06);
            case "delayed_orders" -> index >= 200 && index <= 206 ? 22 : (random.nextDouble() < 0.25 ? 2 : 1);
            case "processing_load" -> index >= 200 && index <= 206 ? 0.96 : clamp(0.55 + random.nextGaussian() * 0.04, 0.3, 0.8);
            case "picking_time" -> index >= 90 && index <= 94 ? 280 : clamp(80 + random.nextGaussian() * 5, 40, 130);
            case "stock_discrepancy" -> index >= 90 && index <= 94 ? 14 : (random.nextDouble() < 0.15 ? 1 : 0);
            default -> late ? 10 : 1;
        };
        return BigDecimal.valueOf(raw).setScale(6, RoundingMode.HALF_UP);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
