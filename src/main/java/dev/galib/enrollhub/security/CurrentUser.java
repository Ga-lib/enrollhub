package dev.galib.enrollhub.security;

import dev.galib.enrollhub.user.Role;
import java.util.List;
import org.springframework.security.oauth2.jwt.Jwt;

/** The caller, read from the verified JWT. */
public record CurrentUser(long id, Role role) {

    public static CurrentUser from(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList("roles");
        Role role = roles == null || roles.isEmpty() ? Role.STUDENT : Role.valueOf(roles.get(0));
        return new CurrentUser(Long.parseLong(jwt.getSubject()), role);
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
