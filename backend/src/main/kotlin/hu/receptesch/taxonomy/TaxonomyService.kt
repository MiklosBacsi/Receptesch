package hu.receptesch.taxonomy

import hu.receptesch.common.HungarianCollator
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@Service
class TaxonomyService(
    private val categoryRepository: CategoryRepository,
    private val tagRepository: TagRepository,
) {

    @Transactional(readOnly = true)
    fun listCategories(): List<CategoryDto> {
        val counts = categoryRepository.countRecipesGroupedByCategory().associate { row ->
            (row[0] as Number).toLong() to (row[1] as Number).toLong()
        }
        return categoryRepository.findAll()
            .sortedWith(HungarianCollator.compareBy { it.name })
            .map { cat ->
                CategoryDto(
                    id = cat.id,
                    name = cat.name,
                    slug = cat.slug,
                    recipeCount = counts[cat.id] ?: 0L,
                )
            }
    }

    @Transactional
    fun createCategory(request: NamedItemRequest): CategoryDto {
        val name = request.name.trim()
        val slug = SlugUtils.toSlug(name)
        if (categoryRepository.existsBySlug(slug)) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Ez a kategória már létezik.")
        }
        val saved = categoryRepository.save(CategoryEntity(name = name, slug = slug))
        return CategoryDto(id = saved.id, name = saved.name, slug = saved.slug, recipeCount = 0L)
    }

    @Transactional
    fun updateCategory(id: Long, request: NamedItemRequest): CategoryDto {
        val category = categoryRepository.findById(id).orElseThrow {
            ResponseStatusException(HttpStatus.NOT_FOUND, "A kategória nem található.")
        }
        val name = request.name.trim()
        val slug = SlugUtils.toSlug(name)
        val conflict = categoryRepository.findBySlug(slug)
        if (conflict != null && conflict.id != id) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Ez a kategória már létezik.")
        }
        category.name = name
        category.slug = slug
        val saved = categoryRepository.save(category)
        val count = categoryRepository.countRecipesByCategoryId(saved.id)
        return CategoryDto(id = saved.id, name = saved.name, slug = saved.slug, recipeCount = count)
    }

    @Transactional
    fun deleteCategory(id: Long, replacementCategoryId: Long?) {
        val category = categoryRepository.findById(id).orElseThrow {
            ResponseStatusException(HttpStatus.NOT_FOUND, "A kategória nem található.")
        }
        val recipeCount = categoryRepository.countRecipesByCategoryId(id)
        if (recipeCount > 0) {
            if (replacementCategoryId == null) {
                throw ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A kategóriához még tartoznak receptek. Adj meg egy helyettesítő kategóriát a törléshez.",
                )
            }
            if (replacementCategoryId == id) {
                throw ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A helyettesítő kategória nem egyezhet meg a törlendő kategóriával.",
                )
            }
            if (!categoryRepository.existsById(replacementCategoryId)) {
                throw ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "A helyettesítő kategória nem található.",
                )
            }
            categoryRepository.reassignRecipes(id, replacementCategoryId)
        }
        categoryRepository.delete(category)
    }

    @Transactional(readOnly = true)
    fun listTags(): List<TagDto> {
        val counts = tagRepository.countRecipesGroupedByTag().associate { row ->
            (row[0] as Number).toLong() to (row[1] as Number).toLong()
        }
        return tagRepository.findAll()
            .sortedWith(HungarianCollator.compareBy { it.name })
            .map { tag ->
                TagDto(
                    id = tag.id,
                    name = tag.name,
                    slug = tag.slug,
                    recipeCount = counts[tag.id] ?: 0L,
                )
            }
    }

    @Transactional
    fun createTag(request: NamedItemRequest): TagDto {
        val name = request.name.trim()
        val slug = SlugUtils.toSlug(name)
        if (tagRepository.existsBySlug(slug)) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Ez a címke már létezik.")
        }
        val saved = tagRepository.save(TagEntity(name = name, slug = slug))
        return TagDto(id = saved.id, name = saved.name, slug = saved.slug, recipeCount = 0L)
    }

    @Transactional
    fun updateTag(id: Long, request: NamedItemRequest): TagDto {
        val tag = tagRepository.findById(id).orElseThrow {
            ResponseStatusException(HttpStatus.NOT_FOUND, "A címke nem található.")
        }
        val name = request.name.trim()
        val slug = SlugUtils.toSlug(name)
        val conflict = tagRepository.findBySlug(slug)
        if (conflict != null && conflict.id != id) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Ez a címke már létezik.")
        }
        tag.name = name
        tag.slug = slug
        val saved = tagRepository.save(tag)
        val count = tagRepository.countRecipesGroupedByTag()
            .firstOrNull { (it[0] as Number).toLong() == saved.id }
            ?.let { (it[1] as Number).toLong() } ?: 0L
        return TagDto(id = saved.id, name = saved.name, slug = saved.slug, recipeCount = count)
    }

    @Transactional
    fun deleteTag(id: Long) {
        val tag = tagRepository.findById(id).orElseThrow {
            ResponseStatusException(HttpStatus.NOT_FOUND, "A címke nem található.")
        }
        tagRepository.detachTagFromAllRecipes(id)
        tagRepository.delete(tag)
    }
}
