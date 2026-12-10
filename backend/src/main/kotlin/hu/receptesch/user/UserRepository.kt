package hu.receptesch.user

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface UserRepository : JpaRepository<UserEntity, Long>, JpaSpecificationExecutor<UserEntity> {
    fun findByUsernameIgnoreCase(username: String): UserEntity?
    fun existsByUsernameIgnoreCase(username: String): Boolean
    fun findByExternalId(externalId: String): UserEntity?
    fun countByRoleAndEnabledTrue(role: Role): Long

    @Query(value = "SELECT COUNT(*) FROM recipes WHERE author_id = :userId", nativeQuery = true)
    fun countAuthoredRecipes(@Param("userId") userId: Long): Long

    @Query(
        value = "SELECT author_id, COUNT(*) FROM recipes WHERE author_id IN (:userIds) GROUP BY author_id",
        nativeQuery = true,
    )
    fun countAuthoredRecipesByUserIds(@Param("userIds") userIds: Collection<Long>): List<Array<Any>>
}
