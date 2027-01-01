class UserService {
    fun realm(): String = "realm"

    fun summary(users: List<User>): String {
        val names = directory.activeNames(users)
        return "Summary: " + names
    }
}
