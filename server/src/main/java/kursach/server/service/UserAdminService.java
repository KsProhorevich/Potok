package kursach.server.service;

import kursach.server.domain.Codes;
import kursach.server.domain.UserAccount;
import kursach.server.dto.Dtos;
import kursach.server.repository.RoleRepository;
import kursach.server.repository.UserAccountRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class UserAdminService {
    private final UserAccountRepository users;
    private final RoleRepository roles;
    private final AuthService authService;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;

    public UserAdminService(UserAccountRepository users, RoleRepository roles, AuthService authService,
                            CurrentUserService currentUserService, AuditService auditService) {
        this.users = users;
        this.roles = roles;
        this.authService = authService;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public Page<Dtos.UserResponse> list(Integer page, Integer size) {
        int pageNumber = page == null ? 0 : Math.max(page, 0);
        int pageSize = size == null ? 20 : Math.min(Math.max(size, 1), 100);
        return users.findPage(PageRequest.of(pageNumber, pageSize)).map(authService::toUser);
    }

    @Transactional
    public Dtos.UserResponse changeRole(UUID id, String roleName) {
        Codes.RoleCode role;
        try {
            role = Codes.RoleCode.valueOf(roleName.trim().toUpperCase());
        } catch (Exception exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Роль: ADMIN, ANALYST или OBSERVER");
        }
        UserAccount user = users.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Пользователь не найден"));
        if (user.getRole().getCode() == Codes.RoleCode.ADMIN && role != Codes.RoleCode.ADMIN
                && users.countByRole_Code(Codes.RoleCode.ADMIN) <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Нельзя снять роль с последнего администратора");
        }
        var entity = roles.findByCode(role).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Роль не настроена"));
        user.setRole(entity);
        auditService.record("ROLE_CHANGED", "USER", user.getId().toString(),
                currentUserService.require().getEmail() + " назначил роль " + role.name() + " пользователю " + user.getEmail());
        return authService.toUser(user);
    }
}
