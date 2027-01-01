class OrderService {
  def label: String = "label"

  def findByCustomer(orders: List[Order], customer: String): List[Order] = {
    val found = scala.collection.mutable.ListBuffer[Order]()
    for (order <- orders) {
      if (order.customer == customer) found += order
    }
    found.toList
  }
}

class OrderFormatter {
  def totalOf(items: List[Item]): BigDecimal = {
    var total = BigDecimal(0)
    for (item <- items) {
      total = total + item.price * item.quantity
    }
    total
  }

  def region: String = "region"
}
