package hu.receptesch.recipe

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.JoinTable
import jakarta.persistence.ManyToMany
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table

@Entity
@Table(name = "recipe_steps")
class RecipeStepEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipe_id", nullable = false)
    var recipe: RecipeEntity,

    @Column(name = "step_number", nullable = false)
    var stepNumber: Int,

    @Column(nullable = false, length = 80)
    var title: String,

    @Column(nullable = false, length = 1000)
    var description: String = "",

    @Column(name = "duration_min", nullable = false)
    var durationMin: Int = 0,

    @ManyToMany
    @JoinTable(
        name = "recipe_step_dependencies",
        joinColumns = [JoinColumn(name = "step_id")],
        inverseJoinColumns = [JoinColumn(name = "depends_on_step_id")],
    )
    var dependsOn: MutableSet<RecipeStepEntity> = mutableSetOf(),
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RecipeStepEntity) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = javaClass.hashCode()
}
