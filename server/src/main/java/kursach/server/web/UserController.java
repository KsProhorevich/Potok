package kursach.server.web;

import jakarta.validation.Valid;
import kursach.server.dto.Dtos;
import kursach.server.service.Support;
import kursach.server.service.UserAdminService;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserAdminService userAdminService;

    public UserController(UserAdminService userAdminService) {
        this.userAdminService = userAdminService;
    }

    @GetMapping
    public Page<Dtos.UserResponse> list(@RequestParam(required = false) Integer page,
                                        @RequestParam(required = false) Integer size) {
        return userAdminService.list(page, size);
    }

    @PatchMapping("/{id}/role")
    public Dtos.UserResponse changeRole(@PathVariable String id, @Valid @RequestBody Dtos.RoleChangeRequest request) {
        return userAdminService.changeRole(Support.uuid(id, "пользователь"), request.role());
    }
}
