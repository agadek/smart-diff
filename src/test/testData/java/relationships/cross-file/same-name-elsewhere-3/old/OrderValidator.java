class OrderValidator {
    void validate(Order order) {
        if (order.items().isEmpty()) throw new IllegalArgumentException("an order needs items");
        if (order.customer() == null) throw new IllegalArgumentException("an order needs a customer");
    }
}
