package hu.receptesch.recipe

enum class Difficulty {
    EASY,
    MEDIUM,
    HARD,
}

enum class IngredientUnit {
    G,
    KG,
    ML,
    DL,
    L,
    DB,
    EK,
    TK,
    CSIPET,
    CSOMAG,
    IZLES_SZERINT,
}

enum class RecipeSort {
    NEWEST,
    MOST_STARRED,
    FASTEST,
    TITLE_ASC,
}

enum class TagMatchMode {
    AND,
    OR,
}
