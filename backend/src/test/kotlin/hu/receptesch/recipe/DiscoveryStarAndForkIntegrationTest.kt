package hu.receptesch.recipe

import hu.receptesch.taxonomy.CategoryRepository
import hu.receptesch.taxonomy.TagRepository
import hu.receptesch.user.UserRepository
import jakarta.servlet.http.Cookie
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpSession
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.web.servlet.MockHttpServletRequestDsl
import org.springframework.test.web.servlet.MockMultipartHttpServletRequestDsl
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.multipart
import org.springframework.test.web.servlet.post
import tools.jackson.databind.ObjectMapper
import kotlin.test.assertNotEquals

@SpringBootTest
@AutoConfigureMockMvc
class DiscoveryStarAndForkIntegrationTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var recipeRepository: RecipeRepository

    @Autowired
    private lateinit var categoryRepository: CategoryRepository

    @Autowired
    private lateinit var tagRepository: TagRepository

    @Autowired
    private lateinit var userRepository: UserRepository

    private val minimalPng = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00,
    )

    @BeforeEach
    fun cleanUp() {
        recipeRepository.findAll().forEach { recipe ->
            recipeRepository.clearForkedFromReferences(recipe.id)
            recipeRepository.deleteStepDependenciesByRecipeId(recipe.id)
            recipeRepository.deleteStarsByRecipeId(recipe.id)
        }
        recipeRepository.deleteAll()
        userRepository.deleteAll()
    }

    private fun fetchCsrfToken(): String =
        mockMvc.get("/api/auth/csrf")
            .andExpect { status { isNoContent() } }
            .andReturn()
            .response
            .getHeader("X-XSRF-TOKEN")!!

    private fun MockHttpServletRequestDsl.withSpaCsrf(token: String = fetchCsrfToken()) {
        cookie(Cookie("XSRF-TOKEN", token))
        header("X-XSRF-TOKEN", token)
    }

    private fun MockMultipartHttpServletRequestDsl.withSpaCsrf(token: String = fetchCsrfToken()) {
        cookie(Cookie("XSRF-TOKEN", token))
        header("X-XSRF-TOKEN", token)
    }

    private fun registerSession(username: String, role: String = "USER"): MockHttpSession {
        val res = mockMvc.post("/api/auth/register") {
            withSpaCsrf()
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "username": "$username",
                  "displayName": "Séf $username",
                  "password": "password123",
                  "role": "$role"
                }
            """.trimIndent()
        }.andExpect { status { isCreated() } }.andReturn()
        return res.request.getSession(false) as MockHttpSession
    }

    private fun createSimpleRecipe(
        session: MockHttpSession,
        title: String,
        categoryId: Long,
        difficulty: String = "EASY",
        tagIds: List<Long> = emptyList(),
        withSteps: Boolean = false,
    ): Long {
        val stepsJson = if (withSteps) {
            """
            [
              {"stepNumber": 1, "title": "Előkészítés", "durationMin": 5, "dependsOn": []},
              {"stepNumber": 2, "title": "Főzés", "durationMin": 10, "dependsOn": [1]}
            ]
            """.trimIndent()
        } else {
            "[]"
        }
        val res = mockMvc.post("/api/recipes") {
            withSpaCsrf()
            this.session = session
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "title": "$title",
                  "description": "Leírás: $title",
                  "baseServings": 4,
                  "prepTimeMin": 5,
                  "cookTimeMin": 15,
                  "difficulty": "$difficulty",
                  "categoryId": $categoryId,
                  "tagIds": $tagIds,
                  "ingredients": [{"name": "Liszt", "amount": 200, "unit": "G"}],
                  "steps": $stepsJson
                }
            """.trimIndent()
        }.andExpect { status { isCreated() } }.andReturn()
        return objectMapper.readTree(res.response.contentAsString).get("id").asLong()
    }

    @Test
    fun `starring is idempotent, powers toplist and starredOnly filtering`() {
        val alice = registerSession("star_alice")
        val bob = registerSession("star_bob")
        val mainId = categoryRepository.findBySlug("foetel")!!.id

        val r1 = createSimpleRecipe(alice, "Első recept", mainId)
        val r2 = createSimpleRecipe(alice, "Második recept", mainId)

        // Guest cannot star or filter starredOnly
        mockMvc.post("/api/recipes/$r1/star") { withSpaCsrf() }
            .andExpect { status { isUnauthorized() } }
        mockMvc.get("/api/recipes?starredOnly=true")
            .andExpect { status { isUnauthorized() } }

        // Alice stars r2 twice (idempotent -> count stays 1), Bob stars r2 (count -> 2) and r1 (count -> 1)
        mockMvc.post("/api/recipes/$r2/star") {
            withSpaCsrf()
            session = alice
        }.andExpect {
            status { isOk() }
            jsonPath("$.starred") { value(true) }
            jsonPath("$.starCount") { value(1) }
        }
        mockMvc.post("/api/recipes/$r2/star") {
            withSpaCsrf()
            session = alice
        }.andExpect {
            status { isOk() }
            jsonPath("$.starCount") { value(1) }
        }
        mockMvc.post("/api/recipes/$r2/star") {
            withSpaCsrf()
            session = bob
        }.andExpect {
            status { isOk() }
            jsonPath("$.starCount") { value(2) }
        }
        mockMvc.post("/api/recipes/$r1/star") {
            withSpaCsrf()
            session = bob
        }.andExpect {
            status { isOk() }
            jsonPath("$.starCount") { value(1) }
        }

        // Toplist puts r2 (2 stars) ahead of r1 (1 star)
        mockMvc.get("/api/recipes/toplist") {
            session = alice
        }.andExpect {
            status { isOk() }
            jsonPath("$.items[0].id") { value(r2) }
            jsonPath("$.items[0].starCount") { value(2) }
            jsonPath("$.items[0].starredByMe") { value(true) }
            jsonPath("$.items[1].id") { value(r1) }
            jsonPath("$.items[1].starredByMe") { value(false) }
        }

        // Alice's starredOnly returns only r2
        mockMvc.get("/api/recipes?starredOnly=true") {
            session = alice
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.items[0].id") { value(r2) }
        }

        // Unstarring is idempotent
        mockMvc.delete("/api/recipes/$r2/star") {
            withSpaCsrf()
            session = alice
        }.andExpect {
            status { isOk() }
            jsonPath("$.starred") { value(false) }
            jsonPath("$.starCount") { value(1) }
        }
        mockMvc.delete("/api/recipes/$r2/star") {
            withSpaCsrf()
            session = alice
        }.andExpect {
            status { isOk() }
            jsonPath("$.starCount") { value(1) }
        }
    }

    @Test
    fun `recent and random endpoints respect ordering, filters, and excludeId`() {
        val alice = registerSession("disc_alice")
        val soupId = categoryRepository.findBySlug("leves")!!.id
        val dessertId = categoryRepository.findBySlug("desszert")!!.id

        // Empty DB -> random returns 404
        mockMvc.get("/api/recipes/random").andExpect { status { isNotFound() } }

        val firstId = createSimpleRecipe(alice, "Régi leves", soupId, difficulty = "EASY")
        val secondId = createSimpleRecipe(alice, "Friss leves", soupId, difficulty = "EASY")
        val cakeId = createSimpleRecipe(alice, "Torta", dessertId, difficulty = "HARD")

        // Recent returns newest first
        mockMvc.get("/api/recipes/recent")
            .andExpect {
                status { isOk() }
                jsonPath("$.items[0].id") { value(cakeId) }
                jsonPath("$.items[2].id") { value(firstId) }
            }

        // Random with category=soup and excludeId=firstId MUST return secondId
        mockMvc.get("/api/recipes/random?categoryId=$soupId&excludeId=$firstId")
            .andExpect {
                status { isOk() }
                jsonPath("$.id") { value(secondId) }
            }

        // Random when only 1 recipe matches dessert and it's excluded falls back to returning it
        mockMvc.get("/api/recipes/random?categoryId=$dessertId&excludeId=$cakeId")
            .andExpect {
                status { isOk() }
                jsonPath("$.id") { value(cakeId) }
            }
    }

    @Test
    fun `forking deep-copies steps, tags, image and survives original deletion`() {
        val alice = registerSession("fork_alice")
        val bob = registerSession("fork_bob")
        val mainId = categoryRepository.findBySlug("foetel")!!.id
        val fastTagId = tagRepository.findBySlug("gyors")!!.id

        val origId = createSimpleRecipe(
            session = alice,
            title = "Eredeti gulyás",
            categoryId = mainId,
            tagIds = listOf(fastTagId),
            withSteps = true,
        )

        val origImgRes = mockMvc.multipart("/api/recipes/$origId/image") {
            file(MockMultipartFile("file", "gulyas.png", "image/png", minimalPng))
            withSpaCsrf()
            session = alice
        }.andExpect { status { isOk() } }.andReturn()
        val origImgUrl = objectMapper.readTree(origImgRes.response.contentAsString).get("imageUrl").stringValue()

        // Bob forks Alice's recipe
        val forkRes = mockMvc.post("/api/recipes/$origId/fork") {
            withSpaCsrf()
            session = bob
        }.andExpect {
            status { isCreated() }
            jsonPath("$.title") { value("Eredeti gulyás (saját verzió)") }
            jsonPath("$.author.username") { value("fork_bob") }
            jsonPath("$.forkedFrom.id") { value(origId) }
            jsonPath("$.forkedFrom.title") { value("Eredeti gulyás") }
            jsonPath("$.tags.length()") { value(1) }
            jsonPath("$.ingredients.length()") { value(1) }
            jsonPath("$.steps.length()") { value(2) }
            jsonPath("$.steps[1].dependsOn[0]") { value(1) }
        }.andReturn()

        val forkTree = objectMapper.readTree(forkRes.response.contentAsString)
        val forkId = forkTree.get("id").asLong()
        val forkImgUrl = forkTree.get("imageUrl").stringValue()
        assertNotEquals(origImgUrl, forkImgUrl)

        // Deleting original does NOT break the fork or its copied image
        mockMvc.delete("/api/recipes/$origId") {
            withSpaCsrf()
            session = alice
        }.andExpect { status { isNoContent() } }

        mockMvc.get("/api/recipes/$forkId")
            .andExpect {
                status { isOk() }
                jsonPath("$.forkedFrom") { doesNotExist() }
                jsonPath("$.steps.length()") { value(2) }
            }
        mockMvc.get(forkImgUrl).andExpect { status { isOk() } }
    }
}
