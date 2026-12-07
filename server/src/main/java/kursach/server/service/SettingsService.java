package kursach.server.service;

import kursach.server.domain.AppSetting;
import kursach.server.domain.ProcessMetric;
import kursach.server.dto.Dtos;
import kursach.server.repository.AppSettingRepository;
import kursach.server.repository.ProcessMetricRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;

@Service
public class SettingsService {
    private final AppSettingRepository settings;
    private final ProcessMetricRepository metrics;
    private final AuditService auditService;

    public SettingsService(AppSettingRepository settings, ProcessMetricRepository metrics, AuditService auditService) {
        this.settings = settings;
        this.metrics = metrics;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public String get(String key, String fallback) {
        return settings.findById(key).map(AppSetting::getSettingValue).orElse(fallback);
    }

    @Transactional(readOnly = true)
    public boolean isTrue(String key) {
        return "true".equalsIgnoreCase(get(key, "false"));
    }

    @Transactional(readOnly = true)
    public int getInt(String key, int fallback) {
        try {
            return Integer.parseInt(get(key, Integer.toString(fallback)));
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    @Transactional
    public void put(String key, String value) {
        AppSetting setting = settings.findById(key).orElseGet(AppSetting::new);
        setting.setSettingKey(key);
        setting.setSettingValue(value);
        setting.setUpdatedAt(Instant.now());
        settings.save(setting);
    }

    @Transactional(readOnly = true)
    public Dtos.SettingsResponse current() {
        return new Dtos.SettingsResponse(
                get("analysis.algorithm", "AUTO"),
                new BigDecimal(get("analysis.sensitivity", "3.0")),
                Integer.valueOf(get("analysis.windowSize", "20")),
                Integer.valueOf(get("analysis.minObservations", "12")),
                new BigDecimal(get("analysis.warningThreshold", "3.0")),
                new BigDecimal(get("analysis.criticalThreshold", "5.0")),
                isTrue("generator.enabled"),
                get("generator.intensity", "MEDIUM"),
                get("generator.scenario", "NORMAL")
        );
    }

    @Transactional
    public Dtos.SettingsResponse updateAnalysis(Dtos.AnalysisSettingsRequest request) {
        Support.checkAnalysis(request.algorithm(), request.sensitivity(), request.windowSize(),
                request.minObservations(), request.warningThreshold(), request.criticalThreshold());
        put("analysis.algorithm", request.algorithm());
        put("analysis.sensitivity", request.sensitivity().toPlainString());
        put("analysis.windowSize", request.windowSize().toString());
        put("analysis.minObservations", request.minObservations().toString());
        put("analysis.warningThreshold", request.warningThreshold().toPlainString());
        put("analysis.criticalThreshold", request.criticalThreshold().toPlainString());
        if (request.applyToAllMetrics()) {
            for (ProcessMetric metric : metrics.findAll()) {
                metric.setAlgorithm(request.algorithm());
                metric.setSensitivity(request.sensitivity());
                metric.setWindowSize(request.windowSize());
                metric.setMinObservations(request.minObservations());
                metric.setWarningThreshold(request.warningThreshold());
                metric.setCriticalThreshold(request.criticalThreshold());
            }
        }
        auditService.record("ANALYSIS_SETTINGS_UPDATED", "SETTINGS", "analysis",
                "Алгоритм " + request.algorithm() + ", чувствительность " + request.sensitivity());
        return current();
    }

    @Transactional
    public Dtos.SettingsResponse updateGenerator(Dtos.GeneratorSettingsRequest request) {
        if (!Support.INTENSITIES.contains(request.intensity())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Интенсивность: LOW, MEDIUM или HIGH");
        }
        if (!Support.SCENARIOS.contains(request.scenario())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Неизвестный демонстрационный сценарий");
        }
        put("generator.enabled", Boolean.toString(request.enabled()));
        put("generator.intensity", request.intensity());
        put("generator.scenario", request.scenario());
        auditService.record("GENERATOR_UPDATED", "SETTINGS", "generator",
                "Включён: " + request.enabled() + ", сценарий: " + request.scenario() + ", интенсивность: " + request.intensity());
        return current();
    }
}
