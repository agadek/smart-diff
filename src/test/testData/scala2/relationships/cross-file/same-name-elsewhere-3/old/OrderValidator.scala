class OrderValidator {
  def validate(order: Order): Unit = {
    require(order.items.nonEmpty, "an order needs items")
    require(order.customer != null, "an order needs a customer")
  }
}
