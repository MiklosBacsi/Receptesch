package hu.receptesch.recipe

import hu.receptesch.common.HungarianCollator
import hu.receptesch.common.PageResponse
import hu.receptesch.security.CurrentUserService
import hu.receptesch.storage.ImageStorageService
import hu.receptesch.taxonomy.CategoryRepository
import hu.receptesch.taxonomy.TagEntity
import hu.receptesch.taxonomy.TagRepository
import jakarta.persistence.EntityManager
import org.springframework.data.domain.PageRequest
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.server.ResponseStatusException
import java.math.BigDecimal
import java.time.Instant
import java.util.concurrent.ThreadLocalRandom

@Service
class RecipeService(
    private val recipeRepository: RecipeRepository,
    private val recipeStarRepository: RecipeStarRepository,
    private val categoryRepository: CategoryRepository,
    private val tagRepository: TagRepository,
    private val currentUserService: CurrentUserService,
    private val recipeSecurity: RecipeSecurity,
    private val dagValidator: DagValidator,
    private val imageStorageService: ImageStorageService,
    private val entityManager: EntityManager,
) {

    @Transactional(readOnly = true)
    fun search(
        query: String?,
        categoryId: Long?,
        tagIds: List<Long>?,
        tagMode: TagMatchMode,
        difficulty: Difficulty?,
        maxTotalTimeMin: Int?,
        authorId: Long?,
        starredOnly: Boolean,
        sort: RecipeSort,
        page: Int,
        size: Int,
    ): PageResponse<RecipeSummaryDto> {
        val currentUser = currentUserService.findCurrentUser()
        if (starredOnly && currentUser == null) {
            throw ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "A kedvenc receptek szűréséhez bejelentkezés szükséges.",
            )
        }

        val safePage = page.coerceAtLeast(0)
        val safeSize = size.coerceIn(1, 50)

        val filter = RecipeSearchFilter(
            query = query,
            categoryId = categoryId,
            tagIds = tagIds.orEmpty(),
            tagMode = tagMode,
            difficulty = difficulty,
            maxTotalTimeMin = maxTotalTimeMin,
            authorId = authorId,
            starredByUserId = if (starredOnly) currentUser?.id else null,
            sort = sort,
        )

        val spec = RecipeSpecifications.matching(filter)

        val (pageContent, totalElements, totalPages) = if (sort == RecipeSort.TITLE_ASC) {
            val allMatching = recipeRepository.findAll(spec)
                .sortedWith(
                    HungarianCollator.compareBy<RecipeEntity> { it.title }
                        .thenByDescending { it.id },
                )
            val total = allMatching.size.toLong()
            val pages = if (total == 0L) 0 else ((total + safeSize - 1) / safeSize).toInt()
            val fromIndex = (safePage * safeSize).coerceAtMost(allMatching.size)
            val toIndex = (fromIndex + safeSize).coerceAtMost(allMatching.size)
            Triple(allMatching.subList(fromIndex, toIndex), total, pages)
        } else {
            val resultPage = recipeRepository.findAll(spec, PageRequest.of(safePage, safeSize))
            Triple(resultPage.content, resultPage.totalElements, resultPage.totalPages)
        }

        val recipeIds = pageContent.map { it.id }
        val starCounts = loadStarCounts(recipeIds)
        val starredIds = loadStarredIds(currentUser?.id, recipeIds)

        val summaries = pageContent.map { recipe ->
            toSummaryDto(
                recipe = recipe,
                starCount = starCounts[recipe.id] ?: 0L,
                starredByMe = recipe.id in starredIds,
            )
        }

        return PageResponse(
            items = summaries,
            page = safePage,
            size = safeSize,
            totalElements = totalElements,
            totalPages = totalPages,
        )
    }

    @Transactional(readOnly = true)
    fun getById(id: Long): RecipeDetailDto {
        val recipe = findRecipeOrThrow(id)
        val currentUser = currentUserService.findCurrentUser()
        val starCount = loadStarCounts(listOf(id))[id] ?: 0L
        val starredByMe = id in loadStarredIds(currentUser?.id, listOf(id))
        return toDetailDto(recipe, starCount, starredByMe)
    }

    @Transactional
    fun create(request: RecipeCreateUpdateRequest): RecipeDetailDto {
        val author = currentUserService.requireUser()
        validateIngredients(request.ingredients)
        dagValidator.validate(request.steps)

        val category = categoryRepository.findById(request.categoryId).orElseThrow {
            ResponseStatusException(HttpStatus.BAD_REQUEST, "A megadott kategória nem létezik.")
        }
        val tags = resolveTags(request.tagIds)

        val now = Instant.now()
        val recipe = RecipeEntity(
            title = request.title.trim(),
            description = request.description.trim(),
            baseServings = request.baseServings,
            prepTimeMin = request.prepTimeMin,
            cookTimeMin = request.cookTimeMin,
            difficulty = request.difficulty,
            category = category,
            author = author,
            tags = tags.toMutableSet(),
            createdAt = now,
            updatedAt = now,
        )

        val saved = recipeRepository.save(recipe)
        replaceIngredients(saved, request.ingredients)
        replaceSteps(saved, request.steps)

        val persisted = recipeRepository.saveAndFlush(saved)
        return toDetailDto(persisted, starCount = 0L, starredByMe = false)
    }

    @Transactional
    fun update(id: Long, request: RecipeCreateUpdateRequest): RecipeDetailDto {
        val user = currentUserService.requireUser()
        val recipe = findRecipeOrThrow(id)
        recipeSecurity.assertCanModify(recipe, user)

        validateIngredients(request.ingredients)
        dagValidator.validate(request.steps)

        val category = categoryRepository.findById(request.categoryId).orElseThrow {
            ResponseStatusException(HttpStatus.BAD_REQUEST, "A megadott kategória nem létezik.")
        }
        val tags = resolveTags(request.tagIds)

        recipe.title = request.title.trim()
        recipe.description = request.description.trim()
        recipe.baseServings = request.baseServings
        recipe.prepTimeMin = request.prepTimeMin
        recipe.cookTimeMin = request.cookTimeMin
        recipe.difficulty = request.difficulty
        recipe.category = category
        recipe.tags.clear()
        recipe.tags.addAll(tags)
        recipe.updatedAt = Instant.now()

        replaceIngredients(recipe, request.ingredients)
        replaceSteps(recipe, request.steps)

        val saved = recipeRepository.saveAndFlush(recipe)
        val starCount = loadStarCounts(listOf(saved.id))[saved.id] ?: 0L
        val starredByMe = saved.id in loadStarredIds(user.id, listOf(saved.id))
        return toDetailDto(saved, starCount, starredByMe)
    }

    @Transactional(readOnly = true)
    fun toplist(page: Int, size: Int): PageResponse<RecipeSummaryDto> =
        search(
            query = null,
            categoryId = null,
            tagIds = null,
            tagMode = TagMatchMode.AND,
            difficulty = null,
            maxTotalTimeMin = null,
            authorId = null,
            starredOnly = false,
            sort = RecipeSort.MOST_STARRED,
            page = page,
            size = size,
        )

    @Transactional(readOnly = true)
    fun recent(page: Int, size: Int): PageResponse<RecipeSummaryDto> =
        search(
            query = null,
            categoryId = null,
            tagIds = null,
            tagMode = TagMatchMode.AND,
            difficulty = null,
            maxTotalTimeMin = null,
            authorId = null,
            starredOnly = false,
            sort = RecipeSort.NEWEST,
            page = page,
            size = size,
        )

    @Transactional(readOnly = true)
    fun random(
        categoryId: Long?,
        difficulty: Difficulty?,
        maxTotalTimeMin: Int?,
        excludeId: Long?,
    ): RecipeDetailDto {
        val baseFilter = RecipeSearchFilter(
            categoryId = categoryId,
            difficulty = difficulty,
            maxTotalTimeMin = maxTotalTimeMin,
            excludeId = excludeId,
            sort = RecipeSort.NEWEST,
        )
        var spec = RecipeSpecifications.matching(baseFilter)
        var count = recipeRepository.count(spec)

        // If excluding the current recipe leaves 0 results, fall back to allowing it.
        if (count == 0L && excludeId != null) {
            spec = RecipeSpecifications.matching(baseFilter.copy(excludeId = null))
            count = recipeRepository.count(spec)
        }
        if (count == 0L) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Nincs a szűrésnek megfelelő recept.")
        }

        val offset = ThreadLocalRandom.current().nextInt(count.toInt())
        val chosen = recipeRepository.findAll(spec, PageRequest.of(offset, 1)).content.firstOrNull()
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Nincs a szűrésnek megfelelő recept.")

        val currentUser = currentUserService.findCurrentUser()
        val starCount = loadStarCounts(listOf(chosen.id))[chosen.id] ?: 0L
        val starredByMe = chosen.id in loadStarredIds(currentUser?.id, listOf(chosen.id))
        return toDetailDto(chosen, starCount, starredByMe)
    }

    @Transactional
    fun star(id: Long): StarStatusResponse {
        val user = currentUserService.requireUser()
        if (!recipeRepository.existsById(id)) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "A recept nem található.")
        }
        val starId = RecipeStarId(userId = user.id, recipeId = id)
        if (!recipeStarRepository.existsById(starId)) {
            recipeStarRepository.saveAndFlush(RecipeStarEntity(id = starId))
        }
        val count = recipeStarRepository.countByIdRecipeId(id)
        return StarStatusResponse(starred = true, starCount = count)
    }

    @Transactional
    fun unstar(id: Long): StarStatusResponse {
        val user = currentUserService.requireUser()
        if (!recipeRepository.existsById(id)) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "A recept nem található.")
        }
        val starId = RecipeStarId(userId = user.id, recipeId = id)
        if (recipeStarRepository.existsById(starId)) {
            recipeStarRepository.deleteById(starId)
            recipeStarRepository.flush()
        }
        val count = recipeStarRepository.countByIdRecipeId(id)
        return StarStatusResponse(starred = false, starCount = count)
    }

    @Transactional
    fun fork(id: Long): RecipeDetailDto {
        val user = currentUserService.requireUser()
        val original = findRecipeOrThrow(id)

        val suffix = " (saját verzió)"
        val maxBaseLength = 120 - suffix.length
        val forkTitle = "${original.title.take(maxBaseLength)}$suffix"

        val now = Instant.now()
        val forkedImage = imageStorageService.copy(original.imageFilename)

        val forkEntity = RecipeEntity(
            title = forkTitle,
            description = original.description,
            baseServings = original.baseServings,
            prepTimeMin = original.prepTimeMin,
            cookTimeMin = original.cookTimeMin,
            difficulty = original.difficulty,
            imageFilename = forkedImage,
            category = original.category,
            author = user,
            forkedFrom = original,
            tags = original.tags.toMutableSet(),
            createdAt = now,
            updatedAt = now,
        )

        val saved = recipeRepository.save(forkEntity)

        val ingredientRequests = original.ingredients
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
            .map { ing ->
                RecipeIngredientRequest(
                    name = ing.name,
                    amount = ing.amount,
                    unit = ing.unit,
                    scalable = ing.scalable,
                    note = ing.note,
                )
            }
        replaceIngredients(saved, ingredientRequests)

        val stepRequests = original.steps
            .sortedBy { it.stepNumber }
            .map { step ->
                RecipeStepRequest(
                    stepNumber = step.stepNumber,
                    title = step.title,
                    description = step.description,
                    durationMin = step.durationMin,
                    dependsOn = step.dependsOn.map { it.stepNumber }.sorted(),
                )
            }
        replaceSteps(saved, stepRequests)

        val persisted = recipeRepository.saveAndFlush(saved)
        return toDetailDto(persisted, starCount = 0L, starredByMe = false)
    }

    @Transactional
    fun delete(id: Long) {
        val user = currentUserService.requireUser()
        val recipe = findRecipeOrThrow(id)
        recipeSecurity.assertCanModify(recipe, user)
        deleteRecipeInternal(recipe)
    }

    @Transactional
    fun deleteRecipeInternal(recipe: RecipeEntity) {
        val id = recipe.id
        val oldImage = recipe.imageFilename

        recipeRepository.clearForkedFromReferences(id)
        recipeRepository.deleteStepDependenciesByRecipeId(id)
        recipeRepository.deleteStarsByRecipeId(id)
        recipe.steps.forEach { it.dependsOn.clear() }
        entityManager.flush()

        recipeRepository.delete(recipe)
        entityManager.flush()

        imageStorageService.delete(oldImage)
    }

    @Transactional
    fun uploadImage(id: Long, file: MultipartFile): RecipeImageResponse {
        val user = currentUserService.requireUser()
        val recipe = findRecipeOrThrow(id)
        recipeSecurity.assertCanModify(recipe, user)

        val newFilename = imageStorageService.store(file)
        val oldFilename = recipe.imageFilename

        recipe.imageFilename = newFilename
        recipe.updatedAt = Instant.now()
        recipeRepository.save(recipe)

        if (oldFilename != null && oldFilename != newFilename) {
            imageStorageService.delete(oldFilename)
        }

        return RecipeImageResponse(imageUrl = imageStorageService.toPublicUrl(newFilename)!!)
    }

    @Transactional
    fun deleteImage(id: Long) {
        val user = currentUserService.requireUser()
        val recipe = findRecipeOrThrow(id)
        recipeSecurity.assertCanModify(recipe, user)

        val oldFilename = recipe.imageFilename ?: return
        recipe.imageFilename = null
        recipe.updatedAt = Instant.now()
        recipeRepository.save(recipe)

        imageStorageService.delete(oldFilename)
    }

    internal fun findRecipeOrThrow(id: Long): RecipeEntity =
        recipeRepository.findById(id).orElseThrow {
            ResponseStatusException(HttpStatus.NOT_FOUND, "A recept nem található.")
        }

    internal fun toSummaryDto(
        recipe: RecipeEntity,
        starCount: Long,
        starredByMe: Boolean,
    ): RecipeSummaryDto =
        RecipeSummaryDto(
            id = recipe.id,
            title = recipe.title,
            description = recipe.description,
            baseServings = recipe.baseServings,
            prepTimeMin = recipe.prepTimeMin,
            cookTimeMin = recipe.cookTimeMin,
            totalTimeMin = recipe.prepTimeMin + recipe.cookTimeMin,
            difficulty = recipe.difficulty,
            imageUrl = imageStorageService.toPublicUrl(recipe.imageFilename),
            category = RecipeCategoryRef(
                id = recipe.category.id,
                name = recipe.category.name,
                slug = recipe.category.slug,
            ),
            tags = recipe.tags
                .sortedWith(HungarianCollator.compareBy { it.name })
                .map { RecipeTagRef(id = it.id, name = it.name, slug = it.slug) },
            author = RecipeAuthorRef(
                id = recipe.author.id,
                username = recipe.author.username,
                displayName = recipe.author.displayName,
            ),
            starCount = starCount,
            starredByMe = starredByMe,
            hasFlowchart = recipe.steps.isNotEmpty(),
            createdAt = recipe.createdAt,
            updatedAt = recipe.updatedAt,
        )

    internal fun toDetailDto(
        recipe: RecipeEntity,
        starCount: Long,
        starredByMe: Boolean,
    ): RecipeDetailDto =
        RecipeDetailDto(
            id = recipe.id,
            title = recipe.title,
            description = recipe.description,
            baseServings = recipe.baseServings,
            prepTimeMin = recipe.prepTimeMin,
            cookTimeMin = recipe.cookTimeMin,
            totalTimeMin = recipe.prepTimeMin + recipe.cookTimeMin,
            difficulty = recipe.difficulty,
            imageUrl = imageStorageService.toPublicUrl(recipe.imageFilename),
            category = RecipeCategoryRef(
                id = recipe.category.id,
                name = recipe.category.name,
                slug = recipe.category.slug,
            ),
            tags = recipe.tags
                .sortedWith(HungarianCollator.compareBy { it.name })
                .map { RecipeTagRef(id = it.id, name = it.name, slug = it.slug) },
            author = RecipeAuthorRef(
                id = recipe.author.id,
                username = recipe.author.username,
                displayName = recipe.author.displayName,
            ),
            forkedFrom = recipe.forkedFrom?.let { orig ->
                ForkedFromRef(
                    id = orig.id,
                    title = orig.title,
                    authorDisplayName = orig.author.displayName,
                )
            },
            starCount = starCount,
            starredByMe = starredByMe,
            ingredients = recipe.ingredients
                .sortedWith(compareBy({ it.sortOrder }, { it.id }))
                .map { ing ->
                    RecipeIngredientDto(
                        id = ing.id,
                        name = ing.name,
                        amount = ing.amount,
                        unit = ing.unit,
                        scalable = ing.scalable,
                        note = ing.note,
                    )
                },
            steps = recipe.steps
                .sortedBy { it.stepNumber }
                .map { step ->
                    RecipeStepDto(
                        stepNumber = step.stepNumber,
                        title = step.title,
                        description = step.description,
                        durationMin = step.durationMin,
                        dependsOn = step.dependsOn.map { it.stepNumber }.sorted(),
                    )
                },
            createdAt = recipe.createdAt,
            updatedAt = recipe.updatedAt,
        )

    private fun validateIngredients(ingredients: List<RecipeIngredientRequest>) {
        for (ing in ingredients) {
            if (ing.scalable && ing.unit != IngredientUnit.IZLES_SZERINT) {
                val amt = ing.amount
                if (amt == null || amt <= BigDecimal.ZERO) {
                    throw ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "A skálázható hozzávalóhoz ('${ing.name}') pozitív mennyiség szükséges.",
                    )
                }
            }
        }
    }

    private fun resolveTags(tagIds: List<Long>): List<TagEntity> {
        val uniqueIds = tagIds.distinct()
        if (uniqueIds.isEmpty()) return emptyList()
        val found = tagRepository.findAllById(uniqueIds)
        if (found.size != uniqueIds.size) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Egy vagy több megadott címke nem létezik.")
        }
        return found
    }

    private fun replaceIngredients(recipe: RecipeEntity, requests: List<RecipeIngredientRequest>) {
        recipe.ingredients.clear()
        entityManager.flush()

        requests.forEachIndexed { index, req ->
            val isScalable = if (req.unit == IngredientUnit.IZLES_SZERINT) false else req.scalable
            recipe.ingredients.add(
                RecipeIngredientEntity(
                    recipe = recipe,
                    sortOrder = index,
                    name = req.name.trim(),
                    amount = req.amount,
                    unit = req.unit,
                    scalable = isScalable,
                    note = req.note?.trim()?.takeIf { it.isNotEmpty() },
                ),
            )
        }
    }

    private fun replaceSteps(recipe: RecipeEntity, requests: List<RecipeStepRequest>) {
        if (recipe.steps.isNotEmpty()) {
            recipeRepository.deleteStepDependenciesByRecipeId(recipe.id)
            recipe.steps.forEach { it.dependsOn.clear() }
            recipe.steps.clear()
            entityManager.flush()
        }

        if (requests.isEmpty()) return

        val byNumber = linkedMapOf<Int, RecipeStepEntity>()
        for (req in requests.sortedBy { it.stepNumber }) {
            val step = RecipeStepEntity(
                recipe = recipe,
                stepNumber = req.stepNumber,
                title = req.title.trim(),
                description = req.description.trim(),
                durationMin = req.durationMin,
            )
            recipe.steps.add(step)
            byNumber[req.stepNumber] = step
        }

        // Flush step rows first so each step receives its DB ID before inserting dependency join rows.
        entityManager.flush()

        for (req in requests) {
            val target = byNumber.getValue(req.stepNumber)
            for (depNumber in req.dependsOn.distinct()) {
                target.dependsOn.add(byNumber.getValue(depNumber))
            }
        }
    }

    private fun loadStarCounts(recipeIds: Collection<Long>): Map<Long, Long> {
        if (recipeIds.isEmpty()) return emptyMap()
        return recipeRepository.countStarsByRecipeIds(recipeIds).associate { row ->
            (row[0] as Number).toLong() to (row[1] as Number).toLong()
        }
    }

    private fun loadStarredIds(userId: Long?, recipeIds: Collection<Long>): Set<Long> {
        if (userId == null || recipeIds.isEmpty()) return emptySet()
        return recipeRepository.findStarredRecipeIds(userId, recipeIds).toSet()
    }
}
