package kursach.server.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.sun.net.httpserver.HttpServer;
import kursach.server.AbstractIntegrationTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import static org.awaitility.Awaitility.await;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AiPipelineIntegrationTest extends AbstractIntegrationTest {
    private static final HttpServer SERVER = start();
    private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new JavaTimeModule());

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @DynamicPropertySource
    static void aiUrl(DynamicPropertyRegistry registry) {
        database(registry, "aipipeline");
        registry.add("app.ai.base-url", () -> "http://127.0.0.1:" + SERVER.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        SERVER.stop(0);
    }

    @Test
    void persistsAnomalyFromAiServiceAndFiltersIt() throws Exception {
        String admin = adminToken();
        MvcResult process = mockMvc.perform(post("/api/processes")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"orders","name":"Заказы","status":"ACTIVE"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String processId = objectMapper.readTree(process.getResponse().getContentAsString()).get("id").asText();
        MvcResult metric = mockMvc.perform(post("/api/metrics")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"processId":"%s","code":"order_time","name":"Время","unit":"с","valueKind":"DURATION","aggregation":"AVG"}
                                """.formatted(processId)))
                .andExpect(status().isCreated())
                .andReturn();
        String metricId = objectMapper.readTree(metric.getResponse().getContentAsString()).get("id").asText();
        mockMvc.perform(post("/api/sources")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"lab","name":"Лаборатория","sourceType":"API"}
                                """))
                .andExpect(status().isCreated());
        Instant minute = Instant.now().truncatedTo(ChronoUnit.MINUTES);
        mockMvc.perform(post("/api/events")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"externalId":"spike-1","processCode":"orders","metricCode":"order_time","sourceCode":"lab","eventTime":"%s","eventType":"ORDER","value":180}
                                """.formatted(minute)))
                .andExpect(status().isCreated());

        await().atMost(Duration.ofSeconds(8)).untilAsserted(() -> mockMvc.perform(get("/api/anomalies")
                        .header("Authorization", "Bearer " + admin)
                        .param("from", minute.minus(Duration.ofHours(1)).toString())
                        .param("to", Instant.now().plus(Duration.ofHours(6)).toString())
                        .param("severity", "CRITICAL")
                        .param("metricId", metricId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].algorithm").value("rolling_zscore"))
                .andExpect(jsonPath("$.content[0].explanation").isNotEmpty()));

        mockMvc.perform(get("/api/events")
                        .header("Authorization", "Bearer " + admin)
                        .param("metricId", metricId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].processingStatus").value("ANALYZED"))
                .andExpect(jsonPath("$.content[0].anomalous").value(true));
    }

    private String adminToken() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin@test.local","password":"test-admin-pass"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private static HttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/health", exchange -> {
                byte[] body = "{\"status\":\"UP\"}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.createContext("/internal/analyze", exchange -> {
                String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                JsonNode points = MAPPER.readTree(request).get("points");
                JsonNode point = points.get(0);
                String response = """
                        {"algorithm":"rolling_zscore","algorithmVersion":"1.0.0","parameters":{"sensitivity":3},
                        "insufficientData":false,"summary":"Обнаружено отклонение","recommendations":["Проверьте интервал"],
                        "observations":[{"id":"%s","timestamp":"2026-01-01T00:00:00Z","actualValue":%s,"expectedValue":40,
                        "deviationScore":8.5,"severity":"CRITICAL","anomaly":true,"algorithm":"rolling_zscore",
                        "algorithmVersion":"1.0.0","explanation":"Значение резко выше базового уровня",
                        "recommendation":"Сравните интервал с соседними показателями"}]}
                        """.formatted(point.get("id").asText(), point.get("value").asText());
                byte[] body = response.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
