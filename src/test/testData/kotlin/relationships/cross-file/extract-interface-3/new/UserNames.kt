interface UserNames {
    fun activeNames(users: List<User>): List<String>

    fun initials(user: User): String
}
