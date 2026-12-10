package hu.receptesch.auth

import hu.receptesch.user.UserRepository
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
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post

@SpringBootTest
@AutoConfigureMockMvc
class AuthAndSecurityIntegrationTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var userRepository: UserRepository

    @BeforeEach
    fun cleanUsers() {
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

    @Test
    fun `csrf endpoint issues XSRF cookie and header`() {
        mockMvc.get("/api/auth/csrf")
            .andExpect {
                status { isNoContent() }
                header { exists("X-XSRF-TOKEN") }
                cookie { exists("XSRF-TOKEN") }
            }
    }

    @Test
    fun `unauthenticated GET users me returns 401 ProblemDetail`() {
        mockMvc.get("/api/users/me")
            .andExpect {
                status { isUnauthorized() }
                content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
                jsonPath("$.status") { value(401) }
            }
    }

    @Test
    fun `POST register without CSRF token is rejected with 403`() {
        mockMvc.post("/api/auth/register") {
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "username": "no_csrf",
                  "displayName": "No CSRF",
                  "password": "password123",
                  "role": "USER"
                }
            """.trimIndent()
        }.andExpect {
            status { isForbidden() }
        }
    }

    @Test
    fun `register establishes session, supports profile update, logout, and login`() {
        // 1. Register as USER -> auto-logged-in session
        val registerResult = mockMvc.post("/api/auth/register") {
            withSpaCsrf()
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "username": "chef_bela",
                  "displayName": "Séf Béla",
                  "password": "password123",
                  "role": "USER"
                }
            """.trimIndent()
        }.andExpect {
            status { isCreated() }
            jsonPath("$.username") { value("chef_bela") }
            jsonPath("$.displayName") { value("Séf Béla") }
            jsonPath("$.role") { value("USER") }
            jsonPath("$.enabled") { value(true) }
        }.andReturn()

        val session = registerResult.request.getSession(false) as MockHttpSession

        // 2. GET /api/users/me works with the session cookie
        mockMvc.get("/api/users/me") {
            this.session = session
        }.andExpect {
            status { isOk() }
            jsonPath("$.username") { value("chef_bela") }
        }

        // 3. PATCH /api/users/me updates display name & password
        mockMvc.patch("/api/users/me") {
            withSpaCsrf()
            this.session = session
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "displayName": "Főséf Béla",
                  "currentPassword": "password123",
                  "newPassword": "newpassword456"
                }
            """.trimIndent()
        }.andExpect {
            status { isOk() }
            jsonPath("$.displayName") { value("Főséf Béla") }
        }

        // 4. Logout invalidates session
        mockMvc.post("/api/auth/logout") {
            withSpaCsrf()
            this.session = session
        }.andExpect {
            status { isNoContent() }
        }

        // 5. After logout, GET /api/users/me returns 401
        mockMvc.get("/api/users/me") {
            this.session = session
        }.andExpect {
            status { isUnauthorized() }
        }

        // 6. Login with new password succeeds
        val loginResult = mockMvc.post("/api/auth/login") {
            withSpaCsrf()
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "username": "CHEF_BELA",
                  "password": "newpassword456"
                }
            """.trimIndent()
        }.andExpect {
            status { isOk() }
            jsonPath("$.username") { value("chef_bela") }
            jsonPath("$.displayName") { value("Főséf Béla") }
        }.andReturn()

        val newSession = loginResult.request.getSession(false) as MockHttpSession
        mockMvc.get("/api/users/me") {
            this.session = newSession
        }.andExpect {
            status { isOk() }
            jsonPath("$.displayName") { value("Főséf Béla") }
        }
    }

    @Test
    fun `register supports ADMIN role selection and rejects duplicate username`() {
        mockMvc.post("/api/auth/register") {
            withSpaCsrf()
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "username": "admin_anna",
                  "displayName": "Admin Anna",
                  "password": "adminpassword",
                  "role": "ADMIN"
                }
            """.trimIndent()
        }.andExpect {
            status { isCreated() }
            jsonPath("$.role") { value("ADMIN") }
        }

        mockMvc.post("/api/auth/register") {
            withSpaCsrf()
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "username": "Admin_Anna",
                  "displayName": "Another Anna",
                  "password": "adminpassword",
                  "role": "USER"
                }
            """.trimIndent()
        }.andExpect {
            status { isConflict() }
            jsonPath("$.status") { value(409) }
        }
    }

    @Test
    fun `invalid login credentials return 401`() {
        mockMvc.post("/api/auth/login") {
            withSpaCsrf()
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "username": "nobody",
                  "password": "wrongpassword"
                }
            """.trimIndent()
        }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.detail") { value("Hibás felhasználónév vagy jelszó.") }
        }
    }

    @Test
    fun `invalid registration payload returns 400 with fieldErrors`() {
        mockMvc.post("/api/auth/register") {
            withSpaCsrf()
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "username": "a!",
                  "displayName": "X",
                  "password": "short"
                }
            """.trimIndent()
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.fieldErrors.username") { exists() }
            jsonPath("$.fieldErrors.displayName") { exists() }
            jsonPath("$.fieldErrors.password") { exists() }
        }
    }

    @Test
    fun `public user profile is accessible without auth`() {
        mockMvc.post("/api/auth/register") {
            withSpaCsrf()
            contentType = MediaType.APPLICATION_JSON
            content = """
                {
                  "username": "public_chef",
                  "displayName": "Publikus Séf",
                  "password": "password123",
                  "role": "USER"
                }
            """.trimIndent()
        }.andExpect { status { isCreated() } }

        val user = userRepository.findByUsernameIgnoreCase("public_chef")!!

        mockMvc.get("/api/users/${user.id}")
            .andExpect {
                status { isOk() }
                jsonPath("$.username") { value("public_chef") }
                jsonPath("$.displayName") { value("Publikus Séf") }
                jsonPath("$.recipeCount") { value(0) }
            }

        mockMvc.get("/api/users/999999")
            .andExpect {
                status { isNotFound() }
            }
    }

    @Test
    fun `OpenAPI docs endpoint is publicly accessible`() {
        mockMvc.get("/v3/api-docs")
            .andExpect {
                status { isOk() }
                jsonPath("$.info.title") { value("Receptesch API") }
            }
    }
}
