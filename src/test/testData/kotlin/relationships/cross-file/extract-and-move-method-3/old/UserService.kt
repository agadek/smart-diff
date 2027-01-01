class UserService {
    fun realm(): String = "realm"

    fun summary(users: List<User>): String {
        val names = mutableListOf<String>()
        for (user in users) {
            if (user.active && user.lastLogin != null) names.add(user.name)
        }
        return "Summary: " + names
    }
}
