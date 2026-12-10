package hu.receptesch.auth

import hu.receptesch.user.UserDto
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Session-based authentication and CSRF bootstrap")
class AuthController(
    private val authService: AuthService,
) {

    @GetMapping("/csrf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Issue CSRF token cookie and X-XSRF-TOKEN header")
    fun csrf() {
        // CsrfHeaderFilter writes X-XSRF-TOKEN header and CookieCsrfTokenRepository sets XSRF-TOKEN cookie.
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register a new USER or ADMIN account and establish a session")
    fun register(
        @Valid @RequestBody request: RegisterRequest,
        httpRequest: HttpServletRequest,
        httpResponse: HttpServletResponse,
    ): UserDto = authService.register(request, httpRequest, httpResponse)

    @PostMapping("/login")
    @Operation(summary = "Authenticate with username and password and establish a session")
    fun login(
        @Valid @RequestBody request: LoginRequest,
        httpRequest: HttpServletRequest,
        httpResponse: HttpServletResponse,
    ): UserDto = authService.login(request, httpRequest, httpResponse)

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Invalidate current HTTP session")
    fun logout(
        httpRequest: HttpServletRequest,
        httpResponse: HttpServletResponse,
    ) {
        authService.logout(httpRequest, httpResponse)
    }
}
