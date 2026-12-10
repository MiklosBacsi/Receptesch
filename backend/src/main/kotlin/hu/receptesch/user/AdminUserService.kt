package hu.receptesch.user

import hu.receptesch.common.PageResponse
import hu.receptesch.recipe.RecipeRepository
import hu.receptesch.recipe.RecipeService
import hu.receptesch.recipe.RecipeStarRepository
import hu.receptesch.security.CurrentUserService
import jakarta.persistence.criteria.Predicate
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@Service
class AdminUserService(
    private val userRepository: UserRepository,
    private val recipeRepository: RecipeRepository,
    private val recipeService: RecipeService,
    private val recipeStarRepository: RecipeStarRepository,
    private val currentUserService: CurrentUserService,
) {

    @Transactional(readOnly = true)
    fun listUsers(
        query: String?,
        role: Role?,
        enabled: Boolean?,
        page: Int,
        size: Int,
    ): PageResponse<AdminUserDto> {
        val safePage = page.coerceAtLeast(0)
        val safeSize = size.coerceIn(1, 50)

        val spec = Specification<UserEntity> { root, _, cb ->
            val predicates = mutableListOf<Predicate>()
            query?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
                val pattern = "%${raw.lowercase()}%"
                predicates += cb.or(
                    cb.like(cb.lower(root.get("username")), pattern),
                    cb.like(cb.lower(root.get("displayName")), pattern),
                )
            }
            role?.let { predicates += cb.equal(root.get<Role>("role"), it) }
            enabled?.let { predicates += cb.equal(root.get<Boolean>("enabled"), it) }
            cb.and(*predicates.toTypedArray())
        }

        val result = userRepository.findAll(
            spec,
            PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt")),
        )

        val userIds = result.content.map { it.id }
        val recipeCounts = if (userIds.isEmpty()) {
            emptyMap()
        } else {
            userRepository.countAuthoredRecipesByUserIds(userIds).associate { row ->
                (row[0] as Number).toLong() to (row[1] as Number).toLong()
            }
        }

        val items = result.content.map { user ->
            toAdminUserDto(user, recipeCounts[user.id] ?: 0L)
        }

        return PageResponse(
            items = items,
            page = result.number,
            size = result.size,
            totalElements = result.totalElements,
            totalPages = result.totalPages,
        )
    }

    @Transactional
    fun updateRole(userId: Long, request: UpdateUserRoleRequest): AdminUserDto {
        val target = findUserOrThrow(userId)

        if (target.role == Role.ADMIN && target.enabled && request.role != Role.ADMIN) {
            if (userRepository.countByRoleAndEnabledTrue(Role.ADMIN) <= 1L) {
                throw ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Az utolsó aktív adminisztrátor nem fokozható le.",
                )
            }
        }

        target.role = request.role
        val saved = userRepository.save(target)
        return toAdminUserDto(saved, userRepository.countAuthoredRecipes(saved.id))
    }

    @Transactional
    fun updateStatus(userId: Long, request: UpdateUserStatusRequest): AdminUserDto {
        val currentAdmin = currentUserService.requireUser()
        val target = findUserOrThrow(userId)

        if (!request.enabled) {
            if (target.id == currentAdmin.id) {
                throw ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A saját fiókodat nem tilthatod le.",
                )
            }
            if (target.role == Role.ADMIN && target.enabled &&
                userRepository.countByRoleAndEnabledTrue(Role.ADMIN) <= 1L
            ) {
                throw ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Az utolsó aktív adminisztrátor fiókja nem tiltható le.",
                )
            }
        }

        target.enabled = request.enabled
        val saved = userRepository.save(target)
        return toAdminUserDto(saved, userRepository.countAuthoredRecipes(saved.id))
    }

    @Transactional
    fun deleteUser(userId: Long, deleteRecipes: Boolean) {
        val currentAdmin = currentUserService.requireUser()
        val target = findUserOrThrow(userId)

        if (target.id == currentAdmin.id) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "A saját fiókodat nem törölheted.",
            )
        }
        if (target.role == Role.ADMIN && target.enabled &&
            userRepository.countByRoleAndEnabledTrue(Role.ADMIN) <= 1L
        ) {
            throw ResponseStatusException(
                HttpStatus.CONFLICT,
                "Az utolsó aktív adminisztrátor fiókja nem törölhető.",
            )
        }

        val authoredRecipes = recipeRepository.findAllByAuthorId(target.id)
        if (authoredRecipes.isNotEmpty() && !deleteRecipes) {
            throw ResponseStatusException(
                HttpStatus.CONFLICT,
                "A felhasználóhoz még tartoznak receptek. Törléshez add meg a deleteRecipes=true paramétert.",
            )
        }

        authoredRecipes.forEach { recipe ->
            recipeService.deleteRecipeInternal(recipe)
        }
        recipeStarRepository.deleteByIdUserId(target.id)
        userRepository.delete(target)
    }

    private fun findUserOrThrow(userId: Long): UserEntity =
        userRepository.findById(userId).orElseThrow {
            ResponseStatusException(HttpStatus.NOT_FOUND, "A felhasználó nem található.")
        }

    private fun toAdminUserDto(user: UserEntity, recipeCount: Long): AdminUserDto =
        AdminUserDto(
            id = user.id,
            username = user.username,
            displayName = user.displayName,
            role = user.role,
            enabled = user.enabled,
            recipeCount = recipeCount,
            createdAt = user.createdAt,
        )
}
