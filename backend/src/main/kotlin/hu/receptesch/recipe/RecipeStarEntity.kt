package hu.receptesch.recipe

import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.Table
import java.io.Serializable
import java.time.Instant

@Embeddable
data class RecipeStarId(
    @Column(name = "user_id", nullable = false)
    val userId: Long = 0,

    @Column(name = "recipe_id", nullable = false)
    val recipeId: Long = 0,
) : Serializable

@Entity
@Table(name = "recipe_stars")
class RecipeStarEntity(
    @EmbeddedId
    val id: RecipeStarId,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now(),
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RecipeStarEntity) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
