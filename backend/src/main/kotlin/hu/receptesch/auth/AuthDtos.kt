package hu.receptesch.auth

import hu.receptesch.user.Role
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

data class RegisterRequest(
    @field:NotBlank(message = "A felhasználónév megadása kötelező.")
    @field:Size(min = 3, max = 32, message = "A felhasználónév 3 és 32 karakter között legyen.")
    @field:Pattern(
        regexp = "^[a-zA-Z0-9_-]+$",
        message = "A felhasználónév csak betűket, számokat, '_' és '-' karaktereket tartalmazhat.",
    )
    val username: String,

    @field:NotBlank(message = "A megjelenített név megadása kötelező.")
    @field:Size(min = 2, max = 64, message = "A megjelenített név 2 és 64 karakter között legyen.")
    val displayName: String,

    @field:NotBlank(message = "A jelszó megadása kötelező.")
    @field:Size(min = 8, max = 128, message = "A jelszó legalább 8 karakter hosszú legyen.")
    val password: String,

    /** Homework-only: allows choosing USER or ADMIN during registration. */
    val role: Role = Role.USER,
)

data class LoginRequest(
    @field:NotBlank(message = "A felhasználónév megadása kötelező.")
    val username: String,

    @field:NotBlank(message = "A jelszó megadása kötelező.")
    val password: String,
)
