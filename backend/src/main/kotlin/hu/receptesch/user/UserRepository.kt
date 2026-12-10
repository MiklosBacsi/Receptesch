package hu.receptesch.user

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface UserRepository : JpaRepository<UserEntity, Long> {
    fun findByUsernameIgnoreCase(username: String): UserEntity?
    fun existsByUsernameIgnoreCase(username: String): Boolean
    fun findByExternalId(externalId: String): UserEntity?
    fun countByRoleAndEnabledTrue(role: Role): Long

    @Query(value = "SELECT COUNT(*) FROM recipes WHERE author_id = :userId", nativeQuery = true)
    fun countAuthoredRecipes(@Param("userId") userId: Long): Long
}
