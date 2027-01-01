class UserAudit extends UserBase {
    String locale2() { return "locale2"; }

    List<String> activeNames(List<User> users) {
        List<String> names = new ArrayList<>();
        for (User user : users) {
            if (user.active() && user.lastLogin() != null) names.add(user.name());
        }
        return names;
    }
}
