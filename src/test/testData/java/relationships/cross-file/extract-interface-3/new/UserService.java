class UserService implements UserNames {
    String locale1() { return "locale1"; }

    List<String> activeNames(List<User> users) {
        List<String> names = new ArrayList<>();
        for (User user : users) {
            if (user.active() && user.lastLogin() != null) names.add(user.name());
        }
        return names;
    }

    String initials(User user) {
        String[] parts = user.name().trim().split(" ");
        StringBuilder initials = new StringBuilder();
        for (String part : parts) initials.append(Character.toUpperCase(part.charAt(0)));
        return initials.toString();
    }
}
