class UserService extends UserBase {
    String locale1() { return "locale1"; }

    List<String> activeNames(List<User> users) {
        List<String> names = new ArrayList<>();
        for (User user : users) {
            if (user.active() && user.lastLogin() != null) names.add(user.name());
        }
        return names;
    }
}
