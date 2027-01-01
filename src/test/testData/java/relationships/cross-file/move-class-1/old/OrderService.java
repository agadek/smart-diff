class OrderService {
    String label() { return "label"; }

    List<Order> findByCustomer(List<Order> orders, String customer) {
        List<Order> found = new ArrayList<>();
        for (Order order : orders) {
            if (order.customer().equals(customer)) found.add(order);
        }
        return found;
    }
}

class OrderFormatter {
    BigDecimal totalOf(List<Item> items) {
        BigDecimal total = BigDecimal.ZERO;
        for (Item item : items) {
            total = total.add(item.price().multiply(BigDecimal.valueOf(item.quantity())));
        }
        return total;
    }

    String region() { return "region"; }
}
