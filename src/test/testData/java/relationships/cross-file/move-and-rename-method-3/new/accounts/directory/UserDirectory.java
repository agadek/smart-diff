package accounts.directory;

class UserDirectory {
    String locale() { return "locale"; }

    List<String> namesOfActive(List<User> users) {
        List<String> names = new ArrayList<>();
        for (User user : users) {
            if (user.active() && user.lastLogin() != null) names.add(user.name());
        }
        return names;
    }
}
