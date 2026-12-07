package kursach.server.bootstrap;

import kursach.server.config.AppProperties;
import kursach.server.domain.Codes;
import kursach.server.domain.Role;
import kursach.server.domain.UserAccount;
import kursach.server.repository.RoleRepository;
import kursach.server.repository.UserAccountRepository;
import kursach.server.service.SettingsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Order(10)
public class StartupDataInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(StartupDataInitializer.class);
    private final RoleRepository roles;
    private final UserAccountRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties properties;
    private final SettingsService settingsService;

    public StartupDataInitializer(RoleRepository roles, UserAccountRepository users, PasswordEncoder passwordEncoder,
                                  AppProperties properties, SettingsService settingsService) {
        this.roles = roles;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.settingsService = settingsService;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        ensureRole((short) 1, Codes.RoleCode.ADMIN);
        ensureRole((short) 2, Codes.RoleCode.ANALYST);
        ensureRole((short) 3, Codes.RoleCode.OBSERVER);
        ensureAdmin();
        if (!"true".equalsIgnoreCase(settingsService.get("generator.initialized", "false"))) {
            settingsService.put("generator.enabled", Boolean.toString(properties.getGenerator().isInitialEnabled()));
            settingsService.put("generator.initialized", "true");
        }
    }

    private void ensureRole(short id, Codes.RoleCode code) {
        if (roles.findByCode(code).isPresent()) {
            return;
        }
        Role role = new Role();
        role.setId(id);
        role.setCode(code);
        role.setName(code.title());
        roles.save(role);
    }

    private void ensureAdmin() {
        String email = properties.getAdmin().getEmail() == null ? "" : properties.getAdmin().getEmail().trim().toLowerCase();
        String password = properties.getAdmin().getPassword() == null ? "" : properties.getAdmin().getPassword();
        if (email.isBlank() || password.isBlank()) {
            log.warn("Первоначальный администратор не создан: не заданы ADMIN_EMAIL и ADMIN_PASSWORD");
            return;
        }
        if (users.existsByEmail(email)) {
            return;
        }
        UserAccount admin = new UserAccount();
        admin.setEmail(email);
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setFirstName(properties.getAdmin().getFirstName());
        admin.setLastName(properties.getAdmin().getLastName());
        admin.setRole(roles.findByCode(Codes.RoleCode.ADMIN).orElseThrow());
        admin.setEnabled(true);
        users.save(admin);
        log.info("Создан первоначальный администратор {}", email);
    }
}
