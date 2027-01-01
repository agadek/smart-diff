trait UserNames {
  def activeNames(users: List[User]): List[String]

  def initials(user: User): String
}
