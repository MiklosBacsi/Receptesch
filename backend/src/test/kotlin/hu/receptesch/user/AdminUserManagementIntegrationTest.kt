package hu.receptesch.user

import hu.receptesch.recipe.RecipeRepository
import hu.receptesch.taxonomy.CategoryRepository
import jakarta.servlet.http.Cookie
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpSession
import org.springframework.test.web.servlet.MockHttpServletRequestDsl
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import tools.jackson.databind.ObjectMapper

@SpringBootTest
@AutoConfigureMockMvc
class AdminUserManagementIntegrationTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var recipeRepository: RecipeRepository

    @Autowired
    private lateinit var categoryRepository: CategoryRepository

    @Autowired
    private lateinit var userRepository: UserRepository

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

    private fun registerSession(username: String, role: String = "USER"): Pair<Long, MockHttpSession> {
        val res = mockMvc.post("/api/auth/register") {
            withSpaCsrf()
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "username": "$username",
                  "displayName": "Név $username",
                  "password": "password123",
                  "role": "$role"
                }
            """.trimIndent()
        }.andExpect { status { isCreated() } }.andReturn()
        val id = objectMapper.readTree(res.response.contentAsString).get("id").asLong()
        return id to (res.request.getSession(false) as MockHttpSession)
    }

    @Test
    fun `admin user endpoints reject guests with 401 and regular users with 403`() {
        mockMvc.get("/api/admin/users").andExpect { status { isUnauthorized() } }

        val (_, userSession) = registerSession("plain_user", "USER")
        mockMvc.get("/api/admin/users") {
            session = userSession
        }.andExpect { status { isForbidden() } }
    }

    @Test
    fun `admin manages roles, disables accounts, enforces safety guards, and deletes users with recipes`() {
        val (adminId, adminSession) = registerSession("root_admin", "ADMIN")
        val (userId, userSession) = registerSession("member_joe", "USER")

        // Create a recipe authored by Joe
        val catId = categoryRepository.findBySlug("foetel")!!.id
        mockMvc.post("/api/recipes") {
            withSpaCsrf()
            session = userSession
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "title": "Joe receptje",
                  "baseServings": 2,
                  "prepTimeMin": 5,
                  "cookTimeMin": 10,
                  "difficulty": "EASY",
                  "categoryId": $catId,
                  "ingredients": [{"name": "Tojás", "amount": 2, "unit": "DB"}]
                }
            """.trimIndent()
        }.andExpect { status { isCreated() } }

        // 1. Admin lists users & sees Joe's recipeCount = 1
        mockMvc.get("/api/admin/users?q=joe") {
            session = adminSession
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.items[0].username") { value("member_joe") }
            jsonPath("$.items[0].recipeCount") { value(1) }
        }

        // 2. Last-admin guard prevents demoting sole active admin
        mockMvc.patch("/api/admin/users/$adminId/role") {
            withSpaCsrf()
            session = adminSession
            contentType = MediaType.APPLICATION_JSON
            content = """{"role": "USER"}"""
        }.andExpect { status { isConflict() } }

        // 3. Self-lockout guard prevents disabling or deleting own account
        mockMvc.patch("/api/admin/users/$adminId/status") {
            withSpaCsrf()
            session = adminSession
            contentType = MediaType.APPLICATION_JSON
            content = """{"enabled": false}"""
        }.andExpect { status { isBadRequest() } }

        mockMvc.delete("/api/admin/users/$adminId") {
            withSpaCsrf()
            session = adminSession
        }.andExpect { status { isBadRequest() } }

        // 4. Promote Joe to ADMIN, then demote back to USER
        mockMvc.patch("/api/admin/users/$userId/role") {
            withSpaCsrf()
            session = adminSession
            contentType = MediaType.APPLICATION_JSON
            content = """{"role": "ADMIN"}"""
        }.andExpect {
            status { isOk() }
            jsonPath("$.role") { value("ADMIN") }
        }
        mockMvc.patch("/api/admin/users/$userId/role") {
            withSpaCsrf()
            session = adminSession
            contentType = MediaType.APPLICATION_JSON
            content = """{"role": "USER"}"""
        }.andExpect {
            status { isOk() }
            jsonPath("$.role") { value("USER") }
        }

        // 5. Disabling Joe immediately invalidates his access & blocks re-login
        mockMvc.patch("/api/admin/users/$userId/status") {
            withSpaCsrf()
            session = adminSession
            contentType = MediaType.APPLICATION_JSON
            content = """{"enabled": false}"""
        }.andExpect {
            status { isOk() }
            jsonPath("$.enabled") { value(false) }
        }

        mockMvc.get("/api/users/me") {
            session = userSession
        }.andExpect { status { isUnauthorized() } }

        mockMvc.post("/api/auth/login") {
            withSpaCsrf()
            contentType = MediaType.APPLICATION_JSON
            content = """{"username": "member_joe", "password": "password123"}"""
        }.andExpect { status { isUnauthorized() } }

        // 6. Deleting Joe fails with 409 without deleteRecipes=true, succeeds with deleteRecipes=true
        mockMvc.delete("/api/admin/users/$userId") {
            withSpaCsrf()
            session = adminSession
        }.andExpect { status { isConflict() } }

        mockMvc.delete("/api/admin/users/$userId?deleteRecipes=true") {
            withSpaCsrf()
            session = adminSession
        }.andExpect { status { isNoContent() } }

        mockMvc.get("/api/recipes")
            .andExpect {
                status { isOk() }
                jsonPath("$.totalElements") { value(0) }
            }
    }
}
