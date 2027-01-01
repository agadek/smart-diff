class UserAudit extends UserBase {
  def locale2: String = "locale2"

  def activeNames(users: List[User]): List[String] = {
    val names = scala.collection.mutable.ListBuffer[String]()
    for (user <- users) {
      if (user.active && user.lastLogin != null) names += user.name
    }
    names.toList
  }
}
