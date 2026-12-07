package kursach.server.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public final class Support {
    public static final Set<String> ALGORITHMS = Set.of(
            "AUTO", "ROLLING_ZSCORE", "MEDIAN_MAD", "CHANGE_POINT", "ISOLATION_FOREST");
    public static final Set<String> INTENSITIES = Set.of("LOW", "MEDIUM", "HIGH");
    public static final Set<String> SCENARIOS = Set.of(
            "NORMAL", "SPIKE_LATENCY", "ERROR_BURST", "PERF_DROP", "GRADUAL_DELAY", "THRESHOLD_BREACH");

    private Support() {
    }

    public record TimeWindow(Instant from, Instant to) {
        public static TimeWindow resolve(Instant from, Instant to) {
            Instant end = to == null ? Instant.now() : to;
            Instant start = from == null ? end.minus(Duration.ofHours(24)) : from;
            if (!start.isBefore(end)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Начало периода должно быть раньше конца");
            }
            if (Duration.between(start, end).toDays() > 31) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Период не может превышать 31 день");
            }
            return new TimeWindow(start, end);
        }
    }

    public static Pageable page(Integer page, Integer size, String sort, String direction, Set<String> allowed, String fallback) {
        int pageNumber = page == null ? 0 : Math.max(page, 0);
        int pageSize = size == null ? 20 : Math.min(Math.max(size, 1), 100);
        String property = sort != null && allowed.contains(sort) ? sort : fallback;
        Sort.Direction dir = "asc".equalsIgnoreCase(direction) ? Sort.Direction.ASC : Sort.Direction.DESC;
        return PageRequest.of(pageNumber, pageSize, Sort.by(dir, property));
    }

    public static UUID uuid(String raw, String title) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Некорректный идентификатор: " + title);
        }
    }

    public static int step(Integer seconds) {
        int value = seconds == null ? 60 : seconds;
        if (value != 60 && value != 300 && value != 900 && value != 3600) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Шаг агрегации должен быть 60, 300, 900 или 3600 секунд");
        }
        return value;
    }

    public static void checkAnalysis(String algorithm, BigDecimal sensitivity, Integer windowSize,
                                     Integer minObservations, BigDecimal warning, BigDecimal critical) {
        if (algorithm == null || !ALGORITHMS.contains(algorithm)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Неизвестный алгоритм анализа");
        }
        if (sensitivity == null || sensitivity.compareTo(new BigDecimal("0.5")) < 0
                || sensitivity.compareTo(new BigDecimal("20")) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Чувствительность должна быть от 0.5 до 20");
        }
        if (windowSize == null || windowSize < 2 || windowSize > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Размер окна должен быть от 2 до 500");
        }
        if (minObservations == null || minObservations < 1 || minObservations > windowSize) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Минимум наблюдений должен быть от 1 до размера окна");
        }
        if (warning == null || warning.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Порог предупреждения должен быть больше нуля");
        }
        if (critical == null || critical.compareTo(warning) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Критический порог не может быть ниже порога предупреждения");
        }
    }

    public static void checkRange(BigDecimal min, BigDecimal max) {
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Нижняя граница диапазона больше верхней");
        }
    }

    public static String limit(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}
