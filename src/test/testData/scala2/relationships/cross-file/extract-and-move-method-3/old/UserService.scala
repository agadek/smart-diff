class UserService {
  def realm: String = "realm"

  def summary(users: List[User]): String = {
    val names = scala.collection.mutable.ListBuffer[String]()
    for (user <- users) {
      if (user.active && user.lastLogin != null) names += user.name
    }
    "Summary: " + names.toList
  }
}
