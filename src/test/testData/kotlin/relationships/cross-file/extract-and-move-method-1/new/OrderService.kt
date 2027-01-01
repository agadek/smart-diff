class OrderService {
    fun label(): String = "label"

    fun summary(orders: List<Order>, customer: String): String {
        val found = repository.findByCustomer(orders, customer)
        return "Summary: " + found
    }
}
