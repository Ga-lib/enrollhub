package dev.galib.enrollhub.auth;

import dev.galib.enrollhub.auth.AuthDtos.LoginRequest;
import dev.galib.enrollhub.auth.AuthDtos.RegisterRequest;
import dev.galib.enrollhub.auth.AuthDtos.TokenResponse;
import dev.galib.enrollhub.auth.AuthDtos.UserSummary;
import dev.galib.enrollhub.common.BusinessRuleException;
import dev.galib.enrollhub.security.TokenService;
import dev.galib.enrollhub.user.Role;
import dev.galib.enrollhub.user.User;
import dev.galib.enrollhub.user.UserRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    /** Used when the email is unknown, so a failed login takes the same time either way. */
    private static final String DUMMY_HASH = "$2a$10$7geumouGDdd3S8YC.pU7B.mkM6lBNl4XtVOGtjbV6gUYcFdn0FIpq";

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TokenService tokens;

    public AuthService(UserRepository users, PasswordEncoder encoder, TokenService tokens) {
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
    }

    /** Self-registration always creates a STUDENT; staff accounts are created by admins. */
    @Transactional
    public TokenResponse register(RegisterRequest req) {
        if (users.existsByEmailIgnoreCase(req.email())) {
            throw new BusinessRuleException("EMAIL_TAKEN", "An account with this email already exists.");
        }
        User user = users.save(new User(req.email().trim(), encoder.encode(req.password()), req.fullName().trim(),
                Role.STUDENT));
        return token(user);
    }

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest req) {
        User user = users.findByEmailIgnoreCase(req.email().trim()).orElse(null);
        boolean ok = encoder.matches(req.password(), user == null ? DUMMY_HASH : user.getPasswordHash());
        if (!ok || user == null) {
            throw new BadCredentialsException("bad credentials");
        }
        return token(user);
    }

    private TokenResponse token(User user) {
        TokenService.IssuedToken t = tokens.issue(user);
        return new TokenResponse(t.token(), "Bearer", t.expiresAt(), summary(user));
    }

    static UserSummary summary(User u) {
        return new UserSummary(u.getId(), u.getEmail(), u.getFullName(), u.getRole());
    }
}
