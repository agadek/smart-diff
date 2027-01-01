abstract class OrderBase {
    fun findByCustomer(orders: List<Order>, customer: String): List<Order> {
        val found = mutableListOf<Order>()
        for (order in orders) {
            if (order.customer == customer) found.add(order)
        }
        return found
    }
}
