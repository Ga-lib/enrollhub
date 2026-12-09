package dev.galib.enrollhub.user;

import dev.galib.enrollhub.auth.AuthDtos.UserSummary;
import dev.galib.enrollhub.common.BusinessRuleException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Users", description = "Account management (admin)")
public class UserController {
    private final UserRepository users;
    private final PasswordEncoder encoder;

    public UserController(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    public record CreateUserRequest(
            @NotBlank @Email @Size(max = 120) @Schema(example = "prof.rahman@enrollhub.dev") String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(max = 100) @Schema(example = "Dr. Farhana Rahman") String fullName,
            @NotNull Role role) {
    }

    @GetMapping
    @Operation(summary = "List users, optionally by role")
    @Transactional(readOnly = true)
    public List<UserSummary> list(@RequestParam(required = false) Role role) {
        List<User> list = role == null ? users.findAll() : users.findByRoleOrderByFullName(role);
        return list.stream().map(u -> new UserSummary(u.getId(), u.getEmail(), u.getFullName(), u.getRole())).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an instructor, admin or student account")
    @Transactional
    public UserSummary create(@Valid @RequestBody CreateUserRequest req) {
        if (users.existsByEmailIgnoreCase(req.email())) {
            throw new BusinessRuleException("EMAIL_TAKEN", "An account with this email already exists.");
        }
        User u = users.save(new User(req.email().trim(), encoder.encode(req.password()), req.fullName().trim(),
                req.role()));
        return new UserSummary(u.getId(), u.getEmail(), u.getFullName(), u.getRole());
    }
}
