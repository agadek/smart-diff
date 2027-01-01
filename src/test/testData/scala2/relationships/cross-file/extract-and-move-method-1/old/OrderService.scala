class OrderService {
  def label: String = "label"

  def summary(orders: List[Order], customer: String): String = {
    val found = scala.collection.mutable.ListBuffer[Order]()
    for (order <- orders) {
      if (order.customer == customer) found += order
    }
    "Summary: " + found.toList
  }
}
