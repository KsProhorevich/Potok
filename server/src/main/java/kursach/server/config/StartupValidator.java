package kursach.server.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@Profile("!test")
@Order(0)
public class StartupValidator implements ApplicationRunner {
    private final Environment environment;

    public StartupValidator(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> problems = new ArrayList<>();
        require("DB_URL", "адрес подключения к PostgreSQL", problems);
        require("DB_USERNAME", "имя пользователя PostgreSQL", problems);
        require("DB_PASSWORD", "пароль PostgreSQL", problems);
        require("TOKEN_SECRET", "секрет подписи JWT", problems);
        require("ADMIN_EMAIL", "электронная почта первоначального администратора", problems);
        require("ADMIN_PASSWORD", "пароль первоначального администратора", problems);
        require("AI_SERVICE_URL", "адрес интеллектуального микросервиса", problems);

        String secret = environment.getProperty("TOKEN_SECRET");
        if (secret != null && secret.length() < 32) {
            problems.add("TOKEN_SECRET должен содержать не менее 32 символов");
        }
        if (secret != null && (secret.contains("replace_with") || secret.contains("dev-secret")
                || secret.contains("test-only-placeholder"))) {
            problems.add("TOKEN_SECRET содержит шаблонное значение. Задайте собственный секрет в файле .env");
        }
        String password = environment.getProperty("ADMIN_PASSWORD");
        if (password != null && password.length() < 8) {
            problems.add("ADMIN_PASSWORD должен содержать не менее 8 символов");
        }
        String email = environment.getProperty("ADMIN_EMAIL");
        if (email != null && !email.contains("@")) {
            problems.add("ADMIN_EMAIL должен быть адресом электронной почты");
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Некорректная конфигурация:\n- " + String.join("\n- ", problems));
        }
    }

    private void require(String key, String title, List<String> problems) {
        String value = environment.getProperty(key);
        if (value == null || value.isBlank()) {
            problems.add("Не задана переменная " + key + " (" + title + ")");
        }
    }
}
