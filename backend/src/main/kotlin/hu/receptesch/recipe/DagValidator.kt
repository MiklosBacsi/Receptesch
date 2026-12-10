package hu.receptesch.recipe

import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException

/**
 * Validates that recipe steps and their dependencies form a valid Directed Acyclic Graph (DAG)
 * using Kahn's topological sort algorithm.
 */
@Component
class DagValidator {

    fun validate(steps: List<RecipeStepRequest>) {
        if (steps.isEmpty()) return

        val stepNumbers = mutableSetOf<Int>()
        for (step in steps) {
            if (step.stepNumber < 1) {
                throw ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A lépések sorszáma legalább 1 legyen.",
                )
            }
            if (!stepNumbers.add(step.stepNumber)) {
                throw ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Duplikált lépéssorszám: #${step.stepNumber}.",
                )
            }
        }

        // Build adjacency list: prerequisite -> list of dependent steps
        val dependents = stepNumbers.associateWith { mutableListOf<Int>() }
        val inDegree = stepNumbers.associateWith { 0 }.toMutableMap()

        for (step in steps) {
            val uniqueDeps = step.dependsOn.distinct()
            for (dep in uniqueDeps) {
                if (dep == step.stepNumber) {
                    throw ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "A #${step.stepNumber} lépés nem függhet saját magától.",
                    )
                }
                if (dep !in stepNumbers) {
                    throw ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "A #${step.stepNumber} lépés nem létező lépésre hivatkozik (#$dep).",
                    )
                }
                dependents.getValue(dep).add(step.stepNumber)
                inDegree[step.stepNumber] = inDegree.getValue(step.stepNumber) + 1
            }
        }

        val queue = ArrayDeque(inDegree.filterValues { it == 0 }.keys)
        var visitedCount = 0

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            visitedCount++
            for (next in dependents.getValue(current)) {
                val updated = inDegree.getValue(next) - 1
                inDegree[next] = updated
                if (updated == 0) {
                    queue.addLast(next)
                }
            }
        }

        if (visitedCount != steps.size) {
            val cycleNodes = inDegree.filterValues { it > 0 }.keys.sorted().joinToString(", ") { "#$it" }
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "A lépések függőségi gráfja kört tartalmaz ($cycleNodes).",
            )
        }
    }
}
