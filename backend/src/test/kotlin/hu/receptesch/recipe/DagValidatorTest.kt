package hu.receptesch.recipe

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import kotlin.test.assertEquals

class DagValidatorTest {

    private val validator = DagValidator()

    @Test
    fun `empty steps list is valid`() {
        assertDoesNotThrow { validator.validate(emptyList()) }
    }

    @Test
    fun `diamond parallel DAG is valid`() {
        val steps = listOf(
            RecipeStepRequest(stepNumber = 1, title = "Víz forralása", durationMin = 8, dependsOn = emptyList()),
            RecipeStepRequest(stepNumber = 2, title = "Szalonna pirítása", durationMin = 6, dependsOn = emptyList()),
            RecipeStepRequest(stepNumber = 3, title = "Tészta főzése", durationMin = 10, dependsOn = listOf(1)),
            RecipeStepRequest(stepNumber = 4, title = "Összeforgatás", durationMin = 3, dependsOn = listOf(2, 3)),
        )
        assertDoesNotThrow { validator.validate(steps) }
    }

    @Test
    fun `duplicate step numbers are rejected`() {
        val steps = listOf(
            RecipeStepRequest(stepNumber = 1, title = "Első"),
            RecipeStepRequest(stepNumber = 1, title = "Második"),
        )
        val ex = assertThrows<ResponseStatusException> { validator.validate(steps) }
        assertEquals(HttpStatus.BAD_REQUEST, ex.statusCode)
    }

    @Test
    fun `unknown dependency step is rejected`() {
        val steps = listOf(
            RecipeStepRequest(stepNumber = 1, title = "Első", dependsOn = listOf(99)),
        )
        val ex = assertThrows<ResponseStatusException> { validator.validate(steps) }
        assertEquals(HttpStatus.BAD_REQUEST, ex.statusCode)
    }

    @Test
    fun `self dependency is rejected`() {
        val steps = listOf(
            RecipeStepRequest(stepNumber = 1, title = "Önhivatkozás", dependsOn = listOf(1)),
        )
        val ex = assertThrows<ResponseStatusException> { validator.validate(steps) }
        assertEquals(HttpStatus.BAD_REQUEST, ex.statusCode)
    }

    @Test
    fun `2-node cycle is rejected`() {
        val steps = listOf(
            RecipeStepRequest(stepNumber = 1, title = "A", dependsOn = listOf(2)),
            RecipeStepRequest(stepNumber = 2, title = "B", dependsOn = listOf(1)),
        )
        val ex = assertThrows<ResponseStatusException> { validator.validate(steps) }
        assertEquals(HttpStatus.BAD_REQUEST, ex.statusCode)
    }

    @Test
    fun `3-node cycle inside larger graph is rejected`() {
        val steps = listOf(
            RecipeStepRequest(stepNumber = 1, title = "Start", dependsOn = emptyList()),
            RecipeStepRequest(stepNumber = 2, title = "A", dependsOn = listOf(1, 4)),
            RecipeStepRequest(stepNumber = 3, title = "B", dependsOn = listOf(2)),
            RecipeStepRequest(stepNumber = 4, title = "C", dependsOn = listOf(3)),
        )
        val ex = assertThrows<ResponseStatusException> { validator.validate(steps) }
        assertEquals(HttpStatus.BAD_REQUEST, ex.statusCode)
    }
}
