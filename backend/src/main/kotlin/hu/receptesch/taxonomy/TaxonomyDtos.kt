package hu.receptesch.taxonomy

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class CategoryDto(
    val id: Long,
    val name: String,
    val slug: String,
    val recipeCount: Long,
)

data class TagDto(
    val id: Long,
    val name: String,
    val slug: String,
    val recipeCount: Long,
)

data class NamedItemRequest(
    @field:NotBlank(message = "A név megadása kötelező.")
    @field:Size(min = 2, max = 64, message = "A név 2 és 64 karakter között legyen.")
    val name: String,
)
