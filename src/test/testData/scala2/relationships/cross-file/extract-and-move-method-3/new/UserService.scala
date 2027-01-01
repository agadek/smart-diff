class UserService {
  def realm: String = "realm"

  def summary(users: List[User]): String = {
    val names = directory.activeNames(users)
    "Summary: " + names
  }
}
