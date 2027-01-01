package accounts.directory

class UserDirectory:
  def locale: String = "locale"

  def namesOfActive(users: List[User]): List[String] =
    val names = scala.collection.mutable.ListBuffer[String]()
    for user <- users do
      if user.active && user.lastLogin != null then names += user.name
    names.toList
