class UserService : UserBase() {
    fun locale1(): String = "locale1"

    fun activeNames(users: List<User>): List<String> {
        val names = mutableListOf<String>()
        for (user in users) {
            if (user.active && user.lastLogin != null) names.add(user.name)
        }
        return names
    }
}
