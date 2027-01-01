interface OrderLookup {
    fun findByCustomer(orders: List<Order>, customer: String): List<Order>
}
