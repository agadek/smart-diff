interface OrderLookup {
    List<Order> findByCustomer(List<Order> orders, String customer);
}
