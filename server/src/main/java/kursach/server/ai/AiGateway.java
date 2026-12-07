package kursach.server.ai;

import kursach.server.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Фасад интеграции с интеллектуальным микросервисом: единая точка вызова,
 * таймаут, ограниченные повторы и кэш проверки доступности.
 */
@Service
public class AiGateway {
    private static final Logger log = LoggerFactory.getLogger(AiGateway.class);

    private final RestClient client;
    private final AppProperties properties;
    private final AtomicReference<CachedHealth> health = new AtomicReference<>();

    public AiGateway(RestClient aiRestClient, AppProperties properties) {
        this.client = aiRestClient;
        this.properties = properties;
    }

    public AiModels.Response analyze(AiModels.Request request) {
        int attempts = Math.max(1, properties.getAi().getMaxRetries() + 1);
        RuntimeException last = null;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                AiModels.Response response = client.post()
                        .uri("/internal/analyze")
                        .body(request)
                        .retrieve()
                        .onStatus(status -> status.is4xxClientError() && status.value() != 429, (req, res) -> {
                            throw new AiExceptions.AiRejectedException(
                                    "Интеллектуальный сервис отклонил запрос: " + res.getStatusCode().value());
                        })
                        .body(AiModels.Response.class);
                if (response == null) {
                    throw new AiExceptions.AiUnavailableException("Интеллектуальный сервис вернул пустой ответ");
                }
                return response;
            } catch (AiExceptions.AiRejectedException rejected) {
                throw rejected;
            } catch (RestClientResponseException | ResourceAccessException exception) {
                last = exception;
                log.warn("Попытка {} из {} обратиться к интеллектуальному сервису не удалась: {}",
                        attempt, attempts, exception.getClass().getSimpleName());
                if (attempt == attempts) {
                    break;
                }
                try {
                    Thread.sleep(200L * attempt);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        log.warn("Интеллектуальный сервис недоступен после повторов: {}", last == null ? "" : last.toString());
        throw new AiExceptions.AiUnavailableException("Интеллектуальный сервис временно недоступен. События сохранены.");
    }

    public String status() {
        CachedHealth cached = health.get();
        Instant now = Instant.now();
        if (cached != null && cached.until().isAfter(now)) {
            return cached.value();
        }
        String value = "DOWN";
        try {
            client.get().uri("/health").retrieve().toBodilessEntity();
            value = "UP";
        } catch (Exception exception) {
            value = "DOWN";
        }
        health.set(new CachedHealth(value, now.plusSeconds(5)));
        return value;
    }

    private record CachedHealth(String value, Instant until) {
    }
}
