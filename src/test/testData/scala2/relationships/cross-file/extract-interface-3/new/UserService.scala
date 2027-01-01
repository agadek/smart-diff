class UserService extends UserNames {
  def locale1: String = "locale1"

  def activeNames(users: List[User]): List[String] = {
    val names = scala.collection.mutable.ListBuffer[String]()
    for (user <- users) {
      if (user.active && user.lastLogin != null) names += user.name
    }
    names.toList
  }

  def initials(user: User): String = {
    val parts = user.name.trim.split(" ")
    val initials = new StringBuilder()
    for (part <- parts) initials.append(part.charAt(0).toUpper)
    initials.toString()
  }
}
