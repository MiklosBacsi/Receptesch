package hu.receptesch.config

import hu.receptesch.recipe.Difficulty
import hu.receptesch.recipe.IngredientUnit
import hu.receptesch.recipe.RecipeEntity
import hu.receptesch.recipe.RecipeIngredientEntity
import hu.receptesch.recipe.RecipeRepository
import hu.receptesch.recipe.RecipeStarEntity
import hu.receptesch.recipe.RecipeStarId
import hu.receptesch.recipe.RecipeStarRepository
import hu.receptesch.recipe.RecipeStepEntity
import hu.receptesch.taxonomy.CategoryRepository
import hu.receptesch.taxonomy.TagRepository
import hu.receptesch.user.Role
import hu.receptesch.user.UserEntity
import hu.receptesch.user.UserRepository
import jakarta.persistence.EntityManager
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.context.annotation.Profile
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal

/**
 * Populates sample Hungarian accounts and recipes when running with `--spring.profiles.active=dev`.
 * Idempotent: skips seeding if any users already exist.
 */
@Component
@Profile("dev")
class DevDataSeeder(
    private val userRepository: UserRepository,
    private val categoryRepository: CategoryRepository,
    private val tagRepository: TagRepository,
    private val recipeRepository: RecipeRepository,
    private val recipeStarRepository: RecipeStarRepository,
    private val passwordEncoder: PasswordEncoder,
    private val entityManager: EntityManager,
) : ApplicationRunner {

    @Transactional
    override fun run(args: ApplicationArguments) {
        if (userRepository.count() > 0L) return

        val admin = userRepository.save(
            UserEntity(
                username = "admin",
                displayName = "Receptesch Admin",
                passwordHash = passwordEncoder.encode("admin1234"),
                role = Role.ADMIN,
                enabled = true,
            ),
        )
        val chef = userRepository.save(
            UserEntity(
                username = "chef",
                displayName = "Kolesz Séf",
                passwordHash = passwordEncoder.encode("chef1234"),
                role = Role.USER,
                enabled = true,
            ),
        )

        val mainCourse = categoryRepository.findBySlug("foetel") ?: return
        val soup = categoryRepository.findBySlug("leves") ?: return
        val fastTag = tagRepository.findBySlug("gyors")
        val cheapTag = tagRepository.findBySlug("olcso")
        val dormTag = tagRepository.findBySlug("kolesz-barat")
        val veganTag = tagRepository.findBySlug("vegan")

        // 1. Carbonara spagetti (parallel DAG)
        val carbonara = recipeRepository.save(
            RecipeEntity(
                title = "Carbonara spagetti",
                description = "Klasszikus római tészta tejszín nélkül, ropogós szalonnával és selymes parmezános tojásszósszal.",
                baseServings = 4,
                prepTimeMin = 10,
                cookTimeMin = 15,
                difficulty = Difficulty.MEDIUM,
                category = mainCourse,
                author = chef,
                tags = listOfNotNull(fastTag, dormTag).toMutableSet(),
            ),
        )
        carbonara.ingredients.addAll(
            listOf(
                RecipeIngredientEntity(recipe = carbonara, sortOrder = 0, name = "Spagetti tészta", amount = BigDecimal("400"), unit = IngredientUnit.G, scalable = true),
                RecipeIngredientEntity(recipe = carbonara, sortOrder = 1, name = "Guanciale vagy bacon", amount = BigDecimal("150"), unit = IngredientUnit.G, scalable = true),
                RecipeIngredientEntity(recipe = carbonara, sortOrder = 2, name = "Tojás", amount = BigDecimal("4"), unit = IngredientUnit.DB, scalable = true),
                RecipeIngredientEntity(recipe = carbonara, sortOrder = 3, name = "Pecorino vagy parmezán", amount = BigDecimal("100"), unit = IngredientUnit.G, scalable = true, note = "finomra reszelve"),
                RecipeIngredientEntity(recipe = carbonara, sortOrder = 4, name = "Frissen őrölt fekete bors", amount = null, unit = IngredientUnit.IZLES_SZERINT, scalable = false),
            ),
        )
        val c1 = RecipeStepEntity(recipe = carbonara, stepNumber = 1, title = "Víz forralása", description = "Tegyél fel egy nagy fazék sós vizet forrni.", durationMin = 8)
        val c2 = RecipeStepEntity(recipe = carbonara, stepNumber = 2, title = "Szalonna pirítása", description = "Közepes lángon süsd ropogósra a felkockázott szalonnát.", durationMin = 6)
        val c3 = RecipeStepEntity(recipe = carbonara, stepNumber = 3, title = "Tojásszósz kikeverése", description = "Keverd össze a tojásokat a reszelt sajttal és bőven borssal.", durationMin = 3)
        val c4 = RecipeStepEntity(recipe = carbonara, stepNumber = 4, title = "Tészta főzése", description = "Főzd a tésztát al dentére, és tegyél félre 1 dl főzővizet.", durationMin = 9)
        val c5 = RecipeStepEntity(recipe = carbonara, stepNumber = 5, title = "Összeforgatás", description = "Tűzről levéve forgasd össze a tésztát, szalonnát, szószt és főzővizet.", durationMin = 2)
        carbonara.steps.addAll(listOf(c1, c2, c3, c4, c5))
        entityManager.flush()
        c4.dependsOn.add(c1)
        c5.dependsOn.addAll(listOf(c2, c3, c4))

        // 2. Paprikás csirke nokedlivel (parallel DAG)
        val paprikas = recipeRepository.save(
            RecipeEntity(
                title = "Paprikás csirke nokedlivel",
                description = "Hagyományos magyar vasárnapi ebéd sűrű tejfölös szafttal és frissen szaggatott nokedlivel.",
                baseServings = 4,
                prepTimeMin = 15,
                cookTimeMin = 40,
                difficulty = Difficulty.MEDIUM,
                category = mainCourse,
                author = admin,
                tags = listOfNotNull(cheapTag).toMutableSet(),
            ),
        )
        paprikas.ingredients.addAll(
            listOf(
                RecipeIngredientEntity(recipe = paprikas, sortOrder = 0, name = "Csirkecomb filé", amount = BigDecimal("800"), unit = IngredientUnit.G, scalable = true),
                RecipeIngredientEntity(recipe = paprikas, sortOrder = 1, name = "Vöröshagyma", amount = BigDecimal("2"), unit = IngredientUnit.DB, scalable = true),
                RecipeIngredientEntity(recipe = paprikas, sortOrder = 2, name = "Fűszerpaprika", amount = BigDecimal("2"), unit = IngredientUnit.EK, scalable = true),
                RecipeIngredientEntity(recipe = paprikas, sortOrder = 3, name = "Tejföl", amount = BigDecimal("200"), unit = IngredientUnit.G, scalable = true),
                RecipeIngredientEntity(recipe = paprikas, sortOrder = 4, name = "Liszt (nokedlihez)", amount = BigDecimal("350"), unit = IngredientUnit.G, scalable = true),
                RecipeIngredientEntity(recipe = paprikas, sortOrder = 5, name = "Só", amount = null, unit = IngredientUnit.IZLES_SZERINT, scalable = false),
            ),
        )
        val p1 = RecipeStepEntity(recipe = paprikas, stepNumber = 1, title = "Pörköltalap készítése", description = "Dinszteld üvegesre a hagymát, húzd le a tűzről, keverd bele a paprikát.", durationMin = 8)
        val p2 = RecipeStepEntity(recipe = paprikas, stepNumber = 2, title = "Csirke párolása", description = "Add hozzá a csirkét, sózd, öntsd fel kevés vízzel és párold puhára.", durationMin = 30)
        val p3 = RecipeStepEntity(recipe = paprikas, stepNumber = 3, title = "Nokedli tészta", description = "Keverd csomómentesre a lisztet, tojást, vizet és sót.", durationMin = 5)
        val p4 = RecipeStepEntity(recipe = paprikas, stepNumber = 4, title = "Nokedli kifőzése", description = "Szaggasd forró sós vízbe, szűrd le, ha feljönnek a felszínre.", durationMin = 10)
        val p5 = RecipeStepEntity(recipe = paprikas, stepNumber = 5, title = "Behabarás és tálalás", description = "Keverd el a tejfölt kevés szafttal, forrald össze a csirkével és tálald a nokedlivel.", durationMin = 5)
        paprikas.steps.addAll(listOf(p1, p2, p3, p4, p5))
        entityManager.flush()
        p2.dependsOn.add(p1)
        p4.dependsOn.add(p3)
        p5.dependsOn.addAll(listOf(p2, p4))

        // 3. Gyors bazsalikomos paradicsomleves
        val tomatoSoup = recipeRepository.save(
            RecipeEntity(
                title = "Gyors bazsalikomos paradicsomleves",
                description = "20 perces kolesz-barát vegán paradicsomleves friss bazsalikommal.",
                baseServings = 4,
                prepTimeMin = 5,
                cookTimeMin = 15,
                difficulty = Difficulty.EASY,
                category = soup,
                author = chef,
                tags = listOfNotNull(veganTag, fastTag, cheapTag, dormTag).toMutableSet(),
            ),
        )
        tomatoSoup.ingredients.addAll(
            listOf(
                RecipeIngredientEntity(recipe = tomatoSoup, sortOrder = 0, name = "Passzírozott paradicsom", amount = BigDecimal("700"), unit = IngredientUnit.ML, scalable = true),
                RecipeIngredientEntity(recipe = tomatoSoup, sortOrder = 1, name = "Zöldségalaplé", amount = BigDecimal("500"), unit = IngredientUnit.ML, scalable = true),
                RecipeIngredientEntity(recipe = tomatoSoup, sortOrder = 2, name = "Fokhagyma", amount = BigDecimal("2"), unit = IngredientUnit.DB, scalable = true, note = "gerezd"),
                RecipeIngredientEntity(recipe = tomatoSoup, sortOrder = 3, name = "Friss bazsalikom", amount = BigDecimal("1"), unit = IngredientUnit.CSOMAG, scalable = false),
            ),
        )

        recipeRepository.saveAllAndFlush(listOf(carbonara, paprikas, tomatoSoup))

        recipeStarRepository.saveAll(
            listOf(
                RecipeStarEntity(RecipeStarId(userId = admin.id, recipeId = carbonara.id)),
                RecipeStarEntity(RecipeStarId(userId = chef.id, recipeId = carbonara.id)),
                RecipeStarEntity(RecipeStarId(userId = chef.id, recipeId = paprikas.id)),
            ),
        )
    }
}
