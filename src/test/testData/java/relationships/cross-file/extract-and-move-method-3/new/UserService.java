class UserService {
    String realm() { return "realm"; }

    String summary(List<User> users) {
        List<String> names = directory.activeNames(users);
        return "Summary: " + names;
    }
}
