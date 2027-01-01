class OrderService {
    fun label(): String = "label"

    fun summary(orders: List<Order>, customer: String): String {
        val found = mutableListOf<Order>()
        for (order in orders) {
            if (order.customer == customer) found.add(order)
        }
        return "Summary: " + found
    }
}
