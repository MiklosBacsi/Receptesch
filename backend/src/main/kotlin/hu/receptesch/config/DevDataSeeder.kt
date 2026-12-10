package hu.receptesch.config

import hu.receptesch.recipe.DagValidator
import hu.receptesch.recipe.Difficulty
import hu.receptesch.recipe.IngredientUnit
import hu.receptesch.recipe.RecipeEntity
import hu.receptesch.recipe.RecipeIngredientEntity
import hu.receptesch.recipe.RecipeRepository
import hu.receptesch.recipe.RecipeStarEntity
import hu.receptesch.recipe.RecipeStarId
import hu.receptesch.recipe.RecipeStarRepository
import hu.receptesch.recipe.RecipeStepEntity
import hu.receptesch.recipe.RecipeStepRequest
import hu.receptesch.taxonomy.CategoryEntity
import hu.receptesch.taxonomy.CategoryRepository
import hu.receptesch.taxonomy.TagEntity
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
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.random.Random

/**
 * Populates 10 Hungarian users and 100 diverse recipes (with ingredients, DAG flowcharts,
 * stars, and forks) when running with `--spring.profiles.active=dev`.
 *
 * Idempotent: creates missing seed users and tops up missing recipes without duplicating existing data.
 */
@Component
@Profile("dev")
class DevDataSeeder(
    private val userRepository: UserRepository,
    private val categoryRepository: CategoryRepository,
    private val tagRepository: TagRepository,
    private val recipeRepository: RecipeRepository,
    private val recipeStarRepository: RecipeStarRepository,
    private val dagValidator: DagValidator,
    private val passwordEncoder: PasswordEncoder,
    private val entityManager: EntityManager,
) : ApplicationRunner {

    private data class SeedUserSpec(
        val username: String,
        val displayName: String,
        val password: String,
        val role: Role,
    )

    private data class SeedIngredient(
        val name: String,
        val amount: String?,
        val unit: IngredientUnit,
        val scalable: Boolean = amount != null && unit != IngredientUnit.IZLES_SZERINT,
        val note: String? = null,
    )

    private data class SeedStep(
        val stepNumber: Int,
        val title: String,
        val description: String,
        val durationMin: Int,
        val dependsOn: List<Int> = emptyList(),
    )

    private data class SeedRecipeSpec(
        val title: String,
        val description: String,
        val categorySlug: String,
        val difficulty: Difficulty,
        val baseServings: Int,
        val prepTimeMin: Int,
        val cookTimeMin: Int,
        val tagSlugs: List<String>,
        val ingredients: List<SeedIngredient>,
        val steps: List<SeedStep>,
        val forkOfTitle: String? = null,
    )

    @Transactional
    override fun run(args: ApplicationArguments) {
        val users = ensureSeedUsers()
        if (recipeRepository.count() >= 100L) return

        val categoriesBySlug = categoryRepository.findAll().associateBy { it.slug }
        val tagsBySlug = tagRepository.findAll().associateBy { it.slug }
        val existingTitles = recipeRepository.findAll().map { it.title.lowercase() }.toMutableSet()

        val specs = buildHundredRecipes()
        val savedByTitle = linkedMapOf<String, RecipeEntity>()
        recipeRepository.findAll().forEach { savedByTitle[it.title] = it }

        val rng = Random(42)
        val now = Instant.now()
        val newlyCreated = mutableListOf<RecipeEntity>()

        specs.forEachIndexed { index, spec ->
            if (spec.title.lowercase() in existingTitles) return@forEachIndexed

            val category: CategoryEntity = categoriesBySlug[spec.categorySlug]
                ?: categoriesBySlug["egyeb"]
                ?: return@forEachIndexed

            val author = users[index % users.size]
            val tags: MutableSet<TagEntity> = spec.tagSlugs
                .mapNotNull { tagsBySlug[it] }
                .toMutableSet()

            // Stagger creation dates over the last 60 days so "Legfrissebbek" has a realistic timeline
            val createdAt = now.minus((specs.size - index).toLong() * 14, ChronoUnit.HOURS)
            val forkedFrom = spec.forkOfTitle?.let { savedByTitle[it] }

            val recipe = recipeRepository.save(
                RecipeEntity(
                    title = spec.title,
                    description = spec.description,
                    baseServings = spec.baseServings,
                    prepTimeMin = spec.prepTimeMin,
                    cookTimeMin = spec.cookTimeMin,
                    difficulty = spec.difficulty,
                    category = category,
                    author = author,
                    forkedFrom = forkedFrom,
                    tags = tags,
                    createdAt = createdAt,
                    updatedAt = createdAt,
                ),
            )

            spec.ingredients.forEachIndexed { i, ing ->
                recipe.ingredients.add(
                    RecipeIngredientEntity(
                        recipe = recipe,
                        sortOrder = i,
                        name = ing.name,
                        amount = ing.amount?.let { BigDecimal(it) },
                        unit = ing.unit,
                        scalable = ing.scalable,
                        note = ing.note,
                    ),
                )
            }

            if (spec.steps.isNotEmpty()) {
                dagValidator.validate(
                    spec.steps.map {
                        RecipeStepRequest(
                            stepNumber = it.stepNumber,
                            title = it.title,
                            description = it.description,
                            durationMin = it.durationMin,
                            dependsOn = it.dependsOn,
                        )
                    },
                )

                val stepMap = linkedMapOf<Int, RecipeStepEntity>()
                for (s in spec.steps) {
                    val entity = RecipeStepEntity(
                        recipe = recipe,
                        stepNumber = s.stepNumber,
                        title = s.title,
                        description = s.description,
                        durationMin = s.durationMin,
                    )
                    recipe.steps.add(entity)
                    stepMap[s.stepNumber] = entity
                }
                entityManager.flush()

                for (s in spec.steps) {
                    val target = stepMap.getValue(s.stepNumber)
                    s.dependsOn.forEach { depNum ->
                        target.dependsOn.add(stepMap.getValue(depNum))
                    }
                }
            }

            savedByTitle[recipe.title] = recipe
            existingTitles += recipe.title.lowercase()
            newlyCreated += recipe
        }

        recipeRepository.flush()

        // Generate varied stars across the 10 users so Toplista has a lively ranking
        val starsToSave = mutableListOf<RecipeStarEntity>()
        newlyCreated.forEachIndexed { idx, recipe ->
            val desiredStars = when {
                idx < 8 -> rng.nextInt(6, users.size + 1)
                idx < 30 -> rng.nextInt(3, 7)
                idx < 70 -> rng.nextInt(1, 5)
                else -> rng.nextInt(0, 3)
            }
            val voters = users.shuffled(rng).take(desiredStars)
            for (voter in voters) {
                val starId = RecipeStarId(userId = voter.id, recipeId = recipe.id)
                if (!recipeStarRepository.existsById(starId)) {
                    starsToSave += RecipeStarEntity(id = starId)
                }
            }
        }
        if (starsToSave.isNotEmpty()) {
            recipeStarRepository.saveAll(starsToSave)
        }
    }

    private fun ensureSeedUsers(): List<UserEntity> {
        val specs = listOf(
            SeedUserSpec("admin", "Receptesch Admin", "admin1234", Role.ADMIN),
            SeedUserSpec("marcsi_admin", "Kovács Marcsi", "admin1234", Role.ADMIN),
            SeedUserSpec("chef", "Kolesz Séf", "chef1234", Role.USER),
            SeedUserSpec("bela", "Szabó Béla", "chef1234", Role.USER),
            SeedUserSpec("anna", "Tóth Anna", "chef1234", Role.USER),
            SeedUserSpec("gabor", "Nagy Gábor", "chef1234", Role.USER),
            SeedUserSpec("eszter", "Varga Eszter", "chef1234", Role.USER),
            SeedUserSpec("dani", "Kiss Dániel", "chef1234", Role.USER),
            SeedUserSpec("kata", "Horváth Kata", "chef1234", Role.USER),
            SeedUserSpec("peti", "Molnár Péter", "chef1234", Role.USER),
        )

        return specs.map { spec ->
            userRepository.findByUsernameIgnoreCase(spec.username)
                ?: userRepository.save(
                    UserEntity(
                        username = spec.username,
                        displayName = spec.displayName,
                        passwordHash = passwordEncoder.encode(spec.password),
                        role = spec.role,
                        enabled = true,
                    ),
                )
        }
    }

    private fun buildHundredRecipes(): List<SeedRecipeSpec> {
        val featured = listOf(
            SeedRecipeSpec(
                title = "Carbonara spagetti",
                description = "Klasszikus római tészta tejszín nélkül, ropogós szalonnával és selymes parmezános tojásszósszal.",
                categorySlug = "foetel",
                difficulty = Difficulty.MEDIUM,
                baseServings = 4,
                prepTimeMin = 10,
                cookTimeMin = 15,
                tagSlugs = listOf("gyors", "kolesz-barat"),
                ingredients = listOf(
                    SeedIngredient("Spagetti tészta", "400", IngredientUnit.G),
                    SeedIngredient("Guanciale vagy bacon", "150", IngredientUnit.G),
                    SeedIngredient("Tojás", "4", IngredientUnit.DB),
                    SeedIngredient("Pecorino vagy parmezán", "100", IngredientUnit.G, note = "finomra reszelve"),
                    SeedIngredient("Frissen őrölt fekete bors", null, IngredientUnit.IZLES_SZERINT),
                ),
                steps = listOf(
                    SeedStep(1, "Víz forralása", "Tegyél fel egy nagy fazék sós vizet forrni.", 8),
                    SeedStep(2, "Szalonna pirítása", "Közepes lángon süsd ropogósra a felkockázott szalonnát.", 6),
                    SeedStep(3, "Tojásszósz kikeverése", "Keverd össze a tojásokat a reszelt sajttal és bőven borssal.", 3),
                    SeedStep(4, "Tészta főzése", "Főzd a tésztát al dentére, és tegyél félre 1 dl főzővizet.", 9, listOf(1)),
                    SeedStep(5, "Összeforgatás", "Tűzről levéve forgasd össze a tésztát, szalonnát, szószt és főzővizet.", 2, listOf(2, 3, 4)),
                ),
            ),
            SeedRecipeSpec(
                title = "Paprikás csirke nokedlivel",
                description = "Hagyományos magyar vasárnapi ebéd sűrű tejfölös szafttal és frissen szaggatott nokedlivel.",
                categorySlug = "foetel",
                difficulty = Difficulty.MEDIUM,
                baseServings = 4,
                prepTimeMin = 15,
                cookTimeMin = 40,
                tagSlugs = listOf("olcso"),
                ingredients = listOf(
                    SeedIngredient("Csirkecomb filé", "800", IngredientUnit.G),
                    SeedIngredient("Vöröshagyma", "2", IngredientUnit.DB),
                    SeedIngredient("Fűszerpaprika", "2", IngredientUnit.EK),
                    SeedIngredient("Tejföl", "200", IngredientUnit.G),
                    SeedIngredient("Liszt (nokedlihez)", "350", IngredientUnit.G),
                    SeedIngredient("Só", null, IngredientUnit.IZLES_SZERINT),
                ),
                steps = listOf(
                    SeedStep(1, "Pörköltalap készítése", "Dinszteld üvegesre a hagymát, húzd le a tűzről, keverd bele a paprikát.", 8),
                    SeedStep(2, "Csirke párolása", "Add hozzá a csirkét, sózd, öntsd fel kevés vízzel és párold puhára.", 30, listOf(1)),
                    SeedStep(3, "Nokedli tészta", "Keverd csomómentesre a lisztet, tojást, vizet és sót.", 5),
                    SeedStep(4, "Nokedli kifőzése", "Szaggasd forró sós vízbe, szűrd le, ha feljönnek a felszínre.", 10, listOf(3)),
                    SeedStep(5, "Behabarás és tálalás", "Keverd el a tejfölt kevés szafttal, forrald össze a csirkével és tálald a nokedlivel.", 5, listOf(2, 4)),
                ),
            ),
            SeedRecipeSpec(
                title = "Gyors bazsalikomos paradicsomleves",
                description = "20 perces kolesz-barát vegán paradicsomleves friss bazsalikommal.",
                categorySlug = "leves",
                difficulty = Difficulty.EASY,
                baseServings = 4,
                prepTimeMin = 5,
                cookTimeMin = 15,
                tagSlugs = listOf("vegan", "gyors", "olcso", "kolesz-barat"),
                ingredients = listOf(
                    SeedIngredient("Passzírozott paradicsom", "700", IngredientUnit.ML),
                    SeedIngredient("Zöldségalaplé", "500", IngredientUnit.ML),
                    SeedIngredient("Fokhagyma", "2", IngredientUnit.DB, note = "gerezd"),
                    SeedIngredient("Friss bazsalikom", "1", IngredientUnit.CSOMAG, scalable = false),
                ),
                steps = listOf(
                    SeedStep(1, "Fokhagyma pirítása", "Kevés olívaolajon futtasd meg a finomra vágott fokhagymát.", 2),
                    SeedStep(2, "Leves összefőzése", "Öntsd fel a paradicsommal és az alaplével, főzd 12 percig.", 12, listOf(1)),
                    SeedStep(3, "Turmixolás és tálalás", "Szórd bele a friss bazsalikomot és botmixerrel krémesítsd.", 2, listOf(2)),
                ),
            ),
            SeedRecipeSpec(
                title = "Alföldi gulyásleves csipetkével",
                description = "Gazdag, fűszeres marhagulyás zöldségekkel és házi csipetkével.",
                categorySlug = "leves",
                difficulty = Difficulty.HARD,
                baseServings = 6,
                prepTimeMin = 25,
                cookTimeMin = 95,
                tagSlugs = listOf("laktozmentes"),
                ingredients = listOf(
                    SeedIngredient("Marhalábszár", "800", IngredientUnit.G),
                    SeedIngredient("Burgonya", "600", IngredientUnit.G),
                    SeedIngredient("Sárgarépa", "250", IngredientUnit.G),
                    SeedIngredient("Vöröshagyma", "2", IngredientUnit.DB),
                    SeedIngredient("Édes fűszerpaprika", "2", IngredientUnit.EK),
                    SeedIngredient("Köménymag", "1", IngredientUnit.TK),
                ),
                steps = listOf(
                    SeedStep(1, "Zöldségek felvágása", "Kockázd fel a hagymát, répát, fehérrépát és burgonyát.", 15),
                    SeedStep(2, "Marhapörkölt alap", "Pirítsd meg a hagymát, add hozzá a paprikát és a húst, majd párold.", 60, listOf(1)),
                    SeedStep(3, "Csipetke gyúrása", "Gyúrj kemény tésztát lisztből és tojásból, majd csipkedd meg.", 10),
                    SeedStep(4, "Zöldségek főzése", "Öntsd fel vízzel, add hozzá a gyökérzöldségeket és a krumplit.", 25, listOf(2)),
                    SeedStep(5, "Csipetke kifőzése", "Az utolsó 8 percben főzd bele a csipetkét a levesbe.", 8, listOf(3, 4)),
                ),
            ),
            SeedRecipeSpec(
                title = "Lasagne bolognese",
                description = "Rétegzett olasz rakott tészta gazdag paradicsomos raguval és selymes besamel mártással.",
                categorySlug = "foetel",
                difficulty = Difficulty.HARD,
                baseServings = 6,
                prepTimeMin = 30,
                cookTimeMin = 60,
                tagSlugs = listOf("csipos"),
                ingredients = listOf(
                    SeedIngredient("Darált marhahús", "600", IngredientUnit.G),
                    SeedIngredient("Lasagne tésztalap", "250", IngredientUnit.G),
                    SeedIngredient("Passzírozott paradicsom", "500", IngredientUnit.ML),
                    SeedIngredient("Tej", "600", IngredientUnit.ML),
                    SeedIngredient("Vaj", "50", IngredientUnit.G),
                    SeedIngredient("Reszelt sajt", "200", IngredientUnit.G),
                ),
                steps = listOf(
                    SeedStep(1, "Bolognai ragu főzése", "Pirítsd le a darált húst zöldségekkel és főzd össze paradicsommal.", 30),
                    SeedStep(2, "Besamel készítése", "Készíts világos vajas rántást, majd főzd sűrűre tejjel és szerecsendióval.", 12),
                    SeedStep(3, "Rétegezés tepsiben", "Váltakozva rétegezd a ragut, tésztalapot és besamelt, tetejére sajtot.", 10, listOf(1, 2)),
                    SeedStep(4, "Sütés sütőben", "180 °C-on süsd aranybarnára 35 perc alatt, majd pihentesd.", 35, listOf(3)),
                ),
            ),
            SeedRecipeSpec(
                title = "Klasszikus olasz tiramisu",
                description = "Krémes mascarponés desszert kávéba áztatott babapiskótával és holland kakaóporral.",
                categorySlug = "desszert",
                difficulty = Difficulty.MEDIUM,
                baseServings = 6,
                prepTimeMin = 25,
                cookTimeMin = 0,
                tagSlugs = listOf("vegetarianus"),
                ingredients = listOf(
                    SeedIngredient("Mascarpone", "500", IngredientUnit.G),
                    SeedIngredient("Babapiskóta", "300", IngredientUnit.G),
                    SeedIngredient("Erős eszpresszó kávé", "3", IngredientUnit.DL),
                    SeedIngredient("Tojás", "4", IngredientUnit.DB),
                    SeedIngredient("Porcukor", "100", IngredientUnit.G),
                    SeedIngredient("Cukrozatlan kakaópor", "2", IngredientUnit.EK),
                ),
                steps = listOf(
                    SeedStep(1, "Kávé lefőzése és hűtése", "Főzz erős eszpresszót és hagyd teljesen kihűlni.", 10),
                    SeedStep(2, "Mascarpone krém", "Habosítsd ki a tojássárgáját cukorral, keverd bele a mascarponét és a felvert fehérjét.", 12),
                    SeedStep(3, "Rétegezés és hűtés", "Mártsd a piskótát a kávéba, rétegezd a krémmel, szórd meg kakaóval és hűtsd.", 10, listOf(1, 2)),
                ),
            ),
            SeedRecipeSpec(
                title = "Koleszos csípős carbonara (saját verzió)",
                description = "Chilivel és fokhagymával megbolondított, pénztárcabarát kollégiumi változat.",
                categorySlug = "foetel",
                difficulty = Difficulty.EASY,
                baseServings = 2,
                prepTimeMin = 5,
                cookTimeMin = 12,
                tagSlugs = listOf("gyors", "olcso", "csipos", "kolesz-barat"),
                ingredients = listOf(
                    SeedIngredient("Spagetti tészta", "250", IngredientUnit.G),
                    SeedIngredient("Füstölt bacon", "100", IngredientUnit.G),
                    SeedIngredient("Tojás", "2", IngredientUnit.DB),
                    SeedIngredient("Trappista sajt", "80", IngredientUnit.G),
                    SeedIngredient("Chilipor", "1", IngredientUnit.CSIPET, scalable = false),
                ),
                steps = listOf(
                    SeedStep(1, "Tészta főzése", "Főzd ki a spagettit sós vízben.", 10),
                    SeedStep(2, "Bacon és chili pirítása", "Pirítsd meg a bacont csipet chilivel.", 5),
                    SeedStep(3, "Összekeverés", "Keverd össze a forró tésztát a tojásos-sajtos keverékkel és baconnel.", 2, listOf(1, 2)),
                ),
                forkOfTitle = "Carbonara spagetti",
            ),
        )

        // Compact catalog of 93 additional authentic Hungarian recipes across all categories -> 100 total
        val catalogEntries: List<CatalogRow> = listOf(
            // --- LEVESEK (12) ---
            CatalogRow("Húsleves gazdagon", "Aranyszínű, lassan gyöngyöző vasárnapi tyúkhúsleves zöldségekkel.", "leves", Difficulty.MEDIUM, 6, 20, 120, listOf("glutenmentes", "laktozmentes"), "Csirkeaprólék:800:G|Sárgarépa:300:G|Zellergumó:150:G|Cérnametélt:100:G"),
            CatalogRow("Sütőtökkrémleves gyömbérrel", "Selymes sült sütőtök krémleves pirított tökmaggal.", "leves", Difficulty.EASY, 4, 15, 35, listOf("vegan", "glutenmentes", "egeszseges"), "Sütőtök:900:G|Vöröshagyma:1:DB|Kókusztej:200:ML|Friss gyömbér:15:G"),
            CatalogRow("Jókai bableves", "Tartalmas füstölt csülkös bableves tejfölös habarással.", "leves", Difficulty.HARD, 6, 25, 90, listOf("olcso"), "Száraz tarkabab:400:G|Füstölt csülök:600:G|Sárgarépa:200:G|Tejföl:150:G"),
            CatalogRow("Hideg meggyleves", "Frissítő nyári fahéjas-szegfűszeges meggyleves tejszínnel.", "leves", Difficulty.EASY, 4, 10, 15, listOf("vegetarianus", "gyors"), "Magozott meggy:500:G|Tejszín:200:ML|Cukor:80:G|Őrölt fahéj:1:TK"),
            CatalogRow("Fokhagymakrémleves cipóban", "Intenzív fokhagymakrémleves ropogós pirított kenyérkockákkal.", "leves", Difficulty.EASY, 4, 10, 20, listOf("vegetarianus", "gyors", "olcso"), "Fokhagyma:10:DB|Tejszín:200:ML|Zöldségalaplé:800:ML|Reszelt sajt:100:G"),
            CatalogRow("Tárkonyos csirkeraguleves", "Citromos-tárkonyos tejszínes raguleves zöldborsóval és gombával.", "leves", Difficulty.MEDIUM, 4, 15, 35, listOf("egeszseges"), "Csirkemell:400:G|Zöldborsó:150:G|Csiperkegomba:150:G|Tejszín:200:ML"),
            CatalogRow("Vöröslencse-krémleves curryvel", "Fűszeres, tápláló vöröslencseleves lime-mal és korianderrel.", "leves", Difficulty.EASY, 4, 10, 20, listOf("vegan", "glutenmentes", "gyors", "olcso", "egeszseges"), "Vöröslencse:300:G|Vöröshagyma:1:DB|Curry fűszerkeverék:1:EK|Zöldségalaplé:1:L"),
            CatalogRow("Brokkolikrémleves cheddarral", "Krémes zöld brokkolileves olvadó cheddar sajttal.", "leves", Difficulty.EASY, 4, 10, 20, listOf("vegetarianus", "glutenmentes", "gyors"), "Brokkoli:500:G|Burgonya:200:G|Cheddar sajt:120:G|Tejszín:150:ML"),
            CatalogRow("Halászlé szegedi módra", "Passzírozott pontyhalászlé jó magyar fűszerpaprikával.", "leves", Difficulty.HARD, 6, 30, 60, listOf("glutenmentes", "laktozmentes", "csipos"), "Ponty:1.5:KG|Vöröshagyma:3:DB|Fűszerpaprika:3:EK|Erős paprika:1:DB"),
            CatalogRow("Gombakrémleves kakukkfűvel", "Illatos erdei- és csiperkegomba krémleves krutonnal.", "leves", Difficulty.EASY, 4, 10, 25, listOf("vegetarianus", "olcso"), "Csiperkegomba:500:G|Vöröshagyma:1:DB|Tejszín:200:ML|Vaj:40:G"),
            CatalogRow("Frankfurti leves", "Klasszikus kelkáposztás-virslis leves majorannával.", "leves", Difficulty.EASY, 4, 10, 25, listOf("olcso", "kolesz-barat"), "Kelkáposzta:400:G|Virsli:300:G|Burgonya:300:G|Tejföl:150:G"),
            CatalogRow("Thai kókusztejes csirkeleves", "Tom Kha ihletésű pikáns leves lime-mal és gombával.", "leves", Difficulty.MEDIUM, 4, 15, 20, listOf("glutenmentes", "laktozmentes", "csipos", "gyors"), "Csirkemell:350:G|Kókusztej:400:ML|Csiperkegomba:150:G|Lime:1:DB"),

            // --- FŐÉTELEK (24) ---
            CatalogRow("Rakott krumpli kolbásszal", "Tejfölös, főtt tojásos, füstölt kolbászos magyar klasszikus.", "foetel", Difficulty.EASY, 6, 20, 50, listOf("glutenmentes", "olcso"), "Burgonya:1.2:KG|Tojás:6:DB|Füstölt kolbász:250:G|Tejföl:450:G"),
            CatalogRow("Lecsó kolbásszal", "Szaftos nyári paprika-paradicsom lecsó tojással vagy kolbásszal.", "foetel", Difficulty.EASY, 4, 15, 25, listOf("glutenmentes", "laktozmentes", "gyors", "olcso", "kolesz-barat"), "TV paprika:800:G|Paradicsom:400:G|Vöröshagyma:2:DB|Kolbász:200:G"),
            CatalogRow("Töltött káposzta", "Savanyú káposztalevélbe göngyölt fűszeres rizses darált hús füstölt hússal.", "foetel", Difficulty.HARD, 8, 45, 90, listOf("glutenmentes"), "Darált sertéshús:800:G|Savanyú káposzta:1:KG|Rizs:150:G|Tejföl:200:G"),
            CatalogRow("Brassói aprópecsenye", "Fokhagymás sertésszűz ropogós sült krumplival és borsóval.", "foetel", Difficulty.MEDIUM, 4, 15, 30, listOf("glutenmentes", "laktozmentes"), "Sertéscomb:600:G|Burgonya:800:G|Fokhagyma:5:DB|Zöldborsó:150:G"),
            CatalogRow("Rántott csirkemell krumplipürével", "Ropogós bundájú rántott hús vajas burgonyapürével.", "foetel", Difficulty.MEDIUM, 4, 20, 25, listOf("olcso"), "Csirkemell:600:G|Zsemlemorzsa:200:G|Burgonya:800:G|Tojás:2:DB"),
            CatalogRow("Túrós csusza pörccel", "Tejfölös-túrós főtt tészta ropogósra sütött szalonnapörccel.", "foetel", Difficulty.EASY, 4, 5, 15, listOf("gyors", "olcso", "kolesz-barat"), "Csuszatészta:400:G|Tehéntúró:350:G|Tejföl:300:G|Füstölt szalonna:150:G"),
            CatalogRow("Chili con carne", "Sűrű, fűszeres mexikói marharagu vörösbabbal és kukoricával.", "foetel", Difficulty.MEDIUM, 4, 15, 40, listOf("glutenmentes", "laktozmentes", "csipos", "kolesz-barat"), "Darált marhahús:500:G|Vörösbab konzerv:400:G|Kukorica:200:G|Hámozott paradicsom:400:G"),
            CatalogRow("Chili sin carne", "Húsmentes, fehérjedús vöröslencsés-babos vegán chili.", "foetel", Difficulty.EASY, 4, 10, 30, listOf("vegan", "glutenmentes", "laktozmentes", "csipos", "olcso", "egeszseges"), "Vörösbab konzerv:400:G|Vöröslencse:200:G|Hámozott paradicsom:400:G|Kukorica:150:G"),
            CatalogRow("Csirkés tikka masala", "Illatos, paradicsomos-joghurtos indiai fűszeres csirkeragu basmati rizzsel.", "foetel", Difficulty.MEDIUM, 4, 20, 35, listOf("glutenmentes", "csipos"), "Csirkemell:600:G|Natúr joghurt:150:G|Passzírozott paradicsom:400:ML|Garam masala:2:TK"),
            CatalogRow("Spenótos-ricottás cannelloni", "Sütőben összesütött töltött olasz tésztacsövek paradicsomszószban.", "foetel", Difficulty.MEDIUM, 4, 25, 35, listOf("vegetarianus"), "Cannelloni tészta:250:G|Friss spenót:300:G|Ricotta:250:G|Paradicsomszósz:400:ML"),
            CatalogRow("Csicseriborsó curry kókusztejjel", "Gyors, krémes vegán curry spenóttal és párolt rizzsel.", "foetel", Difficulty.EASY, 4, 10, 20, listOf("vegan", "glutenmentes", "laktozmentes", "gyors", "olcso", "egeszseges"), "Csicseriborsó konzerv:480:G|Kókusztej:400:ML|Paradicsompüré:2:EK|Curry por:2:TK"),
            CatalogRow("Marhapörkölt galuskával", "Sűrű, vörösboros pörkölt omlós marhalábszárból.", "foetel", Difficulty.HARD, 6, 20, 120, listOf("laktozmentes"), "Marhalábszár:1:KG|Vöröshagyma:3:DB|Száraz vörösbor:1.5:DL|Fűszerpaprika:2:EK"),
            CatalogRow("Zöldséges wok tészta tofuval", "Ropogós ázsiai zöldségek pirított füstölt tofuval és szójaszósszal.", "foetel", Difficulty.EASY, 2, 10, 12, listOf("vegan", "laktozmentes", "gyors", "egeszseges", "kolesz-barat"), "Rizstészta:200:G|Füstölt tofu:200:G|Sárgarépa:150:G|Szójaszósz:3:EK"),
            CatalogRow("Kijevi csirkemell", "Fűszervajjal töltött ropogós csirkemell tekercs.", "foetel", Difficulty.HARD, 4, 25, 25, emptyList(), "Csirkemell filé:600:G|Vaj:100:G|Petrezselyem:1:CSOMAG|Zsemlemorzsa:150:G"),
            CatalogRow("Tejszínes-gombás csirkemell", "25 perces krémes serpenyős csirkemell tésztával vagy rizzsel.", "foetel", Difficulty.EASY, 4, 10, 18, listOf("gyors", "kolesz-barat"), "Csirkemell:500:G|Csiperkegomba:300:G|Főzőtejszín:250:ML|Fokhagyma:3:DB"),
            CatalogRow("Milánói sertésborda", "Sonkás-gombás paradicsomos spagetti ropogós rántott hússal.", "foetel", Difficulty.MEDIUM, 4, 20, 30, emptyList(), "Sertéskaraj:500:G|Spagetti tészta:400:G|Gépsonka:150:G|Paradicsomszósz:400:ML"),
            CatalogRow("Sült lazac citromos spárgával", "Egyszerű tepsis lazacfilé friss zöldspárgával és kaporral.", "foetel", Difficulty.EASY, 2, 10, 18, listOf("glutenmentes", "laktozmentes", "gyors", "egeszseges"), "Lazacfilé:350:G|Zöldspárga:250:G|Citrom:1:DB|Olívaolaj:2:EK"),
            CatalogRow("Hortobágyi húsos palacsinta", "Csirkepaprikással töltött sós palacsinták tejfölös szafttal besütve.", "foetel", Difficulty.HARD, 4, 30, 45, emptyList(), "Csirkemell:500:G|Liszt:200:G|Tej:300:ML|Tejföl:250:G"),
            CatalogRow("Bolognai spagetti", "Gyors, klasszikus darált húsos paradicsomos tészta parmezánnal.", "foetel", Difficulty.EASY, 4, 10, 25, listOf("gyors", "olcso", "kolesz-barat"), "Spagetti tészta:400:G|Darált sertéshús:400:G|Passzírozott paradicsom:500:ML|Vöröshagyma:1:DB"),
            CatalogRow("Sajtos-tejfölös lángos", "Pihe-puha házi kelt tésztás lángos fokhagymás tejföllel és sajttal.", "foetel", Difficulty.MEDIUM, 4, 60, 15, listOf("vegetarianus", "olcso"), "Finomliszt:500:G|Tej:250:ML|Friss élesztő:25:G|Reszelt sajt:150:G"),
            CatalogRow("Fokhagymás-pestós penne", "15 perces kolis mentőöv házi bazsalikomos pestóval és koktélparadicsommal.", "foetel", Difficulty.EASY, 2, 5, 10, listOf("vegetarianus", "gyors", "kolesz-barat"), "Penne tészta:250:G|Bazsalikomos pesto:4:EK|Koktélparadicsom:150:G|Parmezán:40:G"),
            CatalogRow("Rántott sajt tartármártással", "Duplán panírozott ropogós trappista sajt jázmin rizzsel.", "foetel", Difficulty.EASY, 4, 15, 10, listOf("vegetarianus", "gyors"), "Trappista sajt:400:G|Tojás:2:DB|Zsemlemorzsa:150:G|Majonéz:150:G"),
            CatalogRow("Rakott kelkáposzta", "Majorannás darált húsos, rizses rakott kel tejföllel sütve.", "foetel", Difficulty.MEDIUM, 6, 25, 45, listOf("glutenmentes", "olcso"), "Kelkáposzta:1:KG|Darált sertéshús:500:G|Rizs:200:G|Tejföl:300:G"),
            CatalogRow("Házi pulled pork burger", "Lassan sült, omlós BBQ tépett sertéshús káposztasalátával buciban.", "foetel", Difficulty.HARD, 6, 25, 180, listOf("laktozmentes"), "Sertéslapocka:1.2:KG|BBQ szósz:200:ML|Hamburger buci:6:DB|Lilakáposzta:200:G"),

            // --- DESSZERTEK (15) ---
            CatalogRow("Klasszikus palacsinta", "Vékony, szakadásmentes szódás palacsinta kakaóval vagy lekvárral.", "desszert", Difficulty.EASY, 4, 10, 20, listOf("vegetarianus", "olcso", "kolesz-barat"), "Finomliszt:250:G|Tej:300:ML|Szénsavas ásványvíz:200:ML|Tojás:2:DB"),
            CatalogRow("Somlói galuska", "Háromféle piskóta rumos sziruppal, vaníliakrémmel, dióval és csokiöntettel.", "desszert", Difficulty.HARD, 8, 45, 30, listOf("vegetarianus"), "Tojás:6:DB|Finomliszt:180:G|Darált dió:120:G|Étcsokoládé:150:G"),
            CatalogRow("Mákos guba vaníliasodóval", "Puha kiflikarikák mézes tejjel és bőséges darált mákkal összesütve.", "desszert", Difficulty.EASY, 4, 10, 20, listOf("vegetarianus", "gyors", "olcso"), "Kifli:6:DB|Tej:500:ML|Darált mák:150:G|Méz:3:EK"),
            CatalogRow("Almás pite", "Omlós vajas tészta fahéjas reszelt alma töltelékkel.", "desszert", Difficulty.MEDIUM, 8, 30, 40, listOf("vegetarianus", "olcso"), "Finomliszt:400:G|Vaj:200:G|Alma:1.2:KG|Őrölt fahéj:2:TK"),
            CatalogRow("Csokis brownie", "Kívül roppanós, belül szaftos étcsokoládés brownie.", "desszert", Difficulty.EASY, 8, 15, 25, listOf("vegetarianus", "gyors"), "Étcsokoládé:200:G|Vaj:150:G|Cukor:180:G|Tojás:3:DB"),
            CatalogRow("Túrógombóc pirított morzsában", "Könnyű, levegős túrógombóc porcukros tejföllel.", "desszert", Difficulty.MEDIUM, 4, 20, 15, listOf("vegetarianus", "olcso"), "Tehéntúró:500:G|Búzadara:100:G|Tojás:2:DB|Zsemlemorzsa:100:G"),
            CatalogRow("Aranygaluska", "Diós-vajas kelt tészta gombócok forró vaníliasodóval.", "desszert", Difficulty.HARD, 6, 60, 35, listOf("vegetarianus"), "Finomliszt:500:G|Tej:300:ML|Darált dió:150:G|Vaj:100:G"),
            CatalogRow("Rákóczi túrós", "Omlós linzer alapon baracklekvár, citromos túró és karamellizált tojáshab.", "desszert", Difficulty.HARD, 8, 35, 40, listOf("vegetarianus"), "Tehéntúró:500:G|Finomliszt:300:G|Vaj:150:G|Sárgabaracklekvár:150:G"),
            CatalogRow("Banánkenyér csokidarabokkal", "Szaftos, érett banánból készült kevert sütemény dióval.", "desszert", Difficulty.EASY, 8, 10, 45, listOf("vegetarianus", "olcso", "kolesz-barat"), "Érett banán:3:DB|Finomliszt:220:G|Étcsokoládé csepp:100:G|Tojás:2:DB"),
            CatalogRow("Panna cotta málnaszósszal", "Vaníliás olasz tejszínpuding friss savanykás málnavelővel.", "desszert", Difficulty.EASY, 4, 15, 10, listOf("glutenmentes", "gyors"), "Habtejszín:500:ML|Cukor:60:G|Zselatinlap:4:DB|Málna:200:G"),
            CatalogRow("Bögrés mikrós süti", "3 perces koleszos csokis süti egyetlen bögrében.", "desszert", Difficulty.EASY, 1, 2, 2, listOf("vegetarianus", "gyors", "olcso", "kolesz-barat"), "Finomliszt:4:EK|Kakaópor:2:EK|Tej:4:EK|Olaj:2:EK"),
            CatalogRow("Vegán chia puding mangóval", "Kókusztejes chia mag puding friss mangópürével.", "desszert", Difficulty.EASY, 2, 10, 0, listOf("vegan", "glutenmentes", "laktozmentes", "egeszseges"), "Chia mag:4:EK|Kókusztej:300:ML|Érett mangó:1:DB|Juharszirup:2:EK"),
            CatalogRow("Zserbó szelet", "Ünnepi baracklekváros-diós rétegzett sütemény csokimázzal.", "desszert", Difficulty.HARD, 12, 45, 35, listOf("vegetarianus"), "Finomliszt:500:G|Darált dió:250:G|Baracklekvár:300:G|Étcsokoládé:200:G"),
            CatalogRow("Madártej", "Lágy vaníliás krém felhőpuha tojáshab galuskákkal.", "desszert", Difficulty.MEDIUM, 4, 15, 20, listOf("vegetarianus", "glutenmentes"), "Tej:1:L|Tojás:5:DB|Cukor:100:G|Vaníliarúd:1:DB"),
            CatalogRow("Zabpelyhes almás crumble", "Meleg fahéjas alma ropogós zabpelyhes morzsával a tetején.", "desszert", Difficulty.EASY, 4, 10, 30, listOf("vegan", "laktozmentes", "egeszseges"), "Alma:600:G|Zabpehely:120:G|Kókuszolaj:50:G|Barnacukor:60:G"),

            // --- ITALOK (10) ---
            CatalogRow("Házi bodzaszörp citrommal", "Illatos tavaszi bodzavirág szörp friss citromkarikákkal.", "ital", Difficulty.EASY, 8, 20, 10, listOf("vegan", "glutenmentes", "laktozmentes"), "Bodzavirág:20:DB|Víz:2:L|Cukor:1.5:KG|Citrom:3:DB"),
            CatalogRow("Forralt bor fűszeresen", "Téli fahéjas-narancsos vörös forralt bor.", "ital", Difficulty.EASY, 4, 5, 15, listOf("vegan", "glutenmentes", "laktozmentes", "gyors"), "Száraz vörösbor:750:ML|Narancs:1:DB|Cukor:4:EK|Fahéjrúd:2:DB"),
            CatalogRow("Jeges matcha latte", "Frissítő zöld tea latte zabtejjel és jégkockával.", "ital", Difficulty.EASY, 1, 5, 0, listOf("vegan", "glutenmentes", "laktozmentes", "gyors", "egeszseges"), "Matcha por:1:TK|Forró víz:50:ML|Zabtej:200:ML|Méz vagy agávé:1:TK"),
            CatalogRow("Epres-banános smoothie", "Krémes reggeli gyümölcsturmix zabtejjel.", "ital", Difficulty.EASY, 2, 5, 0, listOf("vegan", "glutenmentes", "laktozmentes", "gyors", "egeszseges"), "Eper:200:G|Banán:1:DB|Zabtej:300:ML|Zabpehely:2:EK"),
            CatalogRow("Házi mentás limonádé", "Jéghideg citrusos limonádé friss mentalevelekkel.", "ital", Difficulty.EASY, 4, 5, 0, listOf("vegan", "glutenmentes", "laktozmentes", "gyors", "olcso"), "Citrom:3:DB|Szénsavas víz:1:L|Friss menta:1:CSOMAG|Méz:3:EK"),
            CatalogRow("Sűrű forró csokoládé", "Valódi étcsokoládéból főzött téli forró csoki csipet fahéjjal.", "ital", Difficulty.EASY, 2, 5, 8, listOf("vegetarianus", "glutenmentes", "gyors"), "Tej:400:ML|Étcsokoládé:100:G|Habtejszín:50:ML|Fahéj:1:CSIPET"),
            CatalogRow("Mangó lassi", "Krémes indiai joghurtos mangóital kardamommal.", "ital", Difficulty.EASY, 2, 5, 0, listOf("vegetarianus", "glutenmentes", "gyors", "egeszseges"), "Érett mangó:1:DB|Natúr joghurt:250:G|Tej:100:ML|Őrölt kardamom:1:CSIPET"),
            CatalogRow("Gyömbéres-kurkumás immunshot", "Csípős, vitaminbomba reggeli gyömbér ital.", "ital", Difficulty.EASY, 4, 10, 0, listOf("vegan", "glutenmentes", "laktozmentes", "csipos", "egeszseges"), "Friss gyömbér:80:G|Citrom:2:DB|Narancs:2:DB|Őrölt kurkuma:1:TK"),
            CatalogRow("Hideg áztatású cold brew kávé", "Lágy, kevésbé savas jegeskávé 12 órás hideg áztatással.", "ital", Difficulty.EASY, 4, 10, 0, listOf("vegan", "glutenmentes", "laktozmentes"), "Durvára őrölt kávé:80:G|Hideg szűrt víz:800:ML"),
            CatalogRow("Fűszeres chai latte", "Fekete teás, fahéjas-kardamomos tejes ital.", "ital", Difficulty.EASY, 2, 5, 10, listOf("vegetarianus", "glutenmentes", "gyors"), "Tej:400:ML|Fekete tea filter:2:DB|Fahéjrúd:1:DB|Méz:2:TK"),

            // --- ELŐÉTELEK (8) ---
            CatalogRow("Paradicsomos bruschetta", "Pirított bagettszeletek fokhagymás-bazsalikomos paradicsomkockákkal.", "eloetel", Difficulty.EASY, 4, 10, 5, listOf("vegan", "laktozmentes", "gyors", "olcso"), "Bagett:1:DB|Érett paradicsom:300:G|Fokhagyma:2:DB|Olívaolaj:3:EK"),
            CatalogRow("Házi krémes hummusz", "Csicseriborsó krém tahinivel, citromlével és fűszerpaprikával.", "eloetel", Difficulty.EASY, 4, 10, 0, listOf("vegan", "glutenmentes", "laktozmentes", "gyors", "egeszseges"), "Csicseriborsó konzerv:400:G|Tahini:3:EK|Citromlé:2:EK|Olívaolaj:3:EK"),
            CatalogRow("Guacamole tortillával", "Friss avokádókrém lime-mal, lilahagymával és korianderrel.", "eloetel", Difficulty.EASY, 4, 10, 0, listOf("vegan", "glutenmentes", "laktozmentes", "gyors", "egeszseges"), "Érett avokádó:2:DB|Lime:1:DB|Lilahagyma:0.5:DB|Paradicsom:1:DB"),
            CatalogRow("Körözött friss zöldségekkel", "Paprikás-köményes juhtúrós-tehéntúrós magyar szendvicskrém.", "eloetel", Difficulty.EASY, 4, 10, 0, listOf("vegetarianus", "glutenmentes", "gyors", "olcso"), "Tehéntúró:250:G|Tejföl:100:G|Vöröshagyma:0.5:DB|Fűszerpaprika:1:EK"),
            CatalogRow("Padlizsánkrém erdélyi módra", "Füstös sült padlizsánkrém hagymával és majonézzel.", "eloetel", Difficulty.MEDIUM, 4, 15, 45, listOf("vegetarianus", "glutenmentes"), "Padlizsán:2:DB|Majonéz:3:EK|Vöröshagyma:0.5:DB|Fokhagyma:1:DB"),
            CatalogRow("Töltött tojás tormásan", "Krémes mustáros-tormás sárgájával töltött főtt tojások.", "eloetel", Difficulty.EASY, 4, 15, 10, listOf("vegetarianus", "glutenmentes", "olcso"), "Tojás:6:DB|Majonéz:3:EK|Mustár:1:TK|Reszelt torma:1:TK"),
            CatalogRow("Caprese nyársak", "Koktélparadicsom, mozzarella golyók és bazsalikom balzsamecettel.", "eloetel", Difficulty.EASY, 4, 10, 0, listOf("vegetarianus", "glutenmentes", "gyors", "egeszseges"), "Koktélparadicsom:250:G|Mini mozzarella:200:G|Friss bazsalikom:1:CSOMAG|Balzsamecet:2:EK"),
            CatalogRow("Fokhagymás-chilis garnéla", "Serpenyőben 5 perc alatt elkészülő fűszeres garnélarák pirítóssal.", "eloetel", Difficulty.EASY, 2, 5, 5, listOf("glutenmentes", "csipos", "gyors"), "Tisztított garnéla:250:G|Vaj:30:G|Fokhagyma:4:DB|Chilipehely:1:CSIPET"),

            // --- KÖRETEK (8) ---
            CatalogRow("Vajas burgonyapüré", "Habosra tört krémes krumplipüré szerecsendióval.", "koret", Difficulty.EASY, 4, 10, 20, listOf("vegetarianus", "glutenmentes", "olcso"), "Burgonya:800:G|Tej:150:ML|Vaj:50:G|Só:1:CSIPET"),
            CatalogRow("Rozmaringos sült burgonya", "Kívül ropogós, belül puha fokhagymás tepsis krumpli.", "koret", Difficulty.EASY, 4, 10, 35, listOf("vegan", "glutenmentes", "laktozmentes", "olcso"), "Burgonya:1:KG|Olívaolaj:3:EK|Friss rozmaring:1:CSOMAG|Fokhagyma:3:DB"),
            CatalogRow("Rizi-bizi", "Párolt jázmin rizs zöldborsóval és petrezselyemmel.", "koret", Difficulty.EASY, 4, 5, 18, listOf("vegan", "glutenmentes", "laktozmentes", "gyors", "olcso"), "Jázmin rizs:250:G|Zöldborsó:150:G|Víz:500:ML|Olaj:2:EK"),
            CatalogRow("Mézes-balzsamecetes sült répa", "Karamellizált színes sárgarépák kakukkfűvel.", "koret", Difficulty.EASY, 4, 10, 25, listOf("vegetarianus", "glutenmentes", "laktozmentes", "egeszseges"), "Sárgarépa:600:G|Méz:2:EK|Balzsamecet:1:EK|Olívaolaj:2:EK"),
            CatalogRow("Fűszeres édesburgonya hasáb", "Sütőben sült ropogós édesburgonya fokhagymás mártogatóssal.", "koret", Difficulty.EASY, 4, 10, 25, listOf("vegan", "glutenmentes", "laktozmentes", "egeszseges"), "Édesburgonya:700:G|Olívaolaj:2:EK|Füstölt paprika:1:TK|Keményítő:1:EK"),
            CatalogRow("Házi galuska (nokedli)", "Minden pörkölt elengedhetetlen társa 15 perc alatt.", "koret", Difficulty.EASY, 4, 5, 10, listOf("vegetarianus", "gyors", "olcso"), "Finomliszt:400:G|Tojás:2:DB|Víz:250:ML|Só:1:TK"),
            CatalogRow("Citromos kuszkusz zöldségekkel", "5 perces forrázott kuszkusz petrezselyemmel és paradicsommal.", "koret", Difficulty.EASY, 4, 5, 5, listOf("vegan", "laktozmentes", "gyors", "kolesz-barat"), "Kuszkusz:250:G|Forró zöldségalaplé:300:ML|Citrom:0.5:DB|Olívaolaj:2:EK"),
            CatalogRow("Fokhagymás párolt spenót", "Gyors, egészséges vajas bébispenót köret.", "koret", Difficulty.EASY, 2, 3, 5, listOf("vegetarianus", "glutenmentes", "gyors", "egeszseges"), "Bébispenót:300:G|Vaj:20:G|Fokhagyma:2:DB|Szerecsendió:1:CSIPET"),

            // --- SALÁTÁK (8) ---
            CatalogRow("Cézár saláta csirkemellel", "Ropogós római saláta grillezett csirkével, krutonnal és parmezános öntettel.", "salata", Difficulty.EASY, 2, 15, 10, listOf("egeszseges", "gyors"), "Római saláta:200:G|Csirkemell:250:G|Parmezán:40:G|Pirított kenyérkocka:60:G"),
            CatalogRow("Görög saláta fetával", "Friss uborka, paradicsom, olívabogyó és feta sajt oregánóval.", "salata", Difficulty.EASY, 4, 10, 0, listOf("vegetarianus", "glutenmentes", "gyors", "egeszseges"), "Paradicsom:300:G|Kígyóuborka:1:DB|Feta sajt:200:G|Fekete olívabogyó:80:G"),
            CatalogRow("Tejfölös uborkasaláta", "Hajszálvékonyra gyalult fokhagymás-kapros uborkasaláta.", "salata", Difficulty.EASY, 4, 15, 0, listOf("vegetarianus", "glutenmentes", "olcso"), "Kígyóuborka:2:DB|Tejföl:150:G|Almaecet:2:EK|Fokhagyma:1:DB"),
            CatalogRow("Majonézes kukoricasaláta", "Klasszikus hidegtálas saláta édes csemegekukoricával.", "salata", Difficulty.EASY, 4, 10, 0, listOf("vegetarianus", "glutenmentes", "gyors", "olcso"), "Csemegekukorica:400:G|Majonéz:150:G|Tejföl:100:G|Mustár:1:TK"),
            CatalogRow("Quinoa saláta avokádóval", "Fehérjedús, laktató színes zöldséges quinoa tál.", "salata", Difficulty.EASY, 2, 10, 15, listOf("vegan", "glutenmentes", "laktozmentes", "egeszseges"), "Quinoa:150:G|Avokádó:1:DB|Koktélparadicsom:150:G|Citromlé:2:EK"),
            CatalogRow("Amerikai káposztasaláta (Coleslaw)", "Ropogós fehérkáposzta és répa krémes joghurtos-majonézes öntettel.", "salata", Difficulty.EASY, 4, 15, 0, listOf("vegetarianus", "glutenmentes", "olcso"), "Fehérkáposzta:400:G|Sárgarépa:150:G|Majonéz:100:G|Natúr joghurt:100:G"),
            CatalogRow("Tonhalas tésztasaláta", "Laktató hideg tésztasaláta olívaolajos tonhallal és olívabogyóval.", "salata", Difficulty.EASY, 4, 10, 10, listOf("laktozmentes", "gyors", "kolesz-barat"), "Fusilli tészta:250:G|Tonhal konzerv:200:G|Kukorica:150:G|Koktélparadicsom:150:G"),
            CatalogRow("Sült cékla saláta kecskesajttal", "Balzsamecetes sült cékla pirított dióval és lágy kecskesajttal.", "salata", Difficulty.MEDIUM, 2, 15, 45, listOf("vegetarianus", "glutenmentes", "egeszseges"), "Cékla:400:G|Kecskesajt:100:G|Rukkola:80:G|Dió:40:G"),

            // --- PÉKSÜTEMÉNYEK (8) ---
            CatalogRow("Sajtos pogácsa", "Omlós, réteges tejfölös sajtos pogácsa vendégvárónak.", "peksutemeny", Difficulty.MEDIUM, 8, 45, 20, listOf("vegetarianus"), "Finomliszt:500:G|Vaj:200:G|Tejföl:150:G|Reszelt sajt:200:G"),
            CatalogRow("Kakaós csiga", "Pihe-puha kelt tésztás kakaós csiga bőséges kakaós töltelékkel.", "peksutemeny", Difficulty.MEDIUM, 8, 60, 20, listOf("vegetarianus"), "Finomliszt:500:G|Tej:250:ML|Kakaópor:50:G|Vaj:100:G"),
            CatalogRow("Dagasztás nélküli házi kenyér", "Ropogós héjú, lyukacsos belsejű öntöttvas edényben sült kenyér.", "peksutemeny", Difficulty.EASY, 8, 20, 45, listOf("vegan", "laktozmentes", "olcso"), "Kenyérliszt:500:G|Langyos víz:380:ML|Szárított élesztő:1:TK|Só:2:TK"),
            CatalogRow("Fahéjas tekercs krémsajtmázzal", "Illatos amerikai stílusú fahéjas csiga vaníliás mázzal.", "peksutemeny", Difficulty.HARD, 8, 70, 25, listOf("vegetarianus"), "Finomliszt:500:G|Tej:220:ML|Barnacukor:120:G|Krémsajt:150:G"),
            CatalogRow("Túrós batyu", "Klasszikus citromhéjas-mazsolás túróval töltött kelt batyu.", "peksutemeny", Difficulty.MEDIUM, 6, 55, 22, listOf("vegetarianus"), "Finomliszt:450:G|Tehéntúró:350:G|Tej:200:ML|Porcukor:80:G"),
            CatalogRow("Fokhagymás-rozmaringos focaccia", "Olívaolajos, levegős olasz lepénykenyér tengeri sóval.", "peksutemeny", Difficulty.MEDIUM, 6, 60, 25, listOf("vegan", "laktozmentes"), "Finomliszt:500:G|Langyos víz:350:ML|Olívaolaj:60:ML|Friss rozmaring:1:CSOMAG"),
            CatalogRow("Tepertős pogácsa", "Hagyományos, borsos darált tepertővel hajtogatott pogácsa.", "peksutemeny", Difficulty.HARD, 8, 75, 25, emptyList(), "Finomliszt:500:G|Darált tepertő:250:G|Tejföl:150:G|Fehérbor:50:ML"),
            CatalogRow("Sós sajtos rúd", "Ropogós, leveles jellegű sajtos-köményes rágcsálnivaló.", "peksutemeny", Difficulty.EASY, 8, 25, 18, listOf("vegetarianus", "olcso"), "Finomliszt:400:G|Vaj:200:G|Reszelt sajt:150:G|Tejföl:100:G"),

            // --- EGYÉB (REGGELIK, SZÓSZOK, SNACKEK - 10) ---
            CatalogRow("Magyaros rántotta kolbásszal", "Szaftos kolbászos-hagymás tojásrántotta friss kenyérrel.", "egyeb", Difficulty.EASY, 2, 5, 8, listOf("glutenmentes", "laktozmentes", "gyors", "kolesz-barat"), "Tojás:5:DB|Füstölt kolbász:60:G|Vöröshagyma:0.5:DB|TV paprika:1:DB"),
            CatalogRow("Avokádós pirítós buggyantott tojással", "Trendi, tápláló reggeli ropogós kovászos kenyéren.", "egyeb", Difficulty.MEDIUM, 2, 8, 5, listOf("vegetarianus", "laktozmentes", "gyors", "egeszseges"), "Kovászos kenyér:2:DB|Avokádó:1:DB|Tojás:2:DB|Chilipehely:1:CSIPET"),
            CatalogRow("Shakshuka (lecsós sült tojás)", "Fűszeres paradicsomszószban sült közel-keleti tojásreggeli.", "egyeb", Difficulty.EASY, 2, 10, 15, listOf("vegetarianus", "glutenmentes", "laktozmentes", "csipos", "gyors"), "Tojás:4:DB|Hámozott paradicsom:400:G|Kaliforniai paprika:1:DB|Római kömény:1:TK"),
            CatalogRow("Almás-fahéjas zabkása", "Meleg, laktató reggeli zabkása pirított dióval és mézzel.", "egyeb", Difficulty.EASY, 2, 5, 8, listOf("vegetarianus", "gyors", "olcso", "egeszseges", "kolesz-barat"), "Zabpehely:100:G|Tej vagy növényi tej:350:ML|Alma:1:DB|Őrölt fahéj:1:TK"),
            CatalogRow("Házi ropogós granola", "Mézes-mandulás sütőben pirított reggeli müzli.", "egyeb", Difficulty.EASY, 8, 10, 25, listOf("vegetarianus", "egeszseges"), "Zabpehely:300:G|Mandula:80:G|Méz:80:G|Kókuszolaj:3:EK"),
            CatalogRow("Sajtos-sonkás melegszendvics", "Gyors, ropogós koleszos vacsora fokhagymás tejföllel.", "egyeb", Difficulty.EASY, 2, 5, 8, listOf("gyors", "olcso", "kolesz-barat"), "Toast kenyér:4:DB|Gépsonka:100:G|Reszelt sajt:100:G|Vaj:20:G"),
            CatalogRow("Házi bazsalikomos pesto", "Friss olasz bazsalikom szósz fenyőmaggal és parmezánnal.", "egyeb", Difficulty.EASY, 4, 10, 0, listOf("vegetarianus", "glutenmentes", "gyors"), "Friss bazsalikom:2:CSOMAG|Olívaolaj:100:ML|Parmezán:50:G|Fenyőmag vagy dió:40:G"),
            CatalogRow("Házi tzatziki mártogatós", "Hűsítő görög joghurtos-uborkás fokhagymás szósz.", "egyeb", Difficulty.EASY, 4, 10, 0, listOf("vegetarianus", "glutenmentes", "gyors", "egeszseges"), "Görög joghurt:300:G|Kígyóuborka:0.5:DB|Fokhagyma:2:DB|Olívaolaj:1:EK"),
            CatalogRow("Túrós-zabpelyhes amerikai palacsinta", "Fehérjedús, vastag reggeli palacsinta friss bogyós gyümölccsel.", "egyeb", Difficulty.EASY, 2, 8, 10, listOf("vegetarianus", "egeszseges", "gyors"), "Zabpehely:100:G|Tehéntúró:150:G|Tojás:2:DB|Tej:100:ML"),
            CatalogRow("Fűszeres sült csicseriborsó snack", "Ropogós, egészséges esti nassolnivaló füstölt paprikával.", "egyeb", Difficulty.EASY, 4, 5, 25, listOf("vegan", "glutenmentes", "laktozmentes", "olcso", "egeszseges"), "Csicseriborsó konzerv:400:G|Olívaolaj:2:EK|Füstölt paprika:1:TK|Fokhagymapor:0.5:TK"),
        )

        val generated = catalogEntries.mapIndexed { idx, row ->
            val ingredients = row.ingredientsRaw.split("|").map { token ->
                val parts = token.split(":")
                SeedIngredient(
                    name = parts[0],
                    amount = parts[1],
                    unit = IngredientUnit.valueOf(parts[2]),
                )
            } + SeedIngredient("Só és bors", null, IngredientUnit.IZLES_SZERINT)

            val steps = buildStepsForCatalogRow(row, idx)
            SeedRecipeSpec(
                title = row.title,
                description = row.description,
                categorySlug = row.categorySlug,
                difficulty = row.difficulty,
                baseServings = row.baseServings,
                prepTimeMin = row.prepTimeMin,
                cookTimeMin = row.cookTimeMin,
                tagSlugs = row.tagSlugs,
                ingredients = ingredients,
                steps = steps,
            )
        }

        return featured + generated
    }

    private data class CatalogRow(
        val title: String,
        val description: String,
        val categorySlug: String,
        val difficulty: Difficulty,
        val baseServings: Int,
        val prepTimeMin: Int,
        val cookTimeMin: Int,
        val tagSlugs: List<String>,
        val ingredientsRaw: String,
    )

    private fun buildStepsForCatalogRow(row: CatalogRow, idx: Int): List<SeedStep> {
        // Leave ~25% of simple recipes without flowchart steps so both flowchart and plain recipes appear
        if (idx % 4 == 3) return emptyList()

        val prep = row.prepTimeMin.coerceAtLeast(3)
        val cook = row.cookTimeMin

        return when (row.categorySlug) {
            "leves" -> listOf(
                SeedStep(1, "Alapanyagok előkészítése", "Mosd meg, hámozd meg és darabold fel a hozzávalókat.", prep),
                SeedStep(2, "Alap lepirítása", "Kevés zsiradékon dinszteld meg az alapot és fűszerezd.", (cook / 3).coerceAtLeast(4), listOf(1)),
                SeedStep(3, "Főzés és ízesítés", "Öntsd fel folyadékkal, főzd puhára és kóstold meg tálalás előtt.", (cook * 2 / 3).coerceAtLeast(5), listOf(2)),
            )

            "foetel" -> listOf(
                SeedStep(1, "Fő alapanyag előkészítése", "Darabold és fűszerezd be a fő hozzávalókat.", (prep * 2 / 3).coerceAtLeast(5)),
                SeedStep(2, "Köret / szósz előkészítése", "Készítsd elő párhuzamosan a köretet vagy szószt.", (prep / 2).coerceAtLeast(4)),
                SeedStep(3, "Hőkezelés", "Süsd vagy főzd készre az ételt a megfelelő hőfokon.", cook.coerceAtLeast(10), listOf(1)),
                SeedStep(4, "Összeállítás és tálalás", "Tálald melegen a körettel és a friss fűszerekkel.", 3, listOf(2, 3)),
            )

            "desszert", "peksutemeny" -> listOf(
                SeedStep(1, "Száraz és nedves anyagok kimérése", "Mérd ki pontosan a hozzávalókat és melegítsd elő a sütőt, ha szükséges.", prep),
                SeedStep(2, "Tészta vagy krém összeállítása", "Dolgozd össze simára a tésztát/krémet.", 8, listOf(1)),
                SeedStep(3, if (cook > 0) "Sütés és hűtés" else "Összeállítás és pihentetés", if (cook > 0) "Süsd készre, majd hagyd kissé kihűlni szeletelés előtt." else "Rétegezd vagy adagold ki, és pihentesd tálalásig.", cook.coerceAtLeast(5), listOf(2)),
            )

            else -> listOf(
                SeedStep(1, "Összetevők előkészítése", "Készítsd elő és mérd ki a friss alapanyagokat.", prep),
                SeedStep(2, "Összeállítás", "Keverd össze, pirítsd vagy turmixold készre, majd tálald azonnal.", cook.coerceAtLeast(3), listOf(1)),
            )
        }
    }
}
