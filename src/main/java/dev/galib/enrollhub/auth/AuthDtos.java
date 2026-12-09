package dev.galib.enrollhub.auth;

import dev.galib.enrollhub.user.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 120) @Schema(example = "new.student@uni.edu") String email,
            @NotBlank @Size(min = 8, max = 72)
            @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$", message = "must contain a letter and a digit")
            @Schema(example = "Passw0rd!") String password,
            @NotBlank @Size(max = 100) @Schema(example = "Nadia Karim") String fullName) {
    }

    public record LoginRequest(
            @NotBlank @Email @Schema(example = "student@enrollhub.dev") String email,
            @NotBlank @Schema(example = "Student#123") String password) {
    }

    public record TokenResponse(String accessToken, String tokenType, Instant expiresAt, UserSummary user) {
    }

    public record UserSummary(Long id, String email, String fullName, Role role) {
    }
}
