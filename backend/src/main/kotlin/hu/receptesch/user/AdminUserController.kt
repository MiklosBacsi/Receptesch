package hu.receptesch.user

import hu.receptesch.common.PageResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin — Users", description = "Admin user management, roles, and account status")
class AdminUserController(
    private val adminUserService: AdminUserService,
) {

    @GetMapping
    @Operation(summary = "List and filter all users (ADMIN)")
    fun listUsers(
        @RequestParam(required = false) q: String?,
        @RequestParam(required = false) role: Role?,
        @RequestParam(required = false) enabled: Boolean?,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") size: Int,
    ): PageResponse<AdminUserDto> = adminUserService.listUsers(q, role, enabled, page, size)

    @PatchMapping("/{id}/role")
    @Operation(summary = "Change a user's role between USER and ADMIN (ADMIN)")
    fun updateRole(
        @PathVariable id: Long,
        @RequestBody request: UpdateUserRoleRequest,
    ): AdminUserDto = adminUserService.updateRole(id, request)

    @PatchMapping("/{id}/status")
    @Operation(summary = "Enable or disable a user account (ADMIN)")
    fun updateStatus(
        @PathVariable id: Long,
        @RequestBody request: UpdateUserStatusRequest,
    ): AdminUserDto = adminUserService.updateStatus(id, request)

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a user account; requires deleteRecipes=true if user owns recipes (ADMIN)")
    fun deleteUser(
        @PathVariable id: Long,
        @RequestParam(defaultValue = "false") deleteRecipes: Boolean,
    ) {
        adminUserService.deleteUser(id, deleteRecipes)
    }
}
