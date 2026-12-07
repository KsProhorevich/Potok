package kursach.server.service;

import kursach.server.config.AppProperties;
import kursach.server.config.TokenProperties;
import kursach.server.domain.Codes;
import kursach.server.domain.RefreshToken;
import kursach.server.domain.Role;
import kursach.server.domain.UserAccount;
import kursach.server.dto.Dtos;
import kursach.server.jwt.JwtTokenUtil;
import kursach.server.repository.RefreshTokenRepository;
import kursach.server.repository.RoleRepository;
import kursach.server.repository.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Pattern;

@Service
public class AuthService {
    private static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+-]+@(?:[A-Za-z0-9-]+\\.)+[A-Za-z]{2,}$|^[A-Za-z0-9._%+-]+@localhost$");
    private final UserAccountRepository users;
    private final RoleRepository roles;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenUtil jwtTokenUtil;
    private final TokenProperties tokenProperties;
    private final AppProperties appProperties;
    private final AuditService auditService;
    private final SecureRandom random = new SecureRandom();

    public AuthService(UserAccountRepository users, RoleRepository roles, RefreshTokenRepository refreshTokens,
                       PasswordEncoder passwordEncoder, JwtTokenUtil jwtTokenUtil, TokenProperties tokenProperties,
                       AppProperties appProperties, AuditService auditService) {
        this.users = users;
        this.roles = roles;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenUtil = jwtTokenUtil;
        this.tokenProperties = tokenProperties;
        this.appProperties = appProperties;
        this.auditService = auditService;
    }

    @Transactional
    public Dtos.AuthResponse register(Dtos.RegisterRequest request) {
        if (!appProperties.getRegistration().isEnabled()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Регистрация отключена");
        }
        String email = normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Пользователь с такой электронной почтой уже зарегистрирован");
        }
        UserAccount user = new UserAccount();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setRole(requiredRole(Codes.RoleCode.OBSERVER));
        user.setEnabled(true);
        users.save(user);
        auditService.record(user.getId(), "REGISTER", "USER", user.getId().toString(), email);
        return tokens(user);
    }

    @Transactional
    public Dtos.AuthResponse login(Dtos.LoginRequest request) {
        String email = normalizeEmail(request.email());
        UserAccount user = users.findByEmail(email).orElse(null);
        if (user == null || !user.isEnabled() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            auditService.record(null, "LOGIN_FAILED", "USER", null, email);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Неверный адрес электронной почты или пароль");
        }
        auditService.record(user.getId(), "LOGIN", "USER", user.getId().toString(), email);
        return tokens(user);
    }

    @Transactional
    public Dtos.AuthResponse refresh(Dtos.RefreshRequest request) {
        RefreshToken stored = refreshTokens.findByTokenHash(hash(request.refreshToken())).orElse(null);
        if (stored == null || stored.isRevoked() || stored.getExpiresAt().isBefore(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Сессия истекла, войдите снова");
        }
        UserAccount user = stored.getUser();
        if (!user.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Учётная запись отключена");
        }
        stored.setRevoked(true);
        return tokens(user);
    }

    @Transactional
    public void logout(UserAccount user) {
        refreshTokens.deleteByUser(user);
        auditService.record(user.getId(), "LOGOUT", "USER", user.getId().toString(), user.getEmail());
    }

    public Dtos.UserResponse toUser(UserAccount user) {
        return new Dtos.UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getRole().getCode().name(),
                user.isEnabled(),
                user.getCreatedAt()
        );
    }

    private Dtos.AuthResponse tokens(UserAccount user) {
        String access = jwtTokenUtil.generateToken(user.getEmail(), user.getRole().getCode().authority());
        String refresh = newRefresh(user);
        return new Dtos.AuthResponse(access, refresh, toUser(user));
    }

    private String newRefresh(UserAccount user) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        RefreshToken token = new RefreshToken();
        token.setUser(user);
        token.setTokenHash(hash(raw));
        token.setExpiresAt(Instant.now().plusMillis(tokenProperties.getRefreshExpirationMs()));
        token.setRevoked(false);
        refreshTokens.save(token);
        return raw;
    }

    private Role requiredRole(Codes.RoleCode code) {
        return roles.findByCode(code).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Роль " + code.name() + " не настроена"));
    }

    private String normalizeEmail(String email) {
        String normalized = email == null ? "" : email.trim().toLowerCase();
        if (!EMAIL.matcher(normalized).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Введите корректный адрес электронной почты");
        }
        return normalized;
    }

    static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 недоступен", exception);
        }
    }
}
