package hu.receptesch.config

import hu.receptesch.recipe.RecipeRepository
import hu.receptesch.recipe.RecipeStarRepository
import hu.receptesch.user.UserRepository
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@SpringBootTest
@ActiveProfiles("dev")
class DevDataSeederTest {

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var recipeRepository: RecipeRepository

    @Autowired
    private lateinit var recipeStarRepository: RecipeStarRepository

    @Test
    fun `dev profile seeds 10 users and at least 100 recipes with stars`() {
        assertEquals(10L, userRepository.count())
        assertTrue(recipeRepository.count() >= 100L, "Expected >= 100 recipes, got ${recipeRepository.count()}")
        assertTrue(recipeStarRepository.count() > 100L, "Expected stars to be seeded")
    }
}
