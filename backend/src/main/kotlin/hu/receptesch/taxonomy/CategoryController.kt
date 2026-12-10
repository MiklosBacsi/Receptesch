package hu.receptesch.taxonomy

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/categories")
@Tag(name = "Categories", description = "Recipe categories (public read, admin write)")
class CategoryController(
    private val taxonomyService: TaxonomyService,
) {

    @GetMapping
    @Operation(summary = "List all categories with recipe counts")
    fun list(): List<CategoryDto> = taxonomyService.listCategories()

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a new category (ADMIN)")
    fun create(@Valid @RequestBody request: NamedItemRequest): CategoryDto =
        taxonomyService.createCategory(request)

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Rename a category (ADMIN)")
    fun update(
        @PathVariable id: Long,
        @Valid @RequestBody request: NamedItemRequest,
    ): CategoryDto = taxonomyService.updateCategory(id, request)

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Delete a category, optionally reassigning its recipes (ADMIN)")
    fun delete(
        @PathVariable id: Long,
        @RequestParam(required = false) replacementCategoryId: Long?,
    ) {
        taxonomyService.deleteCategory(id, replacementCategoryId)
    }
}
