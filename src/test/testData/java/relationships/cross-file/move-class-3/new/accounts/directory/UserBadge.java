package accounts.directory;

class UserBadge {
    String initials(User user) {
        String[] parts = user.name().trim().split(" ");
        StringBuilder initials = new StringBuilder();
        for (String part : parts) initials.append(Character.toUpperCase(part.charAt(0)));
        return initials.toString();
    }

    String locale() { return "locale"; }
}
