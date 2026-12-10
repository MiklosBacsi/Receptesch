package hu.receptesch.auth

import hu.receptesch.security.RecepteschUserDetails
import hu.receptesch.user.UserDto
import hu.receptesch.user.UserEntity
import hu.receptesch.user.UserRepository
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler
import org.springframework.security.web.context.SecurityContextRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@Service
class AuthService(
    private val userRepository: UserRepository,
    private val passwordEncoder: PasswordEncoder,
    private val authenticationManager: AuthenticationManager,
    private val securityContextRepository: SecurityContextRepository,
) {

    @Transactional
    fun register(
        request: RegisterRequest,
        httpRequest: HttpServletRequest,
        httpResponse: HttpServletResponse,
    ): UserDto {
        val normalizedUsername = request.username.trim()
        if (userRepository.existsByUsernameIgnoreCase(normalizedUsername)) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Ez a felhasználónév már foglalt.")
        }

        val saved = userRepository.save(
            UserEntity(
                username = normalizedUsername,
                displayName = request.displayName.trim(),
                passwordHash = passwordEncoder.encode(request.password),
                role = request.role,
                enabled = true,
            ),
        )

        val userDetails = RecepteschUserDetails.from(saved)
        val authentication = UsernamePasswordAuthenticationToken(
            userDetails,
            null,
            userDetails.authorities,
        )
        persistAuthentication(authentication, httpRequest, httpResponse)

        return UserDto.from(saved)
    }

    @Transactional(readOnly = true)
    fun login(
        request: LoginRequest,
        httpRequest: HttpServletRequest,
        httpResponse: HttpServletResponse,
    ): UserDto {
        val authentication = authenticationManager.authenticate(
            UsernamePasswordAuthenticationToken(request.username.trim(), request.password),
        )
        persistAuthentication(authentication, httpRequest, httpResponse)

        val principal = authentication.principal as RecepteschUserDetails
        val user = userRepository.findById(principal.userId).orElseThrow {
            ResponseStatusException(HttpStatus.UNAUTHORIZED, "Hibás felhasználónév vagy jelszó.")
        }
        return UserDto.from(user)
    }

    fun logout(httpRequest: HttpServletRequest, httpResponse: HttpServletResponse) {
        val authentication = SecurityContextHolder.getContext().authentication
        SecurityContextLogoutHandler().logout(httpRequest, httpResponse, authentication)
    }

    private fun persistAuthentication(
        authentication: Authentication,
        httpRequest: HttpServletRequest,
        httpResponse: HttpServletResponse,
    ) {
        val context = SecurityContextHolder.createEmptyContext()
        context.authentication = authentication
        SecurityContextHolder.setContext(context)
        securityContextRepository.saveContext(context, httpRequest, httpResponse)
    }
}
