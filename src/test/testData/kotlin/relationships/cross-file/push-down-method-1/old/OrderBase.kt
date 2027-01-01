abstract class OrderBase {
    fun label(): String = "label"

    fun findByCustomer(orders: List<Order>, customer: String): List<Order> {
        val found = mutableListOf<Order>()
        for (order in orders) {
            if (order.customer == customer) found.add(order)
        }
        return found
    }
}
