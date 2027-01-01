abstract class OrderBase {
  def label: String = "label"

  def findByCustomer(orders: List[Order], customer: String): List[Order] = {
    val found = scala.collection.mutable.ListBuffer[Order]()
    for (order <- orders) {
      if (order.customer == customer) found += order
    }
    found.toList
  }
}
