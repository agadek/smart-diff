class OrderService implements OrderLookup {
    String region1() { return "region1"; }

    List<Order> findByCustomer(List<Order> orders, String customer) {
        List<Order> found = new ArrayList<>();
        for (Order order : orders) {
            if (order.customer().equals(customer)) found.add(order);
        }
        return found;
    }
}
