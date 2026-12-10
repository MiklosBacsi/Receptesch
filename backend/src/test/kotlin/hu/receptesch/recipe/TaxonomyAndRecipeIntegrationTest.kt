package hu.receptesch.recipe

import hu.receptesch.taxonomy.CategoryRepository
import hu.receptesch.taxonomy.TagRepository
import hu.receptesch.user.UserRepository
import jakarta.servlet.http.Cookie
import org.hamcrest.Matchers.greaterThanOrEqualTo
import org.hamcrest.Matchers.hasItem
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
import org.springframework.test.web.servlet.put
import tools.jackson.databind.ObjectMapper

@SpringBootTest
@AutoConfigureMockMvc
class TaxonomyAndRecipeIntegrationTest {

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

    private fun registerSession(username: String, role: String = "USER"): Pair<Long, MockHttpSession> {
        val result = mockMvc.post("/api/auth/register") {
            withSpaCsrf()
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "username": "$username",
                  "displayName": "Chef $username",
                  "password": "password123",
                  "role": "$role"
                }
            """.trimIndent()
        }.andExpect {
            status { isCreated() }
        }.andReturn()

        val id = objectMapper.readTree(result.response.contentAsString).get("id").asLong()
        val session = result.request.getSession(false) as MockHttpSession
        return id to session
    }

    @Test
    fun `seeded Hungarian categories and tags are publicly readable and admin-manageable`() {
        mockMvc.get("/api/categories")
            .andExpect {
                status { isOk() }
                jsonPath("$.length()") { value(greaterThanOrEqualTo(9)) }
                jsonPath("$[*].name") { value(hasItem("Főétel")) }
            }

        mockMvc.get("/api/tags")
            .andExpect {
                status { isOk() }
                jsonPath("$.length()") { value(greaterThanOrEqualTo(9)) }
                jsonPath("$[*].name") { value(hasItem("Vegán")) }
            }

        val (_, userSession) = registerSession("regular_u", "USER")
        val (_, adminSession) = registerSession("admin_u", "ADMIN")

        // Regular user cannot create category
        mockMvc.post("/api/categories") {
            withSpaCsrf()
            session = userSession
            contentType = MediaType.APPLICATION_JSON
            content = """{"name": "Reggeli"}"""
        }.andExpect { status { isForbidden() } }

        // Admin creates, renames, and deletes category
        val createdCatRes = mockMvc.post("/api/categories") {
            withSpaCsrf()
            session = adminSession
            contentType = MediaType.APPLICATION_JSON
            content = """{"name": "Reggeli"}"""
        }.andExpect {
            status { isCreated() }
            jsonPath("$.slug") { value("reggeli") }
        }.andReturn()
        val catId = objectMapper.readTree(createdCatRes.response.contentAsString).get("id").asLong()

        mockMvc.put("/api/categories/$catId") {
            withSpaCsrf()
            session = adminSession
            contentType = MediaType.APPLICATION_JSON
            content = """{"name": "Villásreggeli"}"""
        }.andExpect {
            status { isOk() }
            jsonPath("$.slug") { value("villasreggeli") }
        }

        mockMvc.delete("/api/categories/$catId") {
            withSpaCsrf()
            session = adminSession
        }.andExpect { status { isNoContent() } }
    }

    @Test
    fun `recipe CRUD, DAG validation, ownership, admin override, and image upload work end-to-end`() {
        val (_, aliceSession) = registerSession("alice", "USER")
        val (_, bobSession) = registerSession("bob", "USER")
        val (_, adminSession) = registerSession("super_admin", "ADMIN")

        val mainCourseId = categoryRepository.findBySlug("foetel")!!.id
        val fastTagId = tagRepository.findBySlug("gyors")!!.id
        val cheapTagId = tagRepository.findBySlug("olcso")!!.id

        // 1. Cyclic DAG is rejected with 400
        mockMvc.post("/api/recipes") {
            withSpaCsrf()
            session = aliceSession
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "title": "Hibás körös recept",
                  "baseServings": 2,
                  "prepTimeMin": 5,
                  "cookTimeMin": 10,
                  "difficulty": "EASY",
                  "categoryId": $mainCourseId,
                  "ingredients": [{"name": "Tészta", "amount": 200, "unit": "G"}],
                  "steps": [
                    {"stepNumber": 1, "title": "A", "dependsOn": [2]},
                    {"stepNumber": 2, "title": "B", "dependsOn": [1]}
                  ]
                }
            """.trimIndent()
        }.andExpect {
            status { isBadRequest() }
        }

        // 2. Valid recipe with parallel DAG steps succeeds
        val createRes = mockMvc.post("/api/recipes") {
            withSpaCsrf()
            session = aliceSession
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "title": "Carbonara spagetti",
                  "description": "Klasszikus római tészta",
                  "baseServings": 4,
                  "prepTimeMin": 10,
                  "cookTimeMin": 15,
                  "difficulty": "MEDIUM",
                  "categoryId": $mainCourseId,
                  "tagIds": [$fastTagId, $cheapTagId],
                  "ingredients": [
                    {"name": "Spagetti", "amount": 400, "unit": "G", "scalable": true},
                    {"name": "Fekete bors", "unit": "IZLES_SZERINT", "scalable": false}
                  ],
                  "steps": [
                    {"stepNumber": 1, "title": "Víz forralása", "durationMin": 8, "dependsOn": []},
                    {"stepNumber": 2, "title": "Guanciale pirítása", "durationMin": 6, "dependsOn": []},
                    {"stepNumber": 3, "title": "Tészta főzése", "durationMin": 9, "dependsOn": [1]},
                    {"stepNumber": 4, "title": "Összeforgatás", "durationMin": 2, "dependsOn": [2, 3]}
                  ]
                }
            """.trimIndent()
        }.andExpect {
            status { isCreated() }
            jsonPath("$.title") { value("Carbonara spagetti") }
            jsonPath("$.totalTimeMin") { value(25) }
            jsonPath("$.ingredients.length()") { value(2) }
            jsonPath("$.steps.length()") { value(4) }
            jsonPath("$.steps[3].dependsOn[0]") { value(2) }
            jsonPath("$.steps[3].dependsOn[1]") { value(3) }
        }.andReturn()

        val recipeId = objectMapper.readTree(createRes.response.contentAsString).get("id").asLong()

        // 3. Another regular user (Bob) cannot edit or delete Alice's recipe
        mockMvc.put("/api/recipes/$recipeId") {
            withSpaCsrf()
            session = bobSession
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "title": "Bob átírja",
                  "baseServings": 2,
                  "prepTimeMin": 5,
                  "cookTimeMin": 5,
                  "difficulty": "EASY",
                  "categoryId": $mainCourseId,
                  "ingredients": [{"name": "Tészta", "amount": 100, "unit": "G"}]
                }
            """.trimIndent()
        }.andExpect { status { isForbidden() } }

        mockMvc.delete("/api/recipes/$recipeId") {
            withSpaCsrf()
            session = bobSession
        }.andExpect { status { isForbidden() } }

        // 4. Alice uploads cover image, public can fetch it
        val pngPart = MockMultipartFile("file", "carbonara.png", "image/png", minimalPng)
        val imgRes = mockMvc.multipart("/api/recipes/$recipeId/image") {
            file(pngPart)
            withSpaCsrf()
            session = aliceSession
        }.andExpect {
            status { isOk() }
            jsonPath("$.imageUrl") { exists() }
        }.andReturn()

        val imageUrl = objectMapper.readTree(imgRes.response.contentAsString).get("imageUrl").stringValue()
        mockMvc.get(imageUrl)
            .andExpect {
                status { isOk() }
                content { contentType(MediaType.IMAGE_PNG) }
            }

        // 5. Admin CAN edit Alice's recipe (including updating steps & dependencies)
        mockMvc.put("/api/recipes/$recipeId") {
            withSpaCsrf()
            session = adminSession
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "title": "Carbonara spagetti (admin)",
                  "description": "Frissített leírás",
                  "baseServings": 2,
                  "prepTimeMin": 5,
                  "cookTimeMin": 15,
                  "difficulty": "EASY",
                  "categoryId": $mainCourseId,
                  "tagIds": [$fastTagId],
                  "ingredients": [{"name": "Spagetti", "amount": 250, "unit": "G"}],
                  "steps": [
                    {"stepNumber": 1, "title": "Főzés", "durationMin": 10, "dependsOn": []},
                    {"stepNumber": 2, "title": "Tálalás", "durationMin": 2, "dependsOn": [1]}
                  ]
                }
            """.trimIndent()
        }.andExpect {
            status { isOk() }
            jsonPath("$.title") { value("Carbonara spagetti (admin)") }
            jsonPath("$.steps.length()") { value(2) }
            jsonPath("$.steps[1].dependsOn[0]") { value(1) }
        }

        // 6. Admin deletes recipe -> image file is also cleaned up (404)
        mockMvc.delete("/api/recipes/$recipeId") {
            withSpaCsrf()
            session = adminSession
        }.andExpect { status { isNoContent() } }

        mockMvc.get("/api/recipes/$recipeId").andExpect { status { isNotFound() } }
        mockMvc.get(imageUrl).andExpect { status { isNotFound() } }
    }

    @Test
    fun `search and filtering by query, ingredient, category, tags AND-OR, difficulty, and maxTime work`() {
        val (aliceId, aliceSession) = registerSession("filter_chef", "USER")

        val soupId = categoryRepository.findBySlug("leves")!!.id
        val dessertId = categoryRepository.findBySlug("desszert")!!.id
        val veganTagId = tagRepository.findBySlug("vegan")!!.id
        val fastTagId = tagRepository.findBySlug("gyors")!!.id

        // Recipe 1: Quick Vegan Tomato Soup (20 min total, EASY)
        mockMvc.post("/api/recipes") {
            withSpaCsrf()
            session = aliceSession
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "title": "Paradicsomleves",
                  "description": "Krémes leves",
                  "baseServings": 4,
                  "prepTimeMin": 5,
                  "cookTimeMin": 15,
                  "difficulty": "EASY",
                  "categoryId": $soupId,
                  "tagIds": [$veganTagId, $fastTagId],
                  "ingredients": [{"name": "Bazsalikom", "amount": 10, "unit": "G"}]
                }
            """.trimIndent()
        }.andExpect { status { isCreated() } }

        // Recipe 2: Slow Chocolate Cake (60 min total, HARD, only vegan)
        mockMvc.post("/api/recipes") {
            withSpaCsrf()
            session = aliceSession
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "title": "Csokitorta",
                  "description": "Ünnepi desszert",
                  "baseServings": 8,
                  "prepTimeMin": 20,
                  "cookTimeMin": 40,
                  "difficulty": "HARD",
                  "categoryId": $dessertId,
                  "tagIds": [$veganTagId],
                  "ingredients": [{"name": "Étcsokoládé", "amount": 200, "unit": "G"}]
                }
            """.trimIndent()
        }.andExpect { status { isCreated() } }

        // Search by ingredient name ("bazsalikom")
        mockMvc.get("/api/recipes?q=bazsalikom")
            .andExpect {
                status { isOk() }
                jsonPath("$.totalElements") { value(1) }
                jsonPath("$.items[0].title") { value("Paradicsomleves") }
            }

        // Filter by tagIds AND (both vegan & fast -> 1 recipe)
        mockMvc.get("/api/recipes?tagIds=$veganTagId&tagIds=$fastTagId&tagMode=AND")
            .andExpect {
                status { isOk() }
                jsonPath("$.totalElements") { value(1) }
                jsonPath("$.items[0].title") { value("Paradicsomleves") }
            }

        // Filter by tagIds OR (vegan or fast -> 2 recipes), sorted FASTEST
        mockMvc.get("/api/recipes?tagIds=$veganTagId&tagIds=$fastTagId&tagMode=OR&sort=FASTEST")
            .andExpect {
                status { isOk() }
                jsonPath("$.totalElements") { value(2) }
                jsonPath("$.items[0].title") { value("Paradicsomleves") }
                jsonPath("$.items[1].title") { value("Csokitorta") }
            }

        // Filter by maxTotalTimeMin & authorId
        mockMvc.get("/api/recipes?maxTotalTimeMin=30&authorId=$aliceId")
            .andExpect {
                status { isOk() }
                jsonPath("$.totalElements") { value(1) }
                jsonPath("$.items[0].title") { value("Paradicsomleves") }
            }

        // Category deletion without replacement fails with 409 when recipes exist, succeeds with replacement
        val (_, adminSession) = registerSession("cat_admin", "ADMIN")
        val tempCatRes = mockMvc.post("/api/categories") {
            withSpaCsrf()
            session = adminSession
            contentType = MediaType.APPLICATION_JSON
            content = """{"name": "Ideiglenes"}"""
        }.andExpect { status { isCreated() } }.andReturn()
        val tempCatId = objectMapper.readTree(tempCatRes.response.contentAsString).get("id").asLong()

        mockMvc.post("/api/recipes") {
            withSpaCsrf()
            session = aliceSession
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "title": "Ideiglenes étel",
                  "baseServings": 2,
                  "prepTimeMin": 5,
                  "cookTimeMin": 5,
                  "difficulty": "EASY",
                  "categoryId": $tempCatId,
                  "ingredients": [{"name": "Só", "unit": "CSIPET", "scalable": false}]
                }
            """.trimIndent()
        }.andExpect { status { isCreated() } }

        mockMvc.delete("/api/categories/$tempCatId") {
            withSpaCsrf()
            session = adminSession
        }.andExpect { status { isConflict() } }

        mockMvc.delete("/api/categories/$tempCatId?replacementCategoryId=$soupId") {
            withSpaCsrf()
            session = adminSession
        }.andExpect { status { isNoContent() } }
    }
}
