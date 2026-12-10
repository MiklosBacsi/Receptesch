package hu.receptesch.recipe

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.transaction.annotation.Transactional

interface RecipeRepository : JpaRepository<RecipeEntity, Long>, JpaSpecificationExecutor<RecipeEntity> {

    fun findAllByAuthorId(authorId: Long): List<RecipeEntity>

    @Query(
        value = "SELECT recipe_id, COUNT(*) FROM recipe_stars WHERE recipe_id IN (:recipeIds) GROUP BY recipe_id",
        nativeQuery = true,
    )
    fun countStarsByRecipeIds(@Param("recipeIds") recipeIds: Collection<Long>): List<Array<Any>>

    @Query(
        value = "SELECT recipe_id FROM recipe_stars WHERE user_id = :userId AND recipe_id IN (:recipeIds)",
        nativeQuery = true,
    )
    fun findStarredRecipeIds(
        @Param("userId") userId: Long,
        @Param("recipeIds") recipeIds: Collection<Long>,
    ): List<Long>

    @Modifying
    @Transactional
    @Query(
        value = "UPDATE recipes SET forked_from_id = NULL WHERE forked_from_id = :recipeId",
        nativeQuery = true,
    )
    fun clearForkedFromReferences(@Param("recipeId") recipeId: Long): Int

    @Modifying
    @Transactional
    @Query(
        value = "DELETE FROM recipe_step_dependencies WHERE step_id IN (SELECT id FROM recipe_steps WHERE recipe_id = :recipeId)",
        nativeQuery = true,
    )
    fun deleteStepDependenciesByRecipeId(@Param("recipeId") recipeId: Long): Int

    @Modifying
    @Transactional
    @Query(
        value = "DELETE FROM recipe_stars WHERE recipe_id = :recipeId",
        nativeQuery = true,
    )
    fun deleteStarsByRecipeId(@Param("recipeId") recipeId: Long): Int
}
