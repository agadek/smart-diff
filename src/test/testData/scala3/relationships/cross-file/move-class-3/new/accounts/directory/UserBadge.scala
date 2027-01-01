package accounts.directory

class UserBadge:
  def initials(user: User): String =
    val parts = user.name.trim.split(" ")
    val initials = StringBuilder()
    for part <- parts do initials.append(part.charAt(0).toUpper)
    initials.toString()

  def locale: String = "locale"
