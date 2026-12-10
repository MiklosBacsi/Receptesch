package hu.receptesch.taxonomy

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface CategoryRepository : JpaRepository<CategoryEntity, Long> {
    fun existsBySlug(slug: String): Boolean
    fun findBySlug(slug: String): CategoryEntity?

    @Query(
        value = "SELECT category_id, COUNT(*) FROM recipes GROUP BY category_id",
        nativeQuery = true,
    )
    fun countRecipesGroupedByCategory(): List<Array<Any>>

    @Query(value = "SELECT COUNT(*) FROM recipes WHERE category_id = :categoryId", nativeQuery = true)
    fun countRecipesByCategoryId(@Param("categoryId") categoryId: Long): Long

    @Modifying
    @Query(
        value = "UPDATE recipes SET category_id = :replacementId WHERE category_id = :oldId",
        nativeQuery = true,
    )
    fun reassignRecipes(@Param("oldId") oldId: Long, @Param("replacementId") replacementId: Long): Int
}
