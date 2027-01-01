class OrderService {
    String label() { return "label"; }

    String summary(List<Order> orders, String customer) {
        List<Order> found = repository.findByCustomer(orders, customer);
        return "Summary: " + found;
    }
}
