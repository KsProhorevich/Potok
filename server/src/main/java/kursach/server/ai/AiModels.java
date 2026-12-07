package kursach.server.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class AiModels {
    private AiModels() {
    }

    public record Point(String id, Instant timestamp, BigDecimal value) {
    }

    public record Request(
            String metricCode,
            String algorithm,
            BigDecimal sensitivity,
            int windowSize,
            int minObservations,
            BigDecimal warningThreshold,
            BigDecimal criticalThreshold,
            BigDecimal expectedMin,
            BigDecimal expectedMax,
            BigDecimal targetValue,
            List<Point> points
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Observation(
            String id,
            Instant timestamp,
            BigDecimal actualValue,
            BigDecimal expectedValue,
            BigDecimal deviationScore,
            String severity,
            boolean anomaly,
            String algorithm,
            String algorithmVersion,
            String explanation,
            String recommendation
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Response(
            String algorithm,
            String algorithmVersion,
            Map<String, Object> parameters,
            boolean insufficientData,
            String summary,
            List<String> recommendations,
            List<Observation> observations
    ) {
    }
}
