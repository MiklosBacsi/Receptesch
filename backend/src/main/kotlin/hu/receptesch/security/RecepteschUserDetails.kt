package hu.receptesch.security

import hu.receptesch.user.Role
import hu.receptesch.user.UserEntity
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.userdetails.UserDetails

class RecepteschUserDetails(
    val userId: Long,
    private val username: String,
    private val passwordHash: String?,
    val role: Role,
    private val enabled: Boolean,
) : UserDetails {

    override fun getAuthorities(): Collection<GrantedAuthority> =
        listOf(SimpleGrantedAuthority("ROLE_${role.name}"))

    override fun getPassword(): String? = passwordHash

    override fun getUsername(): String = username

    override fun isEnabled(): Boolean = enabled

    companion object {
        fun from(user: UserEntity): RecepteschUserDetails =
            RecepteschUserDetails(
                userId = user.id,
                username = user.username,
                passwordHash = user.passwordHash,
                role = user.role,
                enabled = user.enabled,
            )
    }
}
