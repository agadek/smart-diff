class UserService extends UserBase:
  def locale1: String = "locale1"

  def activeNames(users: List[User]): List[String] =
    val names = scala.collection.mutable.ListBuffer[String]()
    for user <- users do
      if user.active && user.lastLogin != null then names += user.name
    names.toList
