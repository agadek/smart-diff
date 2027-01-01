class OrderService {
    String label() { return "label"; }

    String summary(List<Order> orders, String customer) {
        List<Order> found = new ArrayList<>();
        for (Order order : orders) {
            if (order.customer().equals(customer)) found.add(order);
        }
        return "Summary: " + found;
    }
}
