class UserService:
  def realm: String = "realm"

  def summary(users: List[User]): String =
    val names = scala.collection.mutable.ListBuffer[String]()
    for user <- users do
      if user.active && user.lastLogin != null then names += user.name
    "Summary: " + names.toList
