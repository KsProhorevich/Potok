package kursach.server.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kursach.server.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.awaitility.Awaitility.await;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PlatformIntegrationTest extends AbstractIntegrationTest {
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        database(registry, "platform");
        registry.add("app.ai.base-url", () -> "http://127.0.0.1:9");
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void registerAndLogin() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"observer@test.local","password":"observer-pass","firstName":"Ольга","lastName":"Смотрова"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("OBSERVER"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"observer@test.local","password":"wrong-password-1"}
                                """))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"observer@test.local","password":"observer-pass"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value("observer@test.local"));
    }

    @Test
    void observerCannotChangeSettingsAndAdminCan() throws Exception {
        String observer = token("observer2@test.local", "observer-pass", true);
        mockMvc.perform(put("/api/settings/generator")
                        .header("Authorization", "Bearer " + observer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled":true,"intensity":"LOW","scenario":"NORMAL"}
                                """))
                .andExpect(status().isForbidden());

        String admin = token("admin@test.local", "test-admin-pass", false);
        mockMvc.perform(put("/api/settings/generator")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled":false,"intensity":"LOW","scenario":"NORMAL"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generatorIntensity").value("LOW"));
    }

    @Test
    void rejectsInvalidEventAndStoresUniqueEventsWithAggregation() throws Exception {
        String admin = token("admin@test.local", "test-admin-pass", false);
        String processId = createProcess(admin, "payments", "Обработка платежей");
        String metricId = createMetric(admin, processId, "payment_time", "Время платежа");
        createSource(admin, "payments-api");
        Instant minute = Instant.now().minusSeconds(90).truncatedTo(ChronoUnit.MINUTES);
        String from = minute.minus(Duration.ofHours(1)).toString();
        String to = Instant.now().plus(Duration.ofHours(6)).toString();

        mockMvc.perform(post("/api/events")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"externalId":"e-1","processCode":"payments","metricCode":"payment_time","sourceCode":"payments-api","eventTime":"%s","eventType":"PAYMENT","value":-1}
                                """.formatted(minute)))
                .andExpect(status().isBadRequest());

        postEvent(admin, "e-1", minute, "10");
        postEvent(admin, "e-2", minute.plusSeconds(10), "30");
        mockMvc.perform(post("/api/events")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson("e-1", minute, "10")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DUPLICATE"));

        await().atMost(Duration.ofSeconds(8)).untilAsserted(() -> mockMvc.perform(get("/api/events")
                        .header("Authorization", "Bearer " + admin)
                        .param("metricId", metricId)
                        .param("from", from)
                        .param("to", to)
                        .param("status", "ANALYSIS_UNAVAILABLE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2)));

        mockMvc.perform(get("/api/metrics/" + metricId + "/series")
                        .header("Authorization", "Bearer " + admin)
                        .param("from", from)
                        .param("to", to)
                        .param("step", "60"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points[0].value").value(20.0));
    }

    private void postEvent(String admin, String externalId, Instant time, String value) throws Exception {
        mockMvc.perform(post("/api/events")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(externalId, time, value)))
                .andExpect(status().isCreated());
    }

    private String eventJson(String externalId, Instant time, String value) {
        return """
                {"externalId":"%s","processCode":"payments","metricCode":"payment_time","sourceCode":"payments-api","eventTime":"%s","eventType":"PAYMENT","value":%s}
                """.formatted(externalId, time, value);
    }

    private String createProcess(String token, String code, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/processes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"%s","name":"%s","description":"тест","status":"ACTIVE"}
                                """.formatted(code, name)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String createMetric(String token, String processId, String code, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/metrics")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"processId":"%s","code":"%s","name":"%s","unit":"с","valueKind":"DURATION","aggregation":"AVG"}
                                """.formatted(processId, code, name)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private void createSource(String token, String code) throws Exception {
        mockMvc.perform(post("/api/sources")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"%s","name":"Тестовый источник","sourceType":"API","description":"локальный"}
                                """.formatted(code)))
                .andExpect(status().isCreated());
    }

    private String token(String email, String password, boolean register) throws Exception {
        if (register) {
            mockMvc.perform(post("/api/auth/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                            {"email":"%s","password":"%s","firstName":"Иван","lastName":"Петров"}
                            """.formatted(email, password))).andExpect(status().isCreated());
        }
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }
}
