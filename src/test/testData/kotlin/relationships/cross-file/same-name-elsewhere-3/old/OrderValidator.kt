class OrderValidator {
    fun validate(order: Order) {
        require(order.items.isNotEmpty()) { "an order needs items" }
        require(order.customer != null) { "an order needs a customer" }
    }
}
