package hu.receptesch.recipe

import hu.receptesch.taxonomy.TagEntity
import jakarta.persistence.criteria.Predicate
import org.springframework.data.jpa.domain.Specification

data class RecipeSearchFilter(
    val query: String? = null,
    val categoryId: Long? = null,
    val tagIds: List<Long> = emptyList(),
    val tagMode: TagMatchMode = TagMatchMode.AND,
    val difficulty: Difficulty? = null,
    val maxTotalTimeMin: Int? = null,
    val authorId: Long? = null,
    val starredByUserId: Long? = null,
    val excludeId: Long? = null,
    val sort: RecipeSort = RecipeSort.NEWEST,
)

object RecipeSpecifications {

    fun matching(filter: RecipeSearchFilter): Specification<RecipeEntity> =
        Specification { root, query, cb ->
            val predicates = mutableListOf<Predicate>()

            filter.query?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
                val pattern = "%${raw.lowercase()}%"
                val titleMatch = cb.like(cb.lower(root.get("title")), pattern)
                val descMatch = cb.like(cb.lower(root.get("description")), pattern)

                val ingredientSubquery = query.subquery(Long::class.java)
                val ingRoot = ingredientSubquery.from(RecipeIngredientEntity::class.java)
                ingredientSubquery.select(cb.literal(1L)).where(
                    cb.equal(ingRoot.get<RecipeEntity>("recipe"), root),
                    cb.like(cb.lower(ingRoot.get("name")), pattern),
                )
                predicates += cb.or(titleMatch, descMatch, cb.exists(ingredientSubquery))
            }

            filter.categoryId?.let { catId ->
                predicates += cb.equal(root.get<Any>("category").get<Long>("id"), catId)
            }

            val distinctTagIds = filter.tagIds.distinct()
            if (distinctTagIds.isNotEmpty()) {
                when (filter.tagMode) {
                    TagMatchMode.OR -> {
                        val tagSubquery = query.subquery(Long::class.java)
                        val subRecipe = tagSubquery.correlate(root)
                        val joinedTag = subRecipe.join<RecipeEntity, TagEntity>("tags")
                        tagSubquery.select(cb.literal(1L)).where(joinedTag.get<Long>("id").`in`(distinctTagIds))
                        predicates += cb.exists(tagSubquery)
                    }

                    TagMatchMode.AND -> {
                        for (tagId in distinctTagIds) {
                            val tagSubquery = query.subquery(Long::class.java)
                            val subRecipe = tagSubquery.correlate(root)
                            val joinedTag = subRecipe.join<RecipeEntity, TagEntity>("tags")
                            tagSubquery.select(cb.literal(1L)).where(cb.equal(joinedTag.get<Long>("id"), tagId))
                            predicates += cb.exists(tagSubquery)
                        }
                    }
                }
            }

            filter.difficulty?.let { diff ->
                predicates += cb.equal(root.get<Difficulty>("difficulty"), diff)
            }

            filter.maxTotalTimeMin?.let { maxTime ->
                val totalExpr = cb.sum(root.get<Int>("prepTimeMin"), root.get<Int>("cookTimeMin"))
                predicates += cb.lessThanOrEqualTo(totalExpr, maxTime)
            }

            filter.authorId?.let { authorId ->
                predicates += cb.equal(root.get<Any>("author").get<Long>("id"), authorId)
            }

            filter.starredByUserId?.let { userId ->
                val starSubquery = query.subquery(Long::class.java)
                val starRoot = starSubquery.from(RecipeStarEntity::class.java)
                starSubquery.select(cb.literal(1L)).where(
                    cb.equal(starRoot.get<RecipeStarId>("id").get<Long>("recipeId"), root.get<Long>("id")),
                    cb.equal(starRoot.get<RecipeStarId>("id").get<Long>("userId"), userId),
                )
                predicates += cb.exists(starSubquery)
            }

            filter.excludeId?.let { excluded ->
                predicates += cb.notEqual(root.get<Long>("id"), excluded)
            }

            val isCountQuery = query.resultType == Long::class.java || query.resultType == Long::class.javaObjectType
            if (!isCountQuery) {
                when (filter.sort) {
                    RecipeSort.NEWEST -> query.orderBy(
                        cb.desc(root.get<Any>("createdAt")),
                        cb.desc(root.get<Long>("id")),
                    )

                    RecipeSort.FASTEST -> {
                        val totalExpr = cb.sum(root.get<Int>("prepTimeMin"), root.get<Int>("cookTimeMin"))
                        query.orderBy(
                            cb.asc(totalExpr),
                            cb.desc(root.get<Any>("createdAt")),
                        )
                    }

                    RecipeSort.TITLE_ASC -> query.orderBy(
                        cb.asc(cb.lower(root.get("title"))),
                        cb.desc(root.get<Long>("id")),
                    )

                    RecipeSort.MOST_STARRED -> {
                        val starCountSubquery = query.subquery(Long::class.java)
                        val starRoot = starCountSubquery.from(RecipeStarEntity::class.java)
                        starCountSubquery.select(cb.count(starRoot)).where(
                            cb.equal(starRoot.get<RecipeStarId>("id").get<Long>("recipeId"), root.get<Long>("id")),
                        )
                        query.orderBy(
                            cb.desc(starCountSubquery),
                            cb.desc(root.get<Any>("createdAt")),
                        )
                    }
                }
            }

            cb.and(*predicates.toTypedArray())
        }
}
