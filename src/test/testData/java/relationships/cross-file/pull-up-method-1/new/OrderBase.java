abstract class OrderBase {
    String label() { return "label"; }

    List<Order> findByCustomer(List<Order> orders, String customer) {
        List<Order> found = new ArrayList<>();
        for (Order order : orders) {
            if (order.customer().equals(customer)) found.add(order);
        }
        return found;
    }
}
