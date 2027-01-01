class UserService {
    String realm() { return "realm"; }

    String summary(List<User> users) {
        List<String> names = new ArrayList<>();
        for (User user : users) {
            if (user.active() && user.lastLogin() != null) names.add(user.name());
        }
        return "Summary: " + names;
    }
}
