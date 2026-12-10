package hu.receptesch.taxonomy

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface TagRepository : JpaRepository<TagEntity, Long> {
    fun existsBySlug(slug: String): Boolean
    fun findBySlug(slug: String): TagEntity?

    @Query(
        value = "SELECT tag_id, COUNT(*) FROM recipe_tags GROUP BY tag_id",
        nativeQuery = true,
    )
    fun countRecipesGroupedByTag(): List<Array<Any>>

    @Modifying
    @Query(value = "DELETE FROM recipe_tags WHERE tag_id = :tagId", nativeQuery = true)
    fun detachTagFromAllRecipes(@Param("tagId") tagId: Long): Int
}
