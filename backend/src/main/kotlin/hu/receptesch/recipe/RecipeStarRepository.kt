package hu.receptesch.recipe

import org.springframework.data.jpa.repository.JpaRepository

interface RecipeStarRepository : JpaRepository<RecipeStarEntity, RecipeStarId> {
    fun countByIdRecipeId(recipeId: Long): Long
    fun deleteByIdUserId(userId: Long)
}
