package hu.receptesch.user

import java.time.Instant

data class AdminUserDto(
    val id: Long,
    val username: String,
    val displayName: String,
    val role: Role,
    val enabled: Boolean,
    val recipeCount: Long,
    val createdAt: Instant,
)

data class UpdateUserRoleRequest(
    val role: Role,
)

data class UpdateUserStatusRequest(
    val enabled: Boolean,
)
