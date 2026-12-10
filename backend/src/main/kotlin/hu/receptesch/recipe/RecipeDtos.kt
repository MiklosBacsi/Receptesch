package hu.receptesch.recipe

import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.time.Instant

data class RecipeCategoryRef(
    val id: Long,
    val name: String,
    val slug: String,
)

data class RecipeTagRef(
    val id: Long,
    val name: String,
    val slug: String,
)

data class RecipeAuthorRef(
    val id: Long,
    val username: String,
    val displayName: String,
)

data class ForkedFromRef(
    val id: Long,
    val title: String,
    val authorDisplayName: String,
)

data class RecipeIngredientDto(
    val id: Long,
    val name: String,
    val amount: BigDecimal?,
    val unit: IngredientUnit,
    val scalable: Boolean,
    val note: String?,
)

data class RecipeStepDto(
    val stepNumber: Int,
    val title: String,
    val description: String,
    val durationMin: Int,
    val dependsOn: List<Int>,
)

data class RecipeSummaryDto(
    val id: Long,
    val title: String,
    val description: String,
    val baseServings: Int,
    val prepTimeMin: Int,
    val cookTimeMin: Int,
    val totalTimeMin: Int,
    val difficulty: Difficulty,
    val imageUrl: String?,
    val category: RecipeCategoryRef,
    val tags: List<RecipeTagRef>,
    val author: RecipeAuthorRef,
    val starCount: Long,
    val starredByMe: Boolean,
    val hasFlowchart: Boolean,
    val createdAt: Instant,
    val updatedAt: Instant,
)

data class RecipeDetailDto(
    val id: Long,
    val title: String,
    val description: String,
    val baseServings: Int,
    val prepTimeMin: Int,
    val cookTimeMin: Int,
    val totalTimeMin: Int,
    val difficulty: Difficulty,
    val imageUrl: String?,
    val category: RecipeCategoryRef,
    val tags: List<RecipeTagRef>,
    val author: RecipeAuthorRef,
    val forkedFrom: ForkedFromRef?,
    val starCount: Long,
    val starredByMe: Boolean,
    val ingredients: List<RecipeIngredientDto>,
    val steps: List<RecipeStepDto>,
    val createdAt: Instant,
    val updatedAt: Instant,
)

data class RecipeIngredientRequest(
    @field:NotBlank(message = "A hozzávaló neve kötelező.")
    @field:Size(max = 100, message = "A hozzávaló neve legfeljebb 100 karakter lehet.")
    val name: String,

    @field:DecimalMin(value = "0.001", message = "A mennyiség pozitív szám legyen.")
    val amount: BigDecimal? = null,

    val unit: IngredientUnit,

    val scalable: Boolean = true,

    @field:Size(max = 255, message = "A megjegyzés legfeljebb 255 karakter lehet.")
    val note: String? = null,
)

data class RecipeStepRequest(
    @field:Min(value = 1, message = "A lépés sorszáma legalább 1 legyen.")
    val stepNumber: Int,

    @field:NotBlank(message = "A lépés címe kötelező.")
    @field:Size(max = 80, message = "A lépés címe legfeljebb 80 karakter lehet.")
    val title: String,

    @field:Size(max = 1000, message = "A lépés leírása legfeljebb 1000 karakter lehet.")
    val description: String = "",

    @field:Min(value = 0, message = "Az időtartam nem lehet negatív.")
    @field:Max(value = 1440, message = "Az időtartam legfeljebb 1440 perc lehet.")
    val durationMin: Int = 0,

    val dependsOn: List<Int> = emptyList(),
)

data class RecipeCreateUpdateRequest(
    @field:NotBlank(message = "A recept neve kötelező.")
    @field:Size(min = 3, max = 120, message = "A recept neve 3 és 120 karakter között legyen.")
    val title: String,

    @field:Size(max = 2000, message = "A leírás legfeljebb 2000 karakter lehet.")
    val description: String = "",

    @field:Min(value = 1, message = "Az adagszám legalább 1 legyen.")
    @field:Max(value = 99, message = "Az adagszám legfeljebb 99 lehet.")
    val baseServings: Int = 4,

    @field:Min(value = 0, message = "Az előkészítési idő nem lehet negatív.")
    @field:Max(value = 1440, message = "Az előkészítési idő legfeljebb 1440 perc lehet.")
    val prepTimeMin: Int = 0,

    @field:Min(value = 0, message = "A főzési idő nem lehet negatív.")
    @field:Max(value = 1440, message = "A főzési idő legfeljebb 1440 perc lehet.")
    val cookTimeMin: Int = 0,

    val difficulty: Difficulty = Difficulty.MEDIUM,

    val categoryId: Long,

    val tagIds: List<Long> = emptyList(),

    @field:NotEmpty(message = "Legalább egy hozzávaló megadása kötelező.")
    @field:Valid
    val ingredients: List<RecipeIngredientRequest>,

    @field:Valid
    val steps: List<RecipeStepRequest> = emptyList(),
)

data class RecipeImageResponse(
    val imageUrl: String,
)

data class StarStatusResponse(
    val starred: Boolean,
    val starCount: Long,
)
