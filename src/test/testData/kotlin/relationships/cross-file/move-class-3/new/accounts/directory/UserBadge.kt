package accounts.directory

class UserBadge {
    fun initials(user: User): String {
        val parts = user.name.trim().split(" ")
        val initials = StringBuilder()
        for (part in parts) initials.append(part[0].uppercaseChar())
        return initials.toString()
    }

    fun locale(): String = "locale"
}
