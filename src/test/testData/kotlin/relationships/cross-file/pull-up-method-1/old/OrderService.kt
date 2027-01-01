class OrderService : OrderBase() {
    fun region1(): String = "region1"

    fun findByCustomer(orders: List<Order>, customer: String): List<Order> {
        val found = mutableListOf<Order>()
        for (order in orders) {
            if (order.customer == customer) found.add(order)
        }
        return found
    }
}
