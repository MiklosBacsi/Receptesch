package hu.receptesch.user

enum class Role {
    USER,
    ADMIN,
    ;

    fun isAdmin(): Boolean = this == ADMIN
}
