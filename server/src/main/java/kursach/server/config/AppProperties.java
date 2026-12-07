package kursach.server.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AppProperties {
    private Admin admin = new Admin();
    private Ai ai = new Ai();
    private Seed seed = new Seed();
    private Generator generator = new Generator();
    private Registration registration = new Registration();
    private Cors cors = new Cors();
    private Retention retention = new Retention();

    @Getter
    @Setter
    public static class Admin {
        private String email = "";
        private String password = "";
        private String firstName = "Администратор";
        private String lastName = "Системы";
    }

    @Getter
    @Setter
    public static class Ai {
        private String baseUrl = "http://localhost:8090";
        private int connectTimeoutMs = 2000;
        private int readTimeoutMs = 8000;
        private int maxRetries = 2;
    }

    @Getter
    @Setter
    public static class Seed {
        private boolean enabled = true;
    }

    @Getter
    @Setter
    public static class Generator {
        private boolean initialEnabled = false;
        private long intervalMs = 5000;
    }

    @Getter
    @Setter
    public static class Registration {
        private boolean enabled = true;
    }

    @Getter
    @Setter
    public static class Cors {
        private String origins = "http://localhost:3001,http://127.0.0.1:3001";
    }

    @Getter
    @Setter
    public static class Retention {
        private int days = 90;
    }
}
