package accounts.directory

class UserBadge {
  def initials(user: User): String = {
    val parts = user.name.trim.split(" ")
    val initials = new StringBuilder()
    for (part <- parts) initials.append(part.charAt(0).toUpper)
    initials.toString()
  }

  def locale: String = "locale"
}
