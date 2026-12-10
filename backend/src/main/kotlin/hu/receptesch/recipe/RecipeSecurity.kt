package hu.receptesch.recipe

import hu.receptesch.user.UserEntity
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException

@Component
class RecipeSecurity {

    fun canModify(recipe: RecipeEntity, user: UserEntity): Boolean =
        user.role.isAdmin() || recipe.author.id == user.id

    fun assertCanModify(recipe: RecipeEntity, user: UserEntity) {
        if (!canModify(recipe, user)) {
            throw ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Csak a recept szerzője vagy adminisztrátor módosíthatja ezt a receptet.",
            )
        }
    }
}
