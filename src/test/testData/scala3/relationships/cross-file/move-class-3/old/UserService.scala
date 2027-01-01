class UserService:
  def realm: String = "realm"

  def activeNames(users: List[User]): List[String] =
    val names = scala.collection.mutable.ListBuffer[String]()
    for user <- users do
      if user.active && user.lastLogin != null then names += user.name
    names.toList

class UserBadge:
  def initials(user: User): String =
    val parts = user.name.trim.split(" ")
    val initials = StringBuilder()
    for part <- parts do initials.append(part.charAt(0).toUpper)
    initials.toString()

  def locale: String = "locale"
