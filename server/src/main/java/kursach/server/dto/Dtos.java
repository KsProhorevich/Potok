package kursach.server.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class Dtos {
    private Dtos() {
    }

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8, max = 72) String password
    ) {
    }

    public record RegisterRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName
    ) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record AuthResponse(String accessToken, String refreshToken, UserResponse user) {
    }

    public record UserResponse(
            UUID id,
            String email,
            String firstName,
            String lastName,
            String role,
            boolean enabled,
            Instant createdAt
    ) {
    }

    public record RoleChangeRequest(@NotBlank String role) {
    }

    public record ProcessRequest(
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 2000) String description,
            String status
    ) {
    }

    public record ProcessResponse(
            UUID id,
            String code,
            String name,
            String description,
            String status,
            long eventCount,
            long anomalyCount,
            int metricCount,
            Instant createdAt
    ) {
    }

    public record MetricRequest(
            @NotNull UUID processId,
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 2000) String description,
            @NotBlank @Size(max = 32) String unit,
            @NotBlank String valueKind,
            @NotBlank String aggregation,
            BigDecimal expectedMin,
            BigDecimal expectedMax,
            BigDecimal targetValue
    ) {
    }

    public record MetricUpdateRequest(
            @Size(max = 200) String name,
            @Size(max = 2000) String description,
            @Size(max = 32) String unit,
            BigDecimal expectedMin,
            BigDecimal expectedMax,
            BigDecimal targetValue,
            String algorithm,
            BigDecimal sensitivity,
            Integer windowSize,
            Integer minObservations,
            BigDecimal warningThreshold,
            BigDecimal criticalThreshold
    ) {
    }

    public record MetricResponse(
            UUID id,
            UUID processId,
            String processCode,
            String processName,
            String code,
            String name,
            String description,
            String unit,
            String valueKind,
            String aggregation,
            BigDecimal expectedMin,
            BigDecimal expectedMax,
            BigDecimal targetValue,
            String algorithm,
            BigDecimal sensitivity,
            Integer windowSize,
            Integer minObservations,
            BigDecimal warningThreshold,
            BigDecimal criticalThreshold,
            long eventCount,
            long anomalyCount
    ) {
    }

    public record SourceRequest(
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 200) String name,
            @NotBlank String sourceType,
            @Size(max = 2000) String description
    ) {
    }

    public record SourceResponse(
            UUID id,
            String code,
            String name,
            String sourceType,
            String status,
            String description,
            Instant lastEventAt,
            long eventCount,
            String ingestHint
    ) {
    }

    public record EventIngestRequest(
            @NotBlank @Size(max = 128) String externalId,
            @NotBlank @Size(max = 64) String processCode,
            @NotBlank @Size(max = 64) String metricCode,
            @NotBlank @Size(max = 64) String sourceCode,
            @NotNull Instant eventTime,
            @NotBlank @Size(max = 64) String eventType,
            @NotNull @DecimalMin(value = "0.0", inclusive = true) BigDecimal value,
            @Size(max = 32) String unit,
            Map<String, Object> attributes
    ) {
    }

    public record EventBatchRequest(@NotEmpty @Size(max = 500) List<@Valid EventIngestRequest> events) {
    }

    public record IngestResponse(UUID id, String externalId, String status, UUID metricId) {
    }

    public record EventResponse(
            UUID id,
            String externalId,
            Instant eventTime,
            UUID processId,
            String processName,
            UUID metricId,
            String metricName,
            String unit,
            BigDecimal value,
            UUID sourceId,
            String sourceName,
            String eventType,
            String processingStatus,
            boolean anomalous
    ) {
    }

    public record SeriesPoint(Instant timestamp, BigDecimal value, long samples) {
    }

    public record AnomalyMarker(UUID id, Instant detectedAt, BigDecimal actualValue, String severity, String algorithm) {
    }

    public record NamedCount(String name, long count) {
    }

    public record DashboardResponse(
            long eventCount,
            long anomalyCount,
            long criticalCount,
            double anomalyShare,
            BigDecimal avgOrderProcessingTime,
            BigDecimal errorCount,
            String aiStatus,
            Instant lastEventTime,
            boolean generatorEnabled,
            List<MetricSeries> series,
            List<AnomalyResponse> recentAnomalies,
            List<NamedCount> severityDistribution,
            List<SeriesPoint> anomalyTimeline
    ) {
    }

    public record MetricSeries(UUID metricId, String code, String name, String unit, List<SeriesPoint> points) {
    }

    public record MetricDetailResponse(
            MetricResponse metric,
            List<SeriesPoint> points,
            List<AnomalyMarker> anomalies,
            BigDecimal average,
            BigDecimal minimum,
            BigDecimal maximum,
            long eventCount,
            long anomalyCount
    ) {
    }

    public record AnomalyResponse(
            UUID id,
            Instant detectedAt,
            UUID processId,
            String processName,
            UUID metricId,
            String metricName,
            String unit,
            BigDecimal actualValue,
            BigDecimal expectedValue,
            BigDecimal deviationScore,
            String severity,
            String algorithm,
            String algorithmVersion,
            String status,
            String explanation,
            String recommendation
    ) {
    }

    public record StatusHistoryResponse(
            String oldStatus,
            String newStatus,
            String note,
            Instant changedAt
    ) {
    }

    public record AnomalyDetailResponse(AnomalyResponse anomaly, List<StatusHistoryResponse> history) {
    }

    public record StatusChangeRequest(@NotBlank String status, @Size(max = 500) String note) {
    }

    public record AnalysisSettingsRequest(
            @NotBlank String algorithm,
            @NotNull BigDecimal sensitivity,
            @NotNull Integer windowSize,
            @NotNull Integer minObservations,
            @NotNull BigDecimal warningThreshold,
            @NotNull BigDecimal criticalThreshold,
            boolean applyToAllMetrics
    ) {
    }

    public record GeneratorSettingsRequest(
            boolean enabled,
            @NotBlank String intensity,
            @NotBlank String scenario
    ) {
    }

    public record SettingsResponse(
            String algorithm,
            BigDecimal sensitivity,
            Integer windowSize,
            Integer minObservations,
            BigDecimal warningThreshold,
            BigDecimal criticalThreshold,
            boolean generatorEnabled,
            String generatorIntensity,
            String generatorScenario
    ) {
    }

    public record JobResponse(UUID id, UUID metricId, String status, String triggerType, String summary, String error, Instant createdAt, Instant finishedAt) {
    }

    public record AuditResponse(UUID id, UUID userId, String action, String entityType, String entityId, String details, Instant createdAt) {
    }

    public record HealthResponse(String status, String database, String analysis, String generator, Instant time) {
    }
}
