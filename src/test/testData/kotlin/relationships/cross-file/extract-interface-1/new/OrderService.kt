class OrderService : OrderLookup {
    fun region1(): String = "region1"

    override fun findByCustomer(orders: List<Order>, customer: String): List<Order> {
        val found = mutableListOf<Order>()
        for (order in orders) {
            if (order.customer == customer) found.add(order)
        }
        return found
    }
}
