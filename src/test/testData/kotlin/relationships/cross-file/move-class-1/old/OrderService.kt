class OrderService {
    fun label(): String = "label"

    fun findByCustomer(orders: List<Order>, customer: String): List<Order> {
        val found = mutableListOf<Order>()
        for (order in orders) {
            if (order.customer == customer) found.add(order)
        }
        return found
    }
}

class OrderFormatter {
    fun totalOf(items: List<Item>): BigDecimal {
        var total = BigDecimal.ZERO
        for (item in items) {
            total = total.add(item.price.multiply(BigDecimal.valueOf(item.quantity.toLong())))
        }
        return total
    }

    fun region(): String = "region"
}
