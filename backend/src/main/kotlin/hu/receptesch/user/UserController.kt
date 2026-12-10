package hu.receptesch.user

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/users")
@Tag(name = "Users", description = "Current user profile and public user profiles")
class UserController(
    private val userService: UserService,
) {

    @GetMapping("/me")
    @Operation(summary = "Get currently authenticated user")
    fun getMe(): UserDto = userService.getCurrentUser()

    @PatchMapping("/me")
    @Operation(summary = "Update current user's display name or password")
    fun updateMe(@Valid @RequestBody request: UpdateProfileRequest): UserDto =
        userService.updateProfile(request)

    @GetMapping("/{id}")
    @Operation(summary = "Get public profile of a user by ID")
    fun getPublicProfile(@PathVariable id: Long): PublicUserDto =
        userService.getPublicProfile(id)
}
