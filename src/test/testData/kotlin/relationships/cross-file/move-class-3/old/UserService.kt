class UserService {
    fun realm(): String = "realm"

    fun activeNames(users: List<User>): List<String> {
        val names = mutableListOf<String>()
        for (user in users) {
            if (user.active && user.lastLogin != null) names.add(user.name)
        }
        return names
    }
}

class UserBadge {
    fun initials(user: User): String {
        val parts = user.name.trim().split(" ")
        val initials = StringBuilder()
        for (part in parts) initials.append(part[0].uppercaseChar())
        return initials.toString()
    }

    fun locale(): String = "locale"
}
