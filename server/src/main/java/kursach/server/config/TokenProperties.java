package kursach.server.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "token")
public class TokenProperties {
    private String secret;
    private long expirationMs = 3_600_000L;
    private long refreshExpirationMs = 1_209_600_000L;
}
