class UserService : UserNames {
    fun locale1(): String = "locale1"

    override fun activeNames(users: List<User>): List<String> {
        val names = mutableListOf<String>()
        for (user in users) {
            if (user.active && user.lastLogin != null) names.add(user.name)
        }
        return names
    }

    override fun initials(user: User): String {
        val parts = user.name.trim().split(" ")
        val initials = StringBuilder()
        for (part in parts) initials.append(part[0].uppercaseChar())
        return initials.toString()
    }
}
