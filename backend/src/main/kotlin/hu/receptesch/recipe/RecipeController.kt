package hu.receptesch.recipe

import hu.receptesch.common.PageResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile

@RestController
@RequestMapping("/api/recipes")
@Tag(name = "Recipes", description = "Recipe CRUD, search, filtering, and cover image management")
class RecipeController(
    private val recipeService: RecipeService,
) {

    @GetMapping
    @Operation(summary = "Search and filter recipes with pagination and sorting")
    fun search(
        @RequestParam(required = false) q: String?,
        @RequestParam(required = false) categoryId: Long?,
        @RequestParam(required = false) tagIds: List<Long>?,
        @RequestParam(defaultValue = "AND") tagMode: TagMatchMode,
        @RequestParam(required = false) difficulty: Difficulty?,
        @RequestParam(required = false) maxTotalTimeMin: Int?,
        @RequestParam(required = false) authorId: Long?,
        @RequestParam(defaultValue = "false") starredOnly: Boolean,
        @RequestParam(defaultValue = "NEWEST") sort: RecipeSort,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "12") size: Int,
    ): PageResponse<RecipeSummaryDto> =
        recipeService.search(
            query = q,
            categoryId = categoryId,
            tagIds = tagIds,
            tagMode = tagMode,
            difficulty = difficulty,
            maxTotalTimeMin = maxTotalTimeMin,
            authorId = authorId,
            starredOnly = starredOnly,
            sort = sort,
            page = page,
            size = size,
        )

    @GetMapping("/{id}")
    @Operation(summary = "Get full recipe details including ingredients and flowchart steps")
    fun getById(@PathVariable id: Long): RecipeDetailDto = recipeService.getById(id)

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a new recipe (USER or ADMIN)")
    fun create(@Valid @RequestBody request: RecipeCreateUpdateRequest): RecipeDetailDto =
        recipeService.create(request)

    @PutMapping("/{id}")
    @Operation(summary = "Update an existing recipe (Owner or ADMIN)")
    fun update(
        @PathVariable id: Long,
        @Valid @RequestBody request: RecipeCreateUpdateRequest,
    ): RecipeDetailDto = recipeService.update(id, request)

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a recipe and its cover photo (Owner or ADMIN)")
    fun delete(@PathVariable id: Long) {
        recipeService.delete(id)
    }

    @PostMapping("/{id}/image", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    @Operation(summary = "Upload or replace a recipe's cover image (Owner or ADMIN)")
    fun uploadImage(
        @PathVariable id: Long,
        @RequestPart("file") file: MultipartFile,
    ): RecipeImageResponse = recipeService.uploadImage(id, file)

    @DeleteMapping("/{id}/image")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a recipe's cover image (Owner or ADMIN)")
    fun deleteImage(@PathVariable id: Long) {
        recipeService.deleteImage(id)
    }
}
